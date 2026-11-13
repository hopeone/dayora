package com.hopeone.myjournal.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// 화면에서 SQL이나 저장 형식을 직접 다루지 않도록 기록 조회와 저장을 모은다.
class JournalRepository(private val database: JournalDatabase, context: Context) {
    private val dao = database.journalDao()
    private val storage = JournalPhotoStorage(context.applicationContext)
    private val photoWrites = Mutex()
    private var cleanedAtStartup = false

    fun observeEntries() = dao.observeEntries()
        .onStart { withPhotoStorage { } }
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

    suspend fun save(id: String?, date: LocalDate, title: String, body: String, photos: List<PhotoFile>) =
        withPhotoStorage {
            require(title.isNotBlank() || body.isNotBlank() || photos.isNotEmpty())
            val now = Instant.now()
            val entryId = id ?: UUID.randomUUID().toString()
            val keep = photos.mapTo(hashSetOf()) { it.id }
            // 기록과 사진 순서를 함께 저장한 뒤, 더 이상 연결되지 않은 파일을 지운다.
            val removed = database.withTransaction {
                if (id == null) {
                    dao.insert(JournalEntry(entryId, date, title.trim(), body, now, now))
                } else {
                    check(dao.update(entryId, date, title.trim(), body, now) == 1)
                }
                val previous = dao.photosForEntry(entryId)
                dao.deletePhotos(entryId)
                dao.insertPhotos(photos.mapIndexed { index, photo -> JournalPhoto(photo, entryId, index) })
                previous.filterNot { it.file.id in keep }
            }
            removed.forEach { storage.delete(it.file.relativePath) }
        }

    suspend fun delete(id: String) = withPhotoStorage {
        val photos = database.withTransaction {
            val attached = dao.photosForEntry(id)
            dao.delete(id)
            attached
        }
        photos.forEach { storage.delete(it.file.relativePath) }
    }

    private suspend fun <T> withPhotoStorage(operation: suspend () -> T): T = withContext(Dispatchers.IO) {
        photoWrites.withLock {
            // 저장 전 앱이 종료됐거나 삭제 직후 중단된 경우 남은 파일을 다음 실행에서 정리한다.
            if (!cleanedAtStartup) {
                storage.removeUnreferenced(dao.photoPaths().toSet())
                cleanedAtStartup = true
            }
            operation()
        }
    }
}
