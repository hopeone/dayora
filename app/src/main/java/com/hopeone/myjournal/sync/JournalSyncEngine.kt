package com.hopeone.myjournal.sync

import com.hopeone.myjournal.data.JournalRepository
import com.hopeone.myjournal.data.SyncAccount
import com.hopeone.myjournal.data.SyncUploadId
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal class JournalSyncEngine(
    private val repository: JournalRepository,
    private val temporaryDirectory: File,
) {
    private val dao = repository.syncDao

    suspend fun sync(store: SyncStore, accountKey: String, checkAccount: () -> Unit = {}) =
        withContext(Dispatchers.IO) {
            // 한 로컬 보관함을 다른 Google 계정으로 자동 전송하지 않는다.
            dao.bind(SyncAccount(accountKey = accountKey))
            if (dao.accountKey() != accountKey) throw DifferentSyncAccount()
            checkAccount()
            // 이전 프로세스가 남긴 전송 임시 파일만 정리한다.
            temporaryDirectory.listFiles()?.filter { it.name.startsWith("drive-") && it.name.endsWith(".part") }
                ?.forEach { it.delete() }
            repository.seedLegacy()

            val remote = store.list().groupBy { it.name }.toMutableMap()
            val known = dao.revisionIds().toHashSet()
            val incoming = mutableListOf<JournalRevision>()
            for ((name, versions) in remote) {
                if (!name.startsWith(REVISION_PREFIX)) continue
                val id = checkedUuid(name.removePrefix(REVISION_PREFIX))
                if (id in known) continue
                check(versions.map { it.md5 }.distinct().size == 1)
                val revision = withTemporaryFile { file ->
                    store.download(versions.first(), file)
                    JournalRevision.decode(file.readText()).also { check(it.id == id) }
                }
                incoming += revision
            }

            val available = known + incoming.map { it.id }
            if (incoming.any { it.parent != null && it.parent !in available }) {
                throw IOException("Drive revision history is incomplete")
            }
            for (photo in incoming.flatMap { it.photos }.distinct()) {
                currentCoroutineContext().ensureActive()
                val destination = repository.photoFile(photo.id)
                if (repository.verifyPhoto(photo, destination)) continue
                check(!destination.exists()) // 일치하지 않는 원본은 덮어쓰지 않는다.
                val source = remote[photoName(photo)]?.firstOrNull() ?: throw IOException("Missing Drive photo")
                withTemporaryFile { file ->
                    store.download(source, file)
                    check(repository.verifyPhoto(photo, file))
                    checkAccount()
                    repository.installPhoto(photo, file)
                }
            }
            repository.importRevisions(incoming, checkAccount)

            for (row in dao.pending()) {
                currentCoroutineContext().ensureActive()
                checkAccount()
                val revision = JournalRevision.decode(row.payload)
                for (photo in revision.photos) {
                    val original = repository.photoFile(photo.id)
                    check(repository.verifyPhoto(photo, original))
                    ensureUploaded(store, remote, photoName(photo), original)
                }
                withTemporaryFile { file ->
                    file.writeText(row.payload)
                    ensureUploaded(store, remote, REVISION_PREFIX + revision.id, file)
                }
                // 사진과 변경 파일이 모두 서버에 반영되기 전까지 대기 상태를 유지한다.
                dao.uploaded(row.id)
            }
        }

    private suspend fun ensureUploaded(
        store: SyncStore, remote: MutableMap<String, List<DriveObject>>, name: String, file: File,
    ) {
        val existing = remote[name]
        if (existing != null) {
            val checksum = fileHash(file, "MD5")
            check(existing.all { it.md5 == checksum })
            return
        }
        if (dao.uploadId(name) == null) dao.reserve(SyncUploadId(name, store.allocateId()))
        remote[name] = listOf(store.upload(checkNotNull(dao.uploadId(name)), name, file))
    }

    private suspend fun <T> withTemporaryFile(block: suspend (File) -> T): T {
        if (!temporaryDirectory.isDirectory && !temporaryDirectory.mkdirs()) throw IOException("Sync directory unavailable")
        val file = File.createTempFile("drive-", ".part", temporaryDirectory)
        try {
            return block(file)
        } finally {
            file.delete()
        }
    }

    private fun photoName(photo: RevisionPhoto) = "mj1-photo-${photo.id}-${photo.sha256}"

    private companion object {
        const val REVISION_PREFIX = "mj1-revision-"
    }
}

internal class DifferentSyncAccount : IllegalStateException()
