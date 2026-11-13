package com.hopeone.myjournal.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Relation

// 경로는 앱 내부 저장소 기준 상대 경로이며, 사진 UUID는 파일과 함께 유지한다.
data class PhotoFile(val id: String, val relativePath: String)

@Entity(
    tableName = "journal_photos",
    primaryKeys = ["id"],
    foreignKeys = [
        ForeignKey(
            entity = JournalEntry::class,
            parentColumns = ["id"],
            childColumns = ["entryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["entryId", "position"])],
)
data class JournalPhoto(
    @Embedded val file: PhotoFile,
    val entryId: String,
    val position: Int,
)

data class EntryWithPhotos(
    @Embedded val entry: JournalEntry,
    @Relation(parentColumn = "id", entityColumn = "entryId")
    val photos: List<JournalPhoto>,
    @Relation(parentColumn = "id", entityColumn = "displayId")
    val sync: SyncProjection? = null,
)
