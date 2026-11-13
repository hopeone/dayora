package com.hopeone.myjournal

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.hopeone.myjournal.data.EntryWithPhotos
import com.hopeone.myjournal.data.JournalEntry
import com.hopeone.myjournal.ui.CalendarSelection
import com.hopeone.myjournal.ui.TimelineScreen
import com.hopeone.myjournal.ui.TimelineState
import com.hopeone.myjournal.ui.formatDate
import com.hopeone.myjournal.ui.formatMonth
import com.hopeone.myjournal.ui.theme.MyjournalTheme
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import org.junit.Rule
import org.junit.Test

class TimelineCalendarTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun calendarJumpsWithoutMovingForEmptyDatesAndFollowsUserScroll() {
        val march = LocalDate.of(2026, 3, 20)
        val february = LocalDate.of(2026, 2, 20)
        val january = LocalDate.of(2026, 1, 20)
        val groups = listOf(march, february, january).associateWith { date ->
            List(8) { index ->
                EntryWithPhotos(
                    JournalEntry(
                        UUID.randomUUID().toString(), date, "${date.month} record $index", "Body",
                        Instant.EPOCH, Instant.EPOCH,
                    ),
                    emptyList(),
                )
            }
        }
        compose.setContent {
            var selection by remember { mutableStateOf(CalendarSelection(march)) }
            var expanded by remember { mutableStateOf(true) }
            MyjournalTheme {
                TimelineScreen(
                    selection, TimelineState(entriesByDate = groups, markedDates = groups.keys, entryCount = 24, loading = false),
                    listState = rememberLazyListState(),
                    calendarExpanded = expanded,
                    onToggleCalendar = { expanded = !expanded },
                    searchQuery = null, onSearch = {}, onCloseSearch = {}, onQueryChange = {},
                    onSelectDate = { selection = CalendarSelection(it) },
                    onVisibleDate = { if (selection.month != YearMonth.from(it)) selection = CalendarSelection(it) },
                    onRetry = {}, onAdd = {}, onOpen = {}, onSettings = {},
                )
            }
        }
        compose.onNodeWithContentDescription("Previous month").performClick()
        compose.onNodeWithText("FEBRUARY record 0").assertIsDisplayed()
        compose.onNodeWithContentDescription(formatDate(february.minusDays(1))).performClick().assertIsSelected()
        compose.onNodeWithText("FEBRUARY record 0").assertIsDisplayed()
        compose.onNodeWithContentDescription("Next month").performClick()
        compose.onNodeWithText("MARCH record 0").assertIsDisplayed()
        compose.onNodeWithContentDescription("${formatDate(march)}, has entries").performClick()
        val list = compose.onNode(androidx.compose.ui.test.hasScrollToIndexAction())
        val expandedHeight = list.fetchSemanticsNode().boundsInRoot.height
        compose.onNodeWithContentDescription("Collapse calendar").performClick()
        compose.onNodeWithContentDescription("Previous month").assertDoesNotExist()
        compose.onNodeWithText("MARCH record 0").assertIsDisplayed()
        check(list.fetchSemanticsNode().boundsInRoot.height > expandedHeight)
        compose.onNodeWithContentDescription("Expand calendar").performClick()
        compose.onNodeWithText("MARCH record 0").assertIsDisplayed()
        compose.onNodeWithContentDescription("Collapse calendar").performClick()
        repeat(4) {
            list.performTouchInput { swipeUp(durationMillis = 250) }
        }
        compose.onNodeWithContentDescription("Expand calendar").performClick()
        compose.onNodeWithText(formatMonth(YearMonth.from(march))).assertDoesNotExist()
        compose.onNodeWithContentDescription("Previous month").assertIsDisplayed()
    }
}
