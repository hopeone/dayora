package com.hopeone.myjournal.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.Instant
import java.time.LocalDate

@Database(
    entities = [
        JournalEntry::class, JournalPhoto::class, SyncRevisionRow::class, SyncProjection::class,
        SyncUploadId::class, SyncAccount::class,
    ],
    version = 3,
    exportSchema = true,
)
@TypeConverters(JournalDateConverters::class)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun journalDao(): JournalDao
    internal abstract fun syncDao(): JournalSyncDao

    companion object {
        internal val migration2To3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS sync_revisions (id TEXT NOT NULL PRIMARY KEY, entryId TEXT NOT NULL, payload TEXT NOT NULL, uploaded INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sync_revisions_entryId ON sync_revisions(entryId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS sync_projection (displayId TEXT NOT NULL PRIMARY KEY, entryId TEXT NOT NULL, revisionId TEXT NOT NULL, visible INTEGER NOT NULL, conflict INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sync_projection_entryId ON sync_projection(entryId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS sync_upload_ids (name TEXT NOT NULL PRIMARY KEY, driveId TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS sync_account (slot INTEGER NOT NULL PRIMARY KEY, accountKey TEXT NOT NULL)")
            }
        }
        // 버전 1의 기록 테이블은 건드리지 않고 첨부 사진 테이블만 추가한다.
        internal val migration1To2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS journal_photos (
                        id TEXT NOT NULL PRIMARY KEY,
                        relativePath TEXT NOT NULL,
                        entryId TEXT NOT NULL,
                        position INTEGER NOT NULL,
                        FOREIGN KEY(entryId) REFERENCES journal_entries(id) ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_journal_photos_entryId_position " +
                        "ON journal_photos(entryId, position)",
                )
            }
        }

        fun create(context: Context): JournalDatabase =
            Room.databaseBuilder(context.applicationContext, JournalDatabase::class.java, "journal.db")
                .addMigrations(migration1To2, migration2To3)
                .build()
    }
}

class JournalDateConverters {
    // 작성일은 시간대가 없는 날짜로 저장하므로 여행 중에도 달력에서 같은 날에 남는다.
    @TypeConverter
    fun encodeDate(date: LocalDate): Long = date.toEpochDay()

    @TypeConverter
    fun decodeDate(epochDay: Long): LocalDate = LocalDate.ofEpochDay(epochDay)

    // 생성·수정 시각은 UTC 기준의 밀리초로 저장하고 화면에서 현지 시각으로 변환한다.
    @TypeConverter
    fun encodeTime(time: Instant): Long = time.toEpochMilli()

    @TypeConverter
    fun decodeTime(epochMillis: Long): Instant = Instant.ofEpochMilli(epochMillis)
}
