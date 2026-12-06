package com.hopeone.myjournal.sync

import com.hopeone.myjournal.data.JournalRepository
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal data class DriveBackup(
    val remote: DriveObject?,
    val deviceName: String?,
    val createdAt: Instant,
    val count: Int,
    val legacy: List<JournalRevision> = emptyList(),
)

/** 이전 앱과 같은 revision/photo 객체를 쓰고, 새 백업의 범위만 별도 목록으로 저장한다. */
internal class JournalSyncEngine(
    private val repository: JournalRepository,
    private val temporaryDirectory: File,
) {
    suspend fun backup(store: SyncStore, deviceName: String): DriveBackup = withContext(Dispatchers.IO) {
        val revisions = repository.backupRevisions()
        val remote = store.list().groupBy { it.name }.toMutableMap()
        for (photo in revisions.flatMap { it.photos }.distinct()) {
            val original = repository.photoFile(photo.id)
            check(repository.verifyPhoto(photo, original))
            ensureUploaded(store, remote, photoName(photo), original)
        }
        for (revision in revisions) {
            withTemporaryFile { file ->
                file.writeText(revision.encode())
                ensureUploaded(store, remote, revisionName(revision.id), file)
            }
        }
        val count = visibleCount(revisions)
        val description = JSONObject().put("deviceName", deviceName).put("count", count).toString()
        // 원본 사진과 변경 이력이 모두 저장된 뒤에만 복원 목록에 나타난다.
        val completed = withTemporaryFile { file ->
            file.writeText(JSONObject().put("format", 1).put("revisions", JSONArray(revisions.map { it.id })).toString())
            store.upload(store.allocateId(), "mj1-backup-${UUID.randomUUID()}", file, description)
        }
        toBackup(completed)
    }

    suspend fun backups(store: SyncStore): List<DriveBackup> = withContext(Dispatchers.IO) {
        val remote = store.list().groupBy { it.name }
        val snapshots = remote.filterKeys { it.startsWith("mj1-backup-") }.values.flatten().map(::toBackup)
        // 이전 형식에는 기기 이름과 스냅샷 경계가 없어 변경 이력 전체를 하나의 복원 항목으로 제공한다.
        val legacyFiles = remote.filterKeys { it.startsWith("mj1-revision-") }
            .mapValues { (_, files) -> files.filter { it.description != "dayora-manual" } }
            .filterValues { it.isNotEmpty() }
        val legacy = if (legacyFiles.isNotEmpty()) {
            val revisions = legacyFiles.keys.map { readRevision(store, remote, it.removePrefix("mj1-revision-")) }
            val date = legacyFiles.values.flatten().maxOf { Instant.parse(it.createdTime) }
            listOf(DriveBackup(null, null, date, visibleCount(revisions), revisions))
        } else emptyList()
        (snapshots + legacy).sortedByDescending { it.createdAt }
    }

    suspend fun restore(store: SyncStore, backup: DriveBackup, checkAccount: () -> Unit) =
        withContext(Dispatchers.IO) {
            val remote = store.list().groupBy { it.name }
            val revisions = if (backup.remote == null) backup.legacy else {
                val ids = withTemporaryFile { file ->
                    store.download(backup.remote, file)
                    val payload = JSONObject(file.readText())
                    require(payload.getInt("format") == 1)
                    val array = payload.getJSONArray("revisions")
                    List(array.length()) { checkedUuid(array.getString(it)) }.also {
                        require(it.distinct().size == it.size)
                    }
                }
                ids.map { readRevision(store, remote, it) }
            }
            require(visibleCount(revisions) == backup.count)
            // 모든 사진을 검증한 뒤에만 Room 트랜잭션에서 기록을 반영한다.
            for (photo in revisions.flatMap { it.photos }.distinct()) {
                val destination = repository.photoFile(photo.id)
                if (repository.verifyPhoto(photo, destination)) continue
                check(!destination.exists())
                withTemporaryFile { file ->
                    store.download(remote.getValue(photoName(photo)).first(), file)
                    check(repository.verifyPhoto(photo, file))
                    checkAccount()
                    repository.installPhoto(photo, file)
                }
            }
            repository.importRevisions(revisions, checkAccount, restoreVisible = true)
        }

    private fun visibleCount(revisions: List<JournalRevision>): Int =
        revisions.groupBy { it.entryId }.values.sumOf { resolveRevisions(it).size }

    private fun toBackup(file: DriveObject): DriveBackup {
        val metadata = JSONObject(file.description)
        return DriveBackup(file, metadata.getString("deviceName"), Instant.parse(file.createdTime), metadata.getInt("count"))
    }

    private suspend fun readRevision(store: SyncStore, remote: Map<String, List<DriveObject>>, id: String) =
        withTemporaryFile { file ->
            val copies = remote.getValue(revisionName(checkedUuid(id)))
            check(copies.map { it.md5 }.distinct().size == 1)
            store.download(copies.first(), file)
            JournalRevision.decode(file.readText()).also { check(it.id == id) }
        }

    private suspend fun ensureUploaded(
        store: SyncStore, remote: MutableMap<String, List<DriveObject>>, name: String, file: File,
    ) {
        val existing = remote[name]
        if (existing == null) remote[name] = listOf(store.upload(store.allocateId(), name, file, "dayora-manual"))
        else check(existing.all { it.md5 == fileHash(file, "MD5") })
    }

    private suspend fun <T> withTemporaryFile(block: suspend (File) -> T): T {
        check(temporaryDirectory.isDirectory || temporaryDirectory.mkdirs())
        val file = File.createTempFile("drive-", ".part", temporaryDirectory)
        try {
            return block(file)
        } finally {
            file.delete()
        }
    }

    private fun revisionName(id: String) = "mj1-revision-$id"
    private fun photoName(photo: RevisionPhoto) = "mj1-photo-${photo.id}-${photo.sha256}"
}
