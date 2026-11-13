package com.hopeone.myjournal

import com.hopeone.myjournal.ui.CalendarSelection
import com.hopeone.myjournal.ui.TimelinePositions
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimelineNavigationTest {
    @Test
    fun findsMonthAndDateHeadersAcrossGroupsAndLeavesEmptyDatesInPlace() {
        val newest = LocalDate.of(2026, 1, 31)
        val sameMonth = newest.minusDays(1)
        val older = LocalDate.of(2025, 12, 20)
        val positions = TimelinePositions(linkedMapOf(newest to 3, sameMonth to 1, older to 2))
        assertEquals(1, positions.forMonth(YearMonth.from(newest)))
        assertEquals(5, positions.forDate(sameMonth))
        assertEquals(7, positions.forMonth(YearMonth.from(older)))
        assertNull(positions.forDate(newest.minusDays(2)))
        assertNull(positions.forMonth(YearMonth.of(2025, 11)))
        assertEquals(LocalDate.of(2026, 2, 28), CalendarSelection(newest).dateInMonth(1))
    }
}
