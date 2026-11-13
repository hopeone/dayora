package com.hopeone.myjournal

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hopeone.myjournal.data.JournalDatabase
import com.hopeone.myjournal.data.JournalRepository
import java.io.File
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JournalPhotoStorageTest {
    @Test
    fun migrationsAndHistoryPreserveOriginalPhotos() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val testId = UUID.randomUUID().toString()
        val databaseName = "migration-$testId.db"
        val directory = File(app.cacheDir, testId).apply { mkdirs() }
        val context = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = directory
        }
        val date = LocalDate.of(2025, 4, 18)
        val path = app.getDatabasePath(databaseName)
        path.parentFile?.mkdirs()
        // 기존 스키마로 사진 없는 기록을 만든 뒤, 실제 Room 마이그레이션으로 연다.
        SQLiteDatabase.openOrCreateDatabase(path, null).use { old ->
            old.execSQL(
                "CREATE TABLE journal_entries (id TEXT NOT NULL PRIMARY KEY, date INTEGER NOT NULL, " +
                    "title TEXT NOT NULL, body TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)",
            )
            old.execSQL("CREATE INDEX index_journal_entries_date_createdAt ON journal_entries(date, createdAt)")
            old.execSQL(
                "INSERT INTO journal_entries VALUES (?, ?, ?, ?, ?, ?)",
                arrayOf<Any>(testId, date.toEpochDay(), "기존 기록", "기존 본문", 100L, 200L),
            )
            old.version = 1
        }
        val db = Room.databaseBuilder(app, JournalDatabase::class.java, databaseName)
            .addMigrations(JournalDatabase.migration1To2, JournalDatabase.migration2To3)
            .build()
        try {
            val repository = JournalRepository(db, context)
            val old = repository.observeEntries().first().single()
            assertEquals(testId, old.entry.id)
            assertEquals("기존 본문", old.entry.body)
            assertTrue(old.photos.isEmpty())

            val image = File(directory, "fixture.png")
            val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            val uri = Uri.fromFile(image)
            val files = repository.importPhotos(listOf(uri, uri))
            assertEquals(2, files.map { it.id }.distinct().size)
            assertTrue(files.all { image.readBytes().contentEquals(File(directory, it.relativePath).readBytes()) })
            repository.save(testId, date, old.entry.title, old.entry.body, files)
            val withPhotos = repository.observeEntries().first().single()
            assertEquals(files, withPhotos.photos.map { it.file })
            assertEquals(listOf(0, 1), withPhotos.photos.map { it.position })

            val draft = repository.importPhotos(listOf(uri))
            repository.discardDraftPhotos(draft)
            assertFalse(File(directory, draft.single().relativePath).exists())
            assertEquals(files, repository.observeEntries().first().single().photos.map { it.file })

            repository.save(testId, date.plusDays(1), "수정 제목", "수정 본문", files.drop(1))
            val edited = repository.observeEntries().first().single()
            assertEquals(testId, edited.entry.id)
            assertEquals(old.entry.createdAt, edited.entry.createdAt)
            assertEquals(date.plusDays(1), edited.entry.date)
            assertEquals(files.last(), edited.photos.single().file)
            assertEquals(0, edited.photos.single().position)
            assertTrue(File(directory, files.first().relativePath).exists())

            repository.delete(testId)
            assertTrue(repository.observeEntries().first().isEmpty())
            assertTrue(File(directory, files.last().relativePath).exists())
        } finally {
            db.close()
            app.deleteDatabase(databaseName)
            directory.deleteRecursively()
        }
    }

    @Test
    fun versionTwoPhotoAndEntrySurviveUpgrade() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val id = UUID.randomUUID().toString()
        val photoId = UUID.randomUUID().toString()
        val name = "migration-v2-$id.db"
        val directory = File(app.cacheDir, id).apply { mkdirs() }
        val context = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = directory
        }
        val original = File(directory, "journal_photos/$photoId")
        original.parentFile?.mkdirs()
        original.writeText("original photo")
        val path = app.getDatabasePath(name)
        path.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { old ->
            old.execSQL("CREATE TABLE journal_entries (id TEXT NOT NULL PRIMARY KEY, date INTEGER NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
            old.execSQL("CREATE INDEX index_journal_entries_date_createdAt ON journal_entries(date, createdAt)")
            old.execSQL("CREATE TABLE journal_photos (id TEXT NOT NULL PRIMARY KEY, relativePath TEXT NOT NULL, entryId TEXT NOT NULL, position INTEGER NOT NULL, FOREIGN KEY(entryId) REFERENCES journal_entries(id) ON DELETE CASCADE)")
            old.execSQL("CREATE INDEX index_journal_photos_entryId_position ON journal_photos(entryId, position)")
            old.execSQL("INSERT INTO journal_entries VALUES (?, 100, 'v2 title', 'v2 body', 200, 300)", arrayOf(id))
            old.execSQL("INSERT INTO journal_photos VALUES (?, ?, ?, 0)", arrayOf(photoId, "journal_photos/$photoId", id))
            old.version = 2
        }
        val db = Room.databaseBuilder(app, JournalDatabase::class.java, name)
            .addMigrations(JournalDatabase.migration2To3).build()
        try {
            val repository = JournalRepository(db, context)
            val before = repository.observeEntries().first().single()
            assertEquals("v2 body", before.entry.body)
            assertEquals(photoId, before.photos.single().file.id)
            repository.seedLegacy()
            val after = repository.observeEntries().first().single()
            assertEquals(before.entry, after.entry)
            assertEquals(before.photos, after.photos)
            assertEquals("original photo", original.readText())
            assertEquals(1, repository.syncDao.pending().size)
        } finally {
            db.close()
            app.deleteDatabase(name)
            directory.deleteRecursively()
        }
    }
}
