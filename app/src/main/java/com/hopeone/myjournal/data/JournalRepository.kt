package com.hopeone.myjournal.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.hopeone.myjournal.sync.JournalRevision
import com.hopeone.myjournal.sync.RevisionPhoto
import com.hopeone.myjournal.sync.checkedUuid
import com.hopeone.myjournal.sync.fileHash
import com.hopeone.myjournal.sync.resolveRevisions
import com.hopeone.myjournal.sync.stableUuid
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// 화면에서 SQL이나 저장 형식을 직접 다루지 않도록 기록 조회와 저장을 모은다.
class JournalRepository(
    private val database: JournalDatabase,
    context: Context,
    private val scheduleSync: () -> Unit = {},
) {
    private val dao = database.journalDao()
    internal val syncDao = database.syncDao()
    private val filesDir = context.filesDir
    private val storage = JournalPhotoStorage(context.applicationContext)
    private val photoWrites = Mutex()

    fun observeEntries() = dao.observeEntries()
        .map { records ->
            records.map { record -> record.copy(photos = record.photos.sortedBy { it.position }) }
        }

    suspend fun importPhotos(uris: List<Uri>): List<PhotoFile> = withPhotoStorage {
        val copied = mutableListOf<PhotoFile>()
        try {
            uris.forEach { copied += storage.copyFrom(it) }
            copied
        } catch (error: Exception) {
            copied.forEach { storage.delete(it.relativePath) }
            throw error
        }
    }

    suspend fun discardDraftPhotos(photos: List<PhotoFile>) = withPhotoStorage {
        photos.forEach { storage.delete(it.relativePath) }
    }

    suspend fun save(
        id: String?, date: LocalDate, title: String, body: String, photos: List<PhotoFile>,
        original: EntryWithPhotos? = null,
    ) {
        withPhotoStorage {
            require(title.isNotBlank() || body.isNotBlank() || photos.isNotEmpty())
            val attachments = photos.map { revisionPhoto(it) }
            val parent = id?.let { baseRevision(it, original) }
            val entryId = parent?.entryId ?: UUID.randomUUID().toString()
            val now = Instant.now()
            val revision = JournalRevision(
                UUID.randomUUID().toString(), entryId, parent?.id,
                JournalEntry(entryId, date, title.trim(), body, parent?.entry?.createdAt ?: now, now),
                attachments,
            )
            database.withTransaction {
                storeRevision(revision, uploaded = false)
                project(entryId)
            }
        }
        scheduleSync()
    }

    suspend fun delete(id: String, original: EntryWithPhotos? = null) {
        withPhotoStorage {
            val parent = baseRevision(id, original)
            val revision = JournalRevision(
                UUID.randomUUID().toString(), parent.entryId, parent.id, null, emptyList(),
                deletesPrimary = id == parent.entryId,
            )
            database.withTransaction {
                storeRevision(revision, uploaded = false)
                project(parent.entryId)
            }
        }
        scheduleSync()
    }

    internal suspend fun seedLegacy() = withPhotoStorage {
        for (entry in syncDao.legacyEntries()) seed(entry)
    }

    // 사진 원본은 불변이므로 같은 시점의 변경 이력만 잠금 안에서 확보한다.
    internal suspend fun backupRevisions(): List<JournalRevision> = withPhotoStorage {
        for (entry in syncDao.legacyEntries()) seed(entry)
        syncDao.allRevisions().map { JournalRevision.decode(it.payload) }
    }

    internal suspend fun importRevisions(
        revisions: List<JournalRevision>, checkAccount: () -> Unit, restoreVisible: Boolean = false,
    ) =
        withPhotoStorage {
            database.withTransaction {
                checkAccount()
                // 예전 DB의 미변환 기록도 복원 전에 이력으로 보존한다.
                if (restoreVisible) for (entry in syncDao.legacyEntries()) seed(entry)
                for (revision in revisions) storeRevision(revision, uploaded = true)
                for ((id, backupHistory) in revisions.groupBy { it.entryId }) {
                    if (restoreVisible) {
                        val current = resolveRevisions(syncDao.history(id).map { JournalRevision.decode(it.payload) })
                        // 새 수정이나 삭제가 있으면 백업 내용을 별도 가지로 되살려 양쪽 내용을 보존한다.
                        for (display in resolveRevisions(backupHistory)) {
                            val source = display.revision
                            if (current.none { it.revision.entry == source.entry && it.revision.photos == source.photos }) {
                                val restoredId = stableUuid("restored:${source.id}")
                                storeRevision(source.copy(id = restoredId, parent = source.id), uploaded = false)
                            }
                        }
                    }
                    project(id)
                }
            }
        }

    private suspend fun baseRevision(displayId: String, original: EntryWithPhotos?): JournalRevision {
        val projection = original?.sync ?: syncDao.projection(displayId)
        if (projection == null) {
            return seed(checkNotNull(syncDao.entry(displayId)))
        }
        val expected = if (original != null && original.sync == null) {
            legacyRevision(original.entry, original.photos).id
        } else {
            projection.revisionId
        }
        val row = syncDao.history(projection.entryId).single { it.id == expected }
        return JournalRevision.decode(row.payload)
    }

    private suspend fun seed(entry: JournalEntry): JournalRevision {
        val revision = legacyRevision(entry, dao.photosForEntry(entry.id))
        database.withTransaction {
            storeRevision(revision, uploaded = false)
            project(entry.id)
        }
        return revision
    }

    private fun legacyRevision(entry: JournalEntry, photos: List<JournalPhoto>): JournalRevision {
        val baseline = JournalRevision(entry.id, entry.id, null, entry, photos.map { revisionPhoto(it.file) })
        return baseline.copy(id = stableUuid("legacy:${baseline.encode()}"))
    }

    private suspend fun storeRevision(revision: JournalRevision, uploaded: Boolean) {
        val row = SyncRevisionRow(revision.id, revision.entryId, revision.encode(), uploaded)
        if (syncDao.insert(row) == -1L) {
            val existing = syncDao.history(revision.entryId).single { it.id == revision.id }
            check(JournalRevision.decode(existing.payload) == revision)
            if (uploaded) syncDao.uploaded(revision.id)
        }
    }

    private suspend fun project(entryId: String) {
        val history = syncDao.history(entryId).map { JournalRevision.decode(it.payload) }
        val displays = resolveRevisions(history)
        syncDao.hideProjections(entryId)
        for (display in displays) {
            val revision = display.revision
            val displayId = display.entryId
            dao.upsert(checkNotNull(revision.entry).copy(id = displayId))
            dao.deletePhotos(displayId)
            dao.insertPhotos(revision.photos.mapIndexed { index, photo ->
                val id = if (display.conflict) stableUuid("photo:$displayId:${photo.id}") else photo.id
                JournalPhoto(PhotoFile(id, photoPath(photo.id)), displayId, index)
            })
            syncDao.project(SyncProjection(displayId, entryId, revision.id, visible = true, display.conflict))
        }
    }

    private fun revisionPhoto(photo: PhotoFile): RevisionPhoto {
        val id = checkedUuid(photo.relativePath.substringAfterLast('/'))
        require(photo.relativePath == photoPath(id))
        return RevisionPhoto(id, fileHash(photoFile(id), "SHA-256"))
    }

    internal fun photoFile(id: String): File = File(filesDir, photoPath(id))

    internal fun verifyPhoto(photo: RevisionPhoto, file: File): Boolean =
        file.isFile && fileHash(file, "SHA-256") == photo.sha256

    internal suspend fun installPhoto(photo: RevisionPhoto, temporary: File) = withPhotoStorage {
        val target = photoFile(photo.id)
        if (!target.exists()) {
            val directory = checkNotNull(target.parentFile)
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Photo directory unavailable")
            // 같은 내부 볼륨에서 완전히 받은 파일만 이름을 바꿔 설치한다.
            if (!temporary.renameTo(target)) throw IOException("Cannot install photo")
        }
        check(verifyPhoto(photo, target))
    }

    private fun photoPath(id: String) = "journal_photos/${checkedUuid(id)}"

    private suspend fun <T> withPhotoStorage(operation: suspend () -> T): T = withContext(Dispatchers.IO) {
        photoWrites.withLock { operation() }
    }
}
