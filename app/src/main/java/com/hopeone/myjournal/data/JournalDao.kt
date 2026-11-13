package com.hopeone.myjournal.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Dao
interface JournalDao {
    // 전체 기록을 작성일 최신순으로 읽고, 같은 날은 최근에 생성한 기록을 먼저 표시한다.
    @Transaction
    @Query(
        """
        SELECT * FROM journal_entries
        WHERE id NOT IN (SELECT displayId FROM sync_projection WHERE visible = 0)
        ORDER BY date DESC, createdAt DESC, id ASC
        """
    )
    fun observeEntries(): Flow<List<EntryWithPhotos>>

    @Query("SELECT * FROM journal_photos WHERE entryId = :entryId ORDER BY position, id")
    suspend fun photosForEntry(entryId: String): List<JournalPhoto>

    @Query("SELECT relativePath FROM journal_photos")
    suspend fun photoPaths(): List<String>

    @Insert
    suspend fun insertPhotos(photos: List<JournalPhoto>)

    @Query("DELETE FROM journal_photos WHERE entryId = :entryId")
    suspend fun deletePhotos(entryId: String)

    @Insert
    suspend fun insert(entry: JournalEntry)

    @Upsert
    suspend fun upsert(entry: JournalEntry)

    // 작성일을 옮기거나 본문을 수정해도 원래 ID와 생성 시각은 유지한다.
    @Query(
        """
        UPDATE journal_entries SET date = :date, title = :title, body = :body, updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun update(id: String, date: LocalDate, title: String, body: String, updatedAt: Instant): Int

    @Query("DELETE FROM journal_entries WHERE id = :id")
    suspend fun delete(id: String)
}
