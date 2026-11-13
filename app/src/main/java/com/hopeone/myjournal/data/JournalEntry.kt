package com.hopeone.myjournal.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate

// UUID는 여러 기기의 기록을 합칠 때도 동일한 기록을 식별하는 데 사용할 수 있다.
@Entity(tableName = "journal_entries", indices = [Index(value = ["date", "createdAt"])])
data class JournalEntry(
    @PrimaryKey val id: String,
    val date: LocalDate,
    val title: String,
    val body: String,
    val createdAt: Instant,
    val updatedAt: Instant,
)
