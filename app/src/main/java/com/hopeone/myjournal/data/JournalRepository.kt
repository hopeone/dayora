package com.hopeone.myjournal.data

import java.time.Instant
import java.time.LocalDate
import java.util.UUID

// 화면에서 SQL이나 저장 형식을 직접 다루지 않도록 기록 조회와 저장을 모은다.
class JournalRepository(private val dao: JournalDao) {
    fun observeEntries() = dao.observeEntries()

    suspend fun save(id: String?, date: LocalDate, title: String, body: String) {
        require(title.isNotBlank() || body.isNotBlank())
        val now = Instant.now()
        if (id == null) {
            val entry = JournalEntry(UUID.randomUUID().toString(), date, title.trim(), body, now, now)
            dao.insert(entry)
        } else {
            // 수정 대상이 사라졌다면 새 기록을 만들지 않고 화면에 실패를 알린다.
            check(dao.update(id, date, title.trim(), body, now) == 1)
        }
    }

    suspend fun delete(id: String) = dao.delete(id)
}
