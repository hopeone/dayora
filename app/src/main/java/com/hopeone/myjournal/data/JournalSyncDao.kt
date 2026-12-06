package com.hopeone.myjournal.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

@Entity(tableName = "sync_revisions", indices = [Index("entryId")])
internal data class SyncRevisionRow(
    @PrimaryKey val id: String,
    val entryId: String,
    val payload: String,
    val uploaded: Boolean,
)

@Entity(tableName = "sync_projection", indices = [Index("entryId")])
data class SyncProjection(
    @PrimaryKey val displayId: String,
    val entryId: String,
    val revisionId: String,
    val visible: Boolean,
    val conflict: Boolean,
)

@Entity(tableName = "sync_upload_ids")
internal data class SyncUploadId(@PrimaryKey val name: String, val driveId: String)

@Entity(tableName = "sync_account")
internal data class SyncAccount(@PrimaryKey val slot: Int = 1, val accountKey: String)

@Dao
internal interface JournalSyncDao {
    @Query("SELECT * FROM journal_entries WHERE id NOT IN (SELECT displayId FROM sync_projection)")
    suspend fun legacyEntries(): List<JournalEntry>

    @Query("SELECT * FROM journal_entries WHERE id = :id")
    suspend fun entry(id: String): JournalEntry?

    @Query("SELECT * FROM sync_revisions WHERE entryId = :id")
    suspend fun history(id: String): List<SyncRevisionRow>

    @Query("SELECT * FROM sync_revisions")
    suspend fun allRevisions(): List<SyncRevisionRow>

    @Query("SELECT id FROM sync_revisions")
    suspend fun revisionIds(): List<String>

    @Query("SELECT * FROM sync_revisions WHERE uploaded = 0 ORDER BY rowid")
    suspend fun pending(): List<SyncRevisionRow>

    @Query("SELECT EXISTS(SELECT 1 FROM sync_revisions WHERE uploaded = 0)")
    suspend fun hasPending(): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(revision: SyncRevisionRow): Long

    @Query("UPDATE sync_revisions SET uploaded = 1 WHERE id = :id")
    suspend fun uploaded(id: String)

    @Query("SELECT * FROM sync_projection WHERE displayId = :id")
    suspend fun projection(id: String): SyncProjection?

    @Query("UPDATE sync_projection SET visible = 0 WHERE entryId = :id")
    suspend fun hideProjections(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun project(projection: SyncProjection)

    @Query("SELECT driveId FROM sync_upload_ids WHERE name = :name")
    suspend fun uploadId(name: String): String?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun reserve(id: SyncUploadId)

    @Query("SELECT accountKey FROM sync_account WHERE slot = 1")
    suspend fun accountKey(): String?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun bind(account: SyncAccount)
}
