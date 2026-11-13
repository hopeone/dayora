package com.hopeone.myjournal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hopeone.myjournal.R
import com.hopeone.myjournal.data.EntryWithPhotos
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    selection: CalendarSelection,
    state: TimelineState,
    searchQuery: String?,
    onSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onMoveMonth: (Long) -> Unit,
    onRetry: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (EntryWithPhotos) -> Unit,
    onSettings: () -> Unit,
) {
    val addLabel = stringResource(R.string.add_entry)
    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.app_name)) },
                    actions = {
                        if (searchQuery == null) {
                            TextButton(onClick = onSearch) { Text(stringResource(R.string.search)) }
                            TextButton(onClick = onSettings) { Text(stringResource(R.string.settings)) }
                        } else {
                            TextButton(onClick = onCloseSearch) { Text(stringResource(R.string.close)) }
                        }
                    },
                )
                if (searchQuery != null) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onQueryChange,
                        label = { Text(stringResource(R.string.search_title_body)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                            .focusRequester(focus),
                    )
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd, modifier = Modifier.semantics {
                contentDescription = addLabel
            }) {
                Text("+", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.headlineMedium)
            }
        },
    ) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (searchQuery == null) {
                item(key = "calendar") {
                    MonthCalendar(selection, state.markedDates, onSelectDate, onMoveMonth)
                }
            }
            item(key = "timelineHeading") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            if (searchQuery.isNullOrBlank()) R.string.all_entries else R.string.search_results,
                        ),
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (!state.loading && !state.failed) {
                        Text(
                            pluralStringResource(R.plurals.entry_count, state.entryCount, state.entryCount),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            when {
                state.loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                state.failed -> item {
                    Text(stringResource(R.string.load_error))
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                }
                state.entriesByDate.isEmpty() -> item {
                    Text(
                        stringResource(
                            if (searchQuery.isNullOrBlank()) R.string.empty_timeline else R.string.empty_search,
                        ),
                        modifier = Modifier.padding(vertical = 18.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                else -> state.entriesByDate.forEach { (date, entries) ->
                    // 제목 줄과 각 카드를 별도 항목으로 두어 화면에 필요한 항목만 구성한다.
                    item(key = "date:$date", contentType = "dateHeading") {
                        Text(
                            formatDate(date),
                            modifier = Modifier.padding(top = 8.dp).semantics { heading() },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(entries, key = { it.entry.id }, contentType = { "entry" }) { record ->
                        EntryCard(record, onClick = { onOpen(record) })
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthCalendar(
    selection: CalendarSelection,
    markedDates: Set<LocalDate>,
    onSelectDate: (LocalDate) -> Unit,
    onMoveMonth: (Long) -> Unit,
) {
    val month = selection.month
    val locale = Locale.getDefault()
    val firstDayOfWeek = WeekFields.of(locale).firstDayOfWeek
    val firstDate = month.atDay(1)
    val leadingDays = (firstDate.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    val weeks = (leadingDays + month.lengthOfMonth() + 6) / 7
    val today = LocalDate.now()

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MonthButton("‹", stringResource(R.string.previous_month)) { onMoveMonth(-1) }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        formatMonth(month),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                MonthButton("›", stringResource(R.string.next_month)) { onMoveMonth(1) }
            }
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { index ->
                    val day = DayOfWeek.of((firstDayOfWeek.value - 1 + index) % 7 + 1)
                    Box(Modifier.weight(1f).height(30.dp), contentAlignment = Alignment.Center) {
                        Text(
                            day.getDisplayName(TextStyle.SHORT_STANDALONE, locale),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
            // 기기 지역의 주 시작 요일에 맞춰 각 날짜를 달력 칸에 배치한다.
            repeat(weeks) { week ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { day ->
                        val dayOfMonth = week * 7 + day - leadingDays + 1
                        if (dayOfMonth in 1..month.lengthOfMonth()) {
                            val date = month.atDay(dayOfMonth)
                            CalendarDay(
                                date = date,
                                selected = date == selection.date,
                                today = date == today,
                                hasEntries = date in markedDates,
                                onClick = { onSelectDate(date) },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f).height(48.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthButton(symbol: String, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
        Text(symbol, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
private fun CalendarDay(
    date: LocalDate,
    selected: Boolean,
    today: Boolean,
    hasEntries: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val label = formatDate(date)
    val description = if (hasEntries) stringResource(R.string.date_has_entries, label) else label
    val fill = if (selected) colors.primary else Color.Transparent
    val ink = if (selected) colors.onPrimary else colors.onSurface
    val outline = if (today && !selected) colors.primary else Color.Transparent
    Box(
        modifier.height(48.dp)
            .selectable(selected = selected, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(36.dp).background(fill, CircleShape).border(1.dp, outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                date.dayOfMonth.toString(),
                Modifier.clearAndSetSemantics {},
                color = ink,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
            )
            if (hasEntries) {
                Box(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(4.dp)
                        .background(if (selected) colors.onPrimary else colors.primary, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun EntryCard(record: EntryWithPhotos, onClick: () -> Unit) {
    val entry = record.entry
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    formatDate(entry.date),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    entry.title.ifBlank { stringResource(R.string.untitled_entry) },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (record.sync?.conflict == true) {
                    Text(stringResource(R.string.sync_conflict), style = MaterialTheme.typography.labelMedium)
                }
                if (entry.body.isNotBlank()) {
                    Text(
                        entry.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            record.photos.firstOrNull()?.let { photo ->
                JournalPhotoImage(
                    photo.file,
                    Modifier.size(80.dp).clip(MaterialTheme.shapes.medium),
                    description = stringResource(R.string.attached_photo),
                )
            }
        }
    }
}
