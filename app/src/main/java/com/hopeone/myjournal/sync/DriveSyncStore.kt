package com.hopeone.myjournal.sync

import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject

internal class DriveHttpError(val status: Int, val retryable: Boolean) : IOException("Drive HTTP $status")
internal data class DriveObject(val id: String, val name: String, val md5: String, val createdTime: String = "", val description: String = "")

internal interface SyncStore {
    suspend fun list(): List<DriveObject>
    suspend fun allocateId(): String
    suspend fun upload(id: String, name: String, source: File, description: String? = null): DriveObject
    suspend fun download(remote: DriveObject, target: File)
}

internal class DriveSyncStore(private val token: String) : SyncStore {
    override suspend fun list(): List<DriveObject> {
        val files = mutableListOf<DriveObject>()
        var page: String? = null
        do {
            val query = "spaces=appDataFolder&pageSize=1000&fields=nextPageToken,files(id,name,md5Checksum,createdTime,description)" +
                "&q=" + Uri.encode("trashed = false and (name contains 'mj1-revision-' or name contains 'mj1-photo-' or name contains 'mj1-backup-')")
            val response = request("/drive/v3/files?$query" + (page?.let { "&pageToken=${Uri.encode(it)}" } ?: "")) {
                JSONObject(it.reader(Charsets.UTF_8).readText())
            }
            val array = response.optJSONArray("files") ?: JSONArray()
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                files += item.toDriveObject()
            }
            page = response.optString("nextPageToken").ifBlank { null }
        } while (page != null)
        return files
    }

    override suspend fun allocateId(): String =
        request("/drive/v3/files/generateIds?count=1&space=appDataFolder") {
            JSONObject(it.reader(Charsets.UTF_8).readText()).getJSONArray("ids").getString(0)
        }

    override suspend fun upload(id: String, name: String, source: File, description: String?): DriveObject {
        val boundary = UUID.randomUUID().toString()
        val metadata = JSONObject().put("id", id).put("name", name)
            .put("parents", JSONArray().put("appDataFolder"))
        if (description != null) metadata.put("description", description)
        val header = ("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n" +
            "--$boundary\r\nContent-Type: application/octet-stream\r\n\r\n").toByteArray()
        val footer = "\r\n--$boundary--\r\n".toByteArray()
        val remote = try {
            request("/upload/drive/v3/files?uploadType=multipart&fields=id,name,md5Checksum,createdTime,description", setup = { connection ->
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
                connection.setFixedLengthStreamingMode(header.size.toLong() + source.length() + footer.size)
                connection.outputStream.use { output ->
                    output.write(header)
                    source.inputStream().use { transfer(it, output) }
                    output.write(footer)
                }
            }) { JSONObject(it.reader(Charsets.UTF_8).readText()).toDriveObject() }
        } catch (error: DriveHttpError) {
            if (error.status != 409) throw error
            // 재시도에서 이미 존재하면 동일한 내용인지 확인한 뒤 성공으로 처리한다.
            request("/drive/v3/files/${Uri.encode(id)}?fields=id,name,md5Checksum,createdTime,description") {
                JSONObject(it.reader(Charsets.UTF_8).readText()).toDriveObject()
            }
        }
        check(remote.name == name && remote.md5 == fileHash(source, "MD5"))
        return remote
    }

    override suspend fun download(remote: DriveObject, target: File) {
        request("/drive/v3/files/${Uri.encode(remote.id)}?alt=media") { input ->
            target.outputStream().use { transfer(input, it) }
        }
        if (remote.md5 != fileHash(target, "MD5")) throw IOException("Incomplete Drive download")
    }

    private suspend fun <T> request(
        path: String,
        setup: suspend (HttpURLConnection) -> Unit = {},
        read: suspend (InputStream) -> T,
    ): T {
        currentCoroutineContext().ensureActive()
        val connection = URL("https://www.googleapis.com$path").openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("Authorization", "Bearer $token")
            setup(connection)
            val status = connection.responseCode
            if (status !in 200..299) {
                val rateLimited = status == 403 && connection.errorStream?.bufferedReader()?.use {
                    val buffer = CharArray(4096)
                    val length = it.read(buffer)
                    length > 0 && String(buffer, 0, length).contains("rateLimitExceeded", ignoreCase = true)
                } == true
                throw DriveHttpError(status, rateLimited || status == 408 || status == 429 || status >= 500)
            }
            return connection.inputStream.use { read(it) }
        } finally {
            connection.disconnect()
        }
    }

    private fun JSONObject.toDriveObject() = DriveObject(getString("id"), getString("name"), optString("md5Checksum"), optString("createdTime"), optString("description"))
}

private suspend fun transfer(input: InputStream, output: java.io.OutputStream) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        currentCoroutineContext().ensureActive()
        val count = input.read(buffer)
        if (count < 0) break
        output.write(buffer, 0, count)
    }
}

internal fun fileHash(file: File, algorithm: String): String {
    val digest = MessageDigest.getInstance(algorithm)
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
