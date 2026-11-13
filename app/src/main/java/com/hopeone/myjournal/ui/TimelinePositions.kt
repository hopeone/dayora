package com.hopeone.myjournal.ui

import java.time.LocalDate
import java.time.YearMonth

internal class TimelinePositions(entriesPerDate: Map<LocalDate, Int>) {
    private val dates = mutableMapOf<LocalDate, Int>()
    private val months = mutableMapOf<YearMonth, Int>()

    init {
        // 목록 제목 한 줄 뒤에 날짜 제목과 기록 카드가 이어진다.
        var index = 1
        for ((date, count) in entriesPerDate) {
            dates[date] = index
            months.putIfAbsent(YearMonth.from(date), index)
            index += 1 + count
        }
    }

    fun forDate(date: LocalDate): Int? = dates[date]
    fun forMonth(month: YearMonth): Int? = months[month]
}
