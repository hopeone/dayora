package com.hopeone.myjournal

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.room.Room
import androidx.lifecycle.viewModelScope
import com.hopeone.myjournal.ui.EntryScreen
import com.hopeone.myjournal.ui.JournalViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withTimeout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hopeone.myjournal.data.JournalDatabase
import com.hopeone.myjournal.data.JournalRepository
import com.hopeone.myjournal.sync.DriveObject
import com.hopeone.myjournal.sync.JournalSyncEngine
import com.hopeone.myjournal.sync.SyncStore
import com.hopeone.myjournal.sync.fileHash
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.Instant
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
    fun manualBackupRestoresPhotosAndKeepsIndependentRecords() = runBlocking {
        Device().use { source ->
            Device().use { destination ->
                val cloud = TestDrive()
                val date = LocalDate.of(2026, 1, 1)
                val file = File(source.directory, "fixture.jpg").apply { writeText("test photo") }
                val photos = source.repo.importPhotos(listOf(Uri.fromFile(file)))
                source.repo.save(null, date, "Backup", "test entry", photos)
                destination.repo.save(null, date, "Local", "independent", emptyList())

                cloud.interruptAfterUpload = true
                try {
                    source.engine.backup(cloud, "Test device")
                    error("Expected simulated interruption")
                } catch (_: IOException) {
                    assertTrue(source.engine.backups(cloud).isEmpty())
                }
                source.engine.backup(cloud, "Test device")
                val backup = destination.engine.backups(cloud).single()
                assertEquals("Test device", backup.deviceName)
                assertEquals(1, backup.count)

                cloud.interruptDownload = true
                try {
                    destination.engine.restore(cloud, backup) {}
                    error("Expected simulated download failure")
                } catch (_: IOException) {
                    assertEquals("Local", destination.entries().single().entry.title)
                }

                destination.engine.restore(cloud, backup) {}
                val restored = destination.entries().single { it.entry.title == "Backup" }
                assertEquals("test photo", File(destination.directory, restored.photos.single().file.relativePath).readText())
                destination.repo.delete(restored.entry.id, restored)
                destination.engine.restore(cloud, backup) {}
                destination.engine.restore(cloud, backup) {}
                assertEquals(setOf("Backup", "Local"), destination.entries().map { it.entry.title }.toSet())
                assertEquals(2, destination.entries().size)
            }
        }
    }

    @Test
    fun showsLegacyBackupsAlongsideManualSnapshots() = runBlocking {
        Device().use { source ->
            Device().use { destination ->
                val cloud = TestDrive()
                source.repo.save(null, LocalDate.of(2026, 1, 1), "Legacy", "test", emptyList())
                val revision = source.repo.backupRevisions().single()
                val payload = File(source.directory, "legacy.json").apply { writeText(revision.encode()) }
                cloud.upload(cloud.allocateId(), "mj1-revision-${revision.id}", payload)
                val old = destination.engine.backups(cloud).single()
                assertEquals(null, old.deviceName)
                assertEquals(1, old.count)
                source.engine.backup(cloud, "Test device")
                assertEquals(2, destination.engine.backups(cloud).size)
                destination.engine.restore(cloud, old) {}
                assertEquals("Legacy", destination.entries().single().entry.title)
            }
        }
    }

    @Test
    fun combinesTextAndPhotoSearchAndUsesExplicitCreationDate() = runBlocking {
        Device().use { device ->
            val viewModel = JournalViewModel(device.repo)
            try {
                val day = LocalDate.of(2026, 1, 1)
                val otherDay = day.plusDays(1)
                val file = File(device.directory, "fixture.jpg").apply { writeText("test photo") }
                val photo = device.repo.importPhotos(listOf(Uri.fromFile(file)))
                device.repo.save(null, day, "Matched photo", "sample", photo)
                device.repo.save(null, otherDay, "Matched text", "sample", emptyList())
                device.repo.save(null, otherDay, "Different", "other", emptyList())

                viewModel.moveCalendar(day)
                viewModel.createEntry()
                assertEquals(LocalDate.now(), (viewModel.entryUi.value.screen as EntryScreen.Editor).date)
                viewModel.selectDate(day)
                viewModel.createEntry()
                assertEquals(day, (viewModel.entryUi.value.screen as EntryScreen.Editor).date)
                viewModel.selectedDayOnly.value = true
                withTimeout(5_000) {
                    assertEquals(setOf(day), viewModel.timeline.first { !it.loading && it.entryCount == 1 }.entriesByDate.keys)
                }
                viewModel.photosOnly.value = true
                viewModel.openSearch()
                viewModel.search("Matched")
                withTimeout(5_000) {
                    val result = viewModel.timeline.first {
                        !it.loading && it.entryCount == 1 && it.entriesByDate.values.flatten().single().photos.isNotEmpty()
                    }
                    assertEquals("Matched photo", result.entriesByDate.getValue(day).single().entry.title)
                }
            } finally {
                viewModel.viewModelScope.cancel()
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

        suspend fun entries() = repo.observeEntries().first()

        override fun close() {
            database.close()
            directory.deleteRecursively()
        }
    }

    private class TestDrive : SyncStore {
        private val files = linkedMapOf<String, Pair<DriveObject, ByteArray>>()
        var interruptAfterUpload = false
        var interruptDownload = false
        override suspend fun list() = files.values.map { it.first }
        override suspend fun allocateId() = UUID.randomUUID().toString()
        override suspend fun upload(id: String, name: String, source: File, description: String?): DriveObject {
            val remote = DriveObject(id, name, fileHash(source, "MD5"), Instant.EPOCH.toString(), description.orEmpty())
            val existing = files[id]
            if (existing == null) files[id] = remote to source.readBytes() else check(existing.first == remote)
            if (interruptAfterUpload) {
                interruptAfterUpload = false
                throw IOException("Simulated lost upload response")
            }
            return remote
        }
        override suspend fun download(remote: DriveObject, target: File) {
            if (interruptDownload && remote.name.startsWith("mj1-photo-")) {
                interruptDownload = false
                throw IOException("Simulated failed download")
            }
            target.writeBytes(checkNotNull(files[remote.id]).second)
        }
    }
}
