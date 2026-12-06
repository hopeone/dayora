package com.hopeone.myjournal

import android.app.Application
import com.hopeone.myjournal.data.JournalDatabase
import com.hopeone.myjournal.data.JournalRepository
import androidx.work.WorkManager

class JournalApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // 이전 버전의 정기 및 즉시 동기화 예약만 정리한다.
        WorkManager.getInstance(this).cancelAllWorkByTag("journal-drive-sync")
    }
    // 화면을 회전하거나 다시 열어도 같은 Room 인스턴스를 사용한다.
    val repository: JournalRepository by lazy {
        val database = JournalDatabase.create(this)
        JournalRepository(database, this)
    }
}
