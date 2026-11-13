package com.hopeone.myjournal

import android.app.Application
import com.hopeone.myjournal.data.JournalDatabase
import com.hopeone.myjournal.data.JournalRepository

class JournalApplication : Application() {
    // 화면을 회전하거나 다시 열어도 같은 Room 인스턴스를 사용한다.
    val repository: JournalRepository by lazy {
        val database = JournalDatabase.create(this)
        JournalRepository(database.journalDao())
    }
}
