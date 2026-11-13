package com.hopeone.myjournal.data

import android.content.Context
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class JournalPhotoStorage(context: Context) {
    private val resolver = context.contentResolver
    private val filesDir = context.filesDir
    private val directory = File(filesDir, "journal_photos")

    suspend fun copyFrom(uri: Uri): PhotoFile {
        val id = UUID.randomUUID().toString()
        val relativePath = "journal_photos/$id"
        val destination = File(filesDir, relativePath)
        check(directory.isDirectory || directory.mkdirs()) { "Photo directory unavailable" }

        // 선택한 URI에 접근할 수 있는 동안 원본 바이트를 앱 내부 저장소로 복사한다.
        try {
            val source = resolver.openInputStream(uri) ?: throw IOException("Photo unavailable")
            source.use { input ->
                destination.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val length = input.read(buffer)
                        if (length < 0) break
                        output.write(buffer, 0, length)
                    }
                }
            }
            if (destination.length() == 0L) throw IOException("Empty photo")
            return PhotoFile(id, relativePath)
        } catch (error: Exception) {
            delete(relativePath)
            throw error
        }
    }

    fun delete(relativePath: String) {
        if (!relativePath.startsWith("journal_photos/")) return
        val name = relativePath.substringAfter('/')
        if (!photoName.matches(name)) return
        val file = File(directory, name)
        if (!file.delete() && file.exists()) Log.w("JournalPhotoStorage", "Photo cleanup deferred")
    }

    fun removeUnreferenced(keptPaths: Set<String>) {
        directory.list()?.forEach { name ->
            val path = "journal_photos/$name"
            if (path !in keptPaths) delete(path)
        }
    }

    private companion object {
        val photoName = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
    }
}
