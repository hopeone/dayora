package com.hopeone.myjournal.ui

import java.time.LocalDate
import java.time.YearMonth

internal class TimelinePositions(entriesPerDate: Map<LocalDate, Int>) {
    private val dates = mutableMapOf<LocalDate, Int>()
    private val months = mutableMapOf<YearMonth, Int>()

    init {
        // 전체 기록 헤더는 목록 밖에 고정되므로 첫 날짜 제목이 0번이다.
        var index = 0
        for ((date, count) in entriesPerDate) {
            dates[date] = index
            months.putIfAbsent(YearMonth.from(date), index)
            index += 1 + count
        }
    }

    fun forDate(date: LocalDate): Int? = dates[date]
    fun forMonth(month: YearMonth): Int? = months[month]
}
