package com.hopeone.myjournal

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hopeone.myjournal.data.JournalDatabase
import com.hopeone.myjournal.data.JournalRepository
import com.hopeone.myjournal.sync.DifferentSyncAccount
import com.hopeone.myjournal.sync.DriveObject
import com.hopeone.myjournal.sync.JournalSyncEngine
import com.hopeone.myjournal.sync.SyncStore
import com.hopeone.myjournal.sync.fileHash
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JournalTwoDeviceSyncTest {
    @Test
    fun mergesTwoDevicesAndPreservesConflictingEditsPhotosAndTombstones() = runBlocking {
        Device().use { a ->
            Device().use { b ->
                val cloud = TestDrive()
                val date = LocalDate.of(2026, 1, 1)
                val originals = listOf("photo-a", "photo-b")
                val photos = a.repo.importPhotos(originals.mapIndexed { index, data ->
                    Uri.fromFile(File(a.directory, "fixture-$index").apply { writeText(data) })
                })
                a.repo.save(null, date, "A", "first", photos)
                b.repo.save(null, date, "B", "independent", emptyList())
                val initial = a.entries().single()

                cloud.interruptAfterUpload = true
                try {
                    a.sync(cloud)
                    error("Expected simulated transfer interruption")
                } catch (_: IOException) {
                    assertTrue(a.repo.syncDao.pending().isNotEmpty())
                    assertTrue(photos.all { File(a.directory, it.relativePath).isFile })
                }
                a.sync(cloud)
                b.sync(cloud)
                a.sync(cloud)
                assertEquals(2, a.entries().size)
                assertEquals(a.entries(), b.entries())
                assertEquals(originals, b.entries().single { it.entry.id == initial.entry.id }.photos.map {
                    File(b.directory, it.file.relativePath).readText()
                })
                assertEquals(cloud.names().size, cloud.names().distinct().size)
                assertTrue(a.repo.syncDao.pending().isEmpty())
                assertTrue(b.repo.syncDao.pending().isEmpty())

                val id = initial.entry.id
                val aBase = a.entries().single { it.entry.id == id }
                val bBase = b.entries().single { it.entry.id == id }
                a.repo.save(id, date.plusDays(1), "A edit", "left", aBase.photos.map { it.file }.reversed(), aBase)
                b.repo.save(id, date.plusDays(2), "B edit", "right", bBase.photos.map { it.file }.drop(1), bBase)
                b.sync(cloud)
                a.sync(cloud)
                b.sync(cloud)
                val both = a.entries().filter { it.sync?.entryId == id }
                assertEquals(setOf("left", "right"), both.map { it.entry.body }.toSet())
                assertEquals(1, both.count { it.sync?.conflict == true })
                assertEquals(a.entries(), b.entries())
                assertEquals(originals.reversed(), both.single { it.entry.body == "left" }.photos.map {
                    File(a.directory, it.file.relativePath).readText()
                })

                val editing = b.entries().single { it.entry.id == id }
                a.repo.delete(id, a.entries().single { it.entry.id == id })
                b.repo.save(id, date, "Offline edit", "kept after delete", editing.photos.map { it.file }, editing)
                a.sync(cloud)
                b.sync(cloud)
                a.sync(cloud)
                assertTrue(a.entries().none { it.entry.id == id })
                assertTrue(a.entries().any { it.entry.body == "kept after delete" && it.sync?.conflict == true })
                assertEquals(a.entries(), b.entries())
                assertTrue(photos.all { File(a.directory, it.relativePath).isFile })

                val independent = a.entries().single { it.entry.title == "B" }
                a.repo.delete(independent.entry.id, independent)
                a.sync(cloud)
                b.sync(cloud)
                assertTrue(b.entries().none { it.entry.id == independent.entry.id })
                val other = TestDrive()
                try {
                    a.engine.sync(other, "different-account")
                    error("Expected account mismatch")
                } catch (_: DifferentSyncAccount) {
                    assertTrue(other.names().isEmpty())
                }
            }
        }
    }

    private class Device : AutoCloseable {
        private val app = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(app.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        private val context = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = directory
        }
        private val database = Room.inMemoryDatabaseBuilder(app, JournalDatabase::class.java).build()
        val repo = JournalRepository(database, context)
        val engine = JournalSyncEngine(repo, File(directory, "staging"))

        suspend fun sync(store: SyncStore) = engine.sync(store, "same-account")
        suspend fun entries() = repo.observeEntries().first()

        override fun close() {
            database.close()
            directory.deleteRecursively()
        }
    }

    private class TestDrive : SyncStore {
        private val files = linkedMapOf<String, Pair<DriveObject, ByteArray>>()
        var interruptAfterUpload = false
        fun names() = files.values.map { it.first.name }
        override suspend fun list() = files.values.map { it.first }
        override suspend fun allocateId() = UUID.randomUUID().toString()
        override suspend fun upload(id: String, name: String, source: File): DriveObject {
            val remote = DriveObject(id, name, fileHash(source, "MD5"))
            val existing = files[id]
            if (existing == null) files[id] = remote to source.readBytes() else check(existing.first == remote)
            if (interruptAfterUpload) {
                interruptAfterUpload = false
                throw IOException("Simulated lost upload response")
            }
            return remote
        }
        override suspend fun download(remote: DriveObject, target: File) {
            target.writeBytes(checkNotNull(files[remote.id]).second)
        }
    }
}
