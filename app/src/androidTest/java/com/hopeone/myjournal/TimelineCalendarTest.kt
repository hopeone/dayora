package com.hopeone.myjournal

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import com.hopeone.myjournal.google.GoogleConnectionState
import com.hopeone.myjournal.ui.GoogleSettingsScreen
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.test.platform.app.InstrumentationRegistry
import com.hopeone.myjournal.ui.QuickEntry
import androidx.compose.ui.test.swipeUp
import com.hopeone.myjournal.data.EntryWithPhotos
import com.hopeone.myjournal.data.JournalEntry
import com.hopeone.myjournal.ui.CalendarSelection
import com.hopeone.myjournal.ui.TimelineScreen
import com.hopeone.myjournal.ui.TimelineState
import com.hopeone.myjournal.ui.formatDate
import com.hopeone.myjournal.ui.formatMonth
import com.hopeone.myjournal.ui.theme.DayoraTheme
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import org.junit.Rule
import org.junit.Test

class TimelineCalendarTest {
    @get:Rule val compose = createComposeRule()

    private fun wording(id: Int, vararg values: Any): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *values)

    @Test
    fun lightAndDarkThemesKeepCardAndActionTextReadable() {
        fun contrast(first: Color, second: Color): Float {
            val a = first.luminance()
            val b = second.luminance()
            return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
        }
        compose.setContent {
            for (dark in listOf(false, true)) {
                DayoraTheme(darkTheme = dark) {
                    val scheme = MaterialTheme.colorScheme
                    SideEffect {
                        check(contrast(scheme.onSurface, scheme.surfaceContainer) >= 4.5f)
                        check(contrast(scheme.onSurfaceVariant, scheme.surfaceContainer) >= 4.5f)
                        check(contrast(scheme.primary, scheme.onPrimary) >= 4.5f)
                        check(contrast(scheme.primaryContainer, scheme.onPrimaryContainer) >= 4.5f)
                        if (!dark) {
                            check(scheme.background == Color(0xFFF6F7FA))
                            check(scheme.surfaceContainer == Color.White)
                            check(scheme.primary == Color(0xFF3B5B8A))
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun displaysCurrentVersionAndChecksPublishedRelease() {
        compose.setContent {
            DayoraTheme {
                GoogleSettingsScreen(
                    state = GoogleConnectionState(), deviceName = "Test phone",
                    onRenameDevice = {}, onBack = {}, onConnect = {}, onTest = {}, onDisconnect = {},
                    onResetAuthentication = {}, onBackup = {}, onShowBackups = {}, onCloseBackups = {},
                    onRestore = {},
                )
            }
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val version = com.hopeone.myjournal.ui.ReleaseUpdates.installedVersion(context)
        compose.onNodeWithText(wording(R.string.current_version, version)).assertIsDisplayed()
        compose.onNodeWithText(wording(R.string.check_update)).performClick()
        val current = wording(R.string.version_current)
        val available = wording(R.string.update_available, "").substringBefore("  ").trim()
        compose.waitUntil(timeoutMillis = 20_000) {
            compose.onAllNodesWithText(current).fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithText(available, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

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
        var requestedSource: QuickEntry? = null
        compose.setContent {
            var selection by remember { mutableStateOf(CalendarSelection(march)) }
            var expanded by remember { mutableStateOf(true) }
            DayoraTheme {
                TimelineScreen(
                    selection, TimelineState(entriesByDate = groups, markedDates = groups.keys, entryCount = 24, loading = false),
                    listState = rememberLazyListState(),
                    calendarExpanded = expanded,
                    onToggleCalendar = { expanded = !expanded },
                    searchQuery = null, onSearch = {}, onCloseSearch = {}, onQueryChange = {},
                    onSelectDate = { selection = CalendarSelection(it) },
                    onVisibleDate = { if (selection.month != YearMonth.from(it)) selection = CalendarSelection(it) },
                    onMoveCalendar = { selection = CalendarSelection(it) },
                    photosOnly = false, onPhotosOnly = {},
                    selectedDayOnly = false, onSelectedDayOnly = {},
                    onRetry = {}, onAdd = { requestedSource = it }, onOpen = {}, onSettings = {},
                )
            }
        }
        compose.onNodeWithContentDescription(wording(R.string.previous_month)).performClick()
        compose.onNodeWithText("FEBRUARY record 0").assertIsDisplayed()
        compose.onNodeWithContentDescription(formatDate(february.minusDays(1))).performClick().assertIsSelected()
        compose.onNodeWithText("FEBRUARY record 0").assertIsDisplayed()
        compose.onNodeWithContentDescription(wording(R.string.next_month)).performClick()
        compose.onNodeWithText("MARCH record 0").assertIsDisplayed()
        compose.onNodeWithContentDescription(wording(R.string.date_has_entries, formatDate(march))).performClick()
        val list = compose.onNode(androidx.compose.ui.test.hasScrollToIndexAction())
        val expandedHeight = list.fetchSemanticsNode().boundsInRoot.height
        compose.onNodeWithContentDescription(wording(R.string.collapse_calendar)).performClick()
        compose.onNodeWithContentDescription(wording(R.string.previous_month)).assertDoesNotExist()
        compose.onNodeWithText(formatMonth(YearMonth.from(march))).assertIsDisplayed()
        compose.onNodeWithText("MARCH record 0").assertIsDisplayed()
        check(list.fetchSemanticsNode().boundsInRoot.height > expandedHeight)
        compose.onNodeWithContentDescription(wording(R.string.expand_calendar)).performClick()
        compose.onNodeWithText("MARCH record 0").assertIsDisplayed()
        val heading = compose.onNodeWithText(wording(R.string.all_entries))
        val calendar = compose.onNodeWithContentDescription(wording(R.string.previous_month))
        val calendarTop = calendar.fetchSemanticsNode().boundsInRoot.top
        repeat(4) {
            list.performTouchInput { swipeUp(durationMillis = 250) }
        }
        compose.onNodeWithContentDescription(wording(R.string.collapse_calendar)).assertIsDisplayed()
        heading.assertIsDisplayed()
        check(calendar.fetchSemanticsNode().boundsInRoot.top == calendarTop)
        compose.onNodeWithText(formatMonth(YearMonth.from(march))).assertDoesNotExist()
        compose.onNodeWithContentDescription(wording(R.string.previous_month)).assertIsDisplayed()
        compose.onNodeWithText(wording(R.string.today)).performClick()
        compose.onNodeWithText(formatMonth(YearMonth.now())).assertIsDisplayed()
        compose.onNodeWithContentDescription(wording(R.string.add_entry)).performTouchInput { longClick() }
        compose.onNodeWithText(wording(R.string.quick_gallery)).performClick()
        compose.runOnIdle { check(requestedSource == QuickEntry.Gallery) }
    }
}
