package com.hopeone.myjournal.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.time.Instant
import java.time.LocalDate

@Database(entities = [JournalEntry::class], version = 1, exportSchema = true)
@TypeConverters(JournalDateConverters::class)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun journalDao(): JournalDao

    companion object {
        fun create(context: Context): JournalDatabase =
            Room.databaseBuilder(context.applicationContext, JournalDatabase::class.java, "journal.db")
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
