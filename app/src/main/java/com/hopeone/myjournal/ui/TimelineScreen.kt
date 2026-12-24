package com.hopeone.myjournal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import com.hopeone.myjournal.R
import com.hopeone.myjournal.data.EntryWithPhotos
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    selection: CalendarSelection,
    state: TimelineState,
    listState: LazyListState,
    calendarExpanded: Boolean,
    onToggleCalendar: () -> Unit,
    searchQuery: String?,
    onSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onVisibleDate: (LocalDate) -> Unit,
    onRetry: () -> Unit,
    photosOnly: Boolean,
    onPhotosOnly: (Boolean) -> Unit,
    selectedDayOnly: Boolean,
    onSelectedDayOnly: (Boolean) -> Unit,
    onMoveCalendar: (LocalDate) -> Unit,
    onAdd: (QuickEntry) -> Unit,
    onOpen: (EntryWithPhotos) -> Unit,
    onSettings: () -> Unit,
) {
    var autoCollapsed by rememberSaveable { mutableStateOf(false) }
    var showQuickMenu by rememberSaveable { mutableStateOf(false) }
    val expanded = calendarExpanded && !autoCollapsed
    val quickMenuLabel = stringResource(R.string.quick_entry)
    // 손가락이 조금 흔들렸을 때는 접지 않도록 스크롤 거리를 누적한다.
    val collapseDistance = with(LocalDensity.current) { 24.dp.toPx() }
    val addLabel = stringResource(R.string.add_entry)
    val positions = remember(state.entriesByDate) {
        TimelinePositions(state.entriesByDate.mapValues { it.value.size })
    }
    val datesByEntry = remember(state.entriesByDate) {
        buildMap {
            for ((date, records) in state.entriesByDate) {
                records.forEach { put(it.entry.id, date) }
            }
        }
    }
    val currentDatesByEntry by rememberUpdatedState(datesByEntry)
    val currentOnVisibleDate by rememberUpdatedState(onVisibleDate)
    val followCalendar = remember(listState, collapseDistance) {
        object : NestedScrollConnection {
            private var followingGesture = false
            private var upwardDistance = 0f

            fun stopFollowing() {
                followingGesture = false
                upwardDistance = 0f
            }

            fun reportVisibleDate() {
                val key = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                    it.index >= listState.firstVisibleItemIndex && it.key != "timelineHeading"
                }?.key as? String ?: return
                // 카드 UUID를 유지해 날짜 변경이나 동기화 후에도 목록 위치가 보존되도록 한다.
                val date = if (key.startsWith("date:")) LocalDate.parse(key.substringAfter(':'))
                else currentDatesByEntry[key]
                date?.let(currentOnVisibleDate)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && consumed.y != 0f) {
                    followingGesture = true
                    upwardDistance = (upwardDistance - consumed.y).coerceAtLeast(0f)
                    if (upwardDistance >= collapseDistance) autoCollapsed = true
                }
                if (followingGesture && consumed.y != 0f) reportVisibleDate()
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (followingGesture) reportVisibleDate()
                stopFollowing()
                return Velocity.Zero
            }
        }
    }
    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.app_name)) },
                    actions = {
                        if (searchQuery == null) {
                            IconButton(onClick = onSearch) {
                                Icon(painterResource(R.drawable.ic_search), stringResource(R.string.search), tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = onSettings) {
                                Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings), tint = MaterialTheme.colorScheme.primary)
                            }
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
                    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = photosOnly, onCheckedChange = onPhotosOnly)
                        TextButton(onClick = { onPhotosOnly(!photosOnly) }) { Text(stringResource(R.string.photos_only)) }
                    }
                }
            }
        },
        floatingActionButton = {
            Box {
                Surface(
                    modifier = Modifier.size(56.dp).clip(MaterialTheme.shapes.large)
                        .combinedClickable(
                            role = Role.Button, onClickLabel = addLabel, onLongClickLabel = quickMenuLabel,
                            onClick = { onAdd(QuickEntry.Text) }, onLongClick = { showQuickMenu = true },
                        ).semantics { contentDescription = addLabel },
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 6.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("+", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.headlineMedium)
                    }
                }
                DropdownMenu(expanded = showQuickMenu, onDismissRequest = { showQuickMenu = false }) {
                    listOf(
                        QuickEntry.Text to R.string.quick_text,
                        QuickEntry.Camera to R.string.quick_camera,
                        QuickEntry.Gallery to R.string.quick_gallery,
                    ).forEach { (source, label) ->
                        DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = {
                            showQuickMenu = false
                            onAdd(source)
                        })
                    }
                }
            }
        },
    ) { insets ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)) {
            val calendarHeight = maxHeight - calendarToggleSize
            val compact = calendarHeight < 470.dp
            val dayHeight = if (compact) ((calendarHeight - 174.dp) / 6).coerceIn(18.dp, 44.dp) else 48.dp
            Column(Modifier.fillMaxSize()) {
                if (searchQuery == null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            // 날짜 영역만 접어 카드 하단의 펼치기 버튼은 계속 표시한다.
                            AnimatedVisibility(
                                visible = expanded,
                                enter = expandVertically(expandFrom = Alignment.Top),
                                exit = shrinkVertically(shrinkTowards = Alignment.Top),
                            ) {
                                MonthCalendar(
                                    selection, state.markedDates,
                                    onSelectDate = { date ->
                                        followCalendar.stopFollowing()
                                        onSelectDate(date)
                                        positions.forDate(date)?.let { listState.requestScrollToItem(it) }
                                    },
                                    onMoveMonth = { offset ->
                                        followCalendar.stopFollowing()
                                        val date = selection.dateInMonth(offset)
                                        onMoveCalendar(date)
                                        positions.forMonth(YearMonth.from(date))?.let { listState.requestScrollToItem(it) }
                                    },
                                    compact = compact,
                                    dayHeight = dayHeight,
                                )
                            }
                            CalendarToggle(expanded, selection.month) {
                                if (calendarExpanded && autoCollapsed) autoCollapsed = false
                                else {
                                    autoCollapsed = false
                                    onToggleCalendar()
                                }
                            }
                        }
                    }
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            border = null,
                            onClick = {
                                val today = LocalDate.now()
                                followCalendar.stopFollowing()
                                onSelectDate(today)
                                listState.requestScrollToItem(positions.forDate(today) ?: 0)
                            },
                        ) { Text(stringResource(R.string.today)) }
                        val colors = MaterialTheme.colorScheme
                        OutlinedButton(
                            onClick = {
                                onSelectedDayOnly(!selectedDayOnly)
                                listState.requestScrollToItem(0)
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (selectedDayOnly) colors.primaryContainer else colors.surfaceContainerLow,
                                contentColor = if (selectedDayOnly) colors.onPrimaryContainer else colors.onSurface,
                            ),
                            border = BorderStroke(1.dp, if (selectedDayOnly) colors.primaryContainer else colors.outlineVariant),
                            modifier = Modifier.semantics { selected = selectedDayOnly },
                        ) {
                            Text(stringResource(if (selectedDayOnly) R.string.all_entries else R.string.selected_day_only))
                        }
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f).then(
                        if (searchQuery == null) Modifier.nestedScroll(followCalendar) else Modifier,
                    ),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "timelineHeading") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(
                                    if (searchQuery != null) R.string.search_results else if (selectedDayOnly) R.string.selected_day_only else R.string.all_entries,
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
                                    if (searchQuery == null) R.string.empty_timeline else R.string.empty_search,
                                ),
                                modifier = Modifier.padding(vertical = 18.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                        else -> state.entriesByDate.forEach { (date, entries) ->
                            // 제목 줄과 각 카드를 별도 항목으로 두어 화면에 필요한 항목만 구성한다.
                            item(key = "date:$date", contentType = "dateHeading") {
                                Row(
                                    Modifier.fillMaxWidth().padding(top = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(formatDate(date), Modifier.semantics { heading() },
                                        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                    HorizontalDivider(Modifier.weight(1f))
                                }
                            }
                            items(entries, key = { it.entry.id }, contentType = { "entry" }) { record ->
                                EntryCard(record, onClick = { onOpen(record) })
                            }
                        }
                    }
                }
            }
        }
    }
}

private val calendarToggleSize = 48.dp

@Composable
private fun CalendarToggle(expanded: Boolean, month: YearMonth, onClick: () -> Unit) {
    val label = stringResource(if (expanded) R.string.collapse_calendar else R.string.expand_calendar)
    val color = MaterialTheme.colorScheme.primary
    // 접힌 상태에서는 월과 꺾쇠를 한 줄에 두고 바 전체를 터치할 수 있게 한다.
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(calendarToggleSize).semantics { contentDescription = label },
    ) {
        if (!expanded) {
            Text(formatMonth(month), modifier = Modifier.padding(end = 6.dp), maxLines = 1)
        }
        Canvas(Modifier.size(16.dp)) {
            val middle = Offset(center.x, center.y + (if (expanded) -3.dp else 3.dp).toPx())
            val edgeY = center.y + (if (expanded) 3.dp else -3.dp).toPx()
            val halfWidth = 5.dp.toPx()
            val stroke = 2.dp.toPx()
            drawLine(color, Offset(center.x - halfWidth, edgeY), middle, stroke, StrokeCap.Round)
            drawLine(color, middle, Offset(center.x + halfWidth, edgeY), stroke, StrokeCap.Round)
        }
    }
}

@Composable
private fun MonthCalendar(
    selection: CalendarSelection,
    markedDates: Set<LocalDate>,
    onSelectDate: (LocalDate) -> Unit,
    onMoveMonth: (Long) -> Unit,
    compact: Boolean = false,
    dayHeight: Dp = 48.dp,
) {
    val month = selection.month
    val locale = Locale.getDefault()
    val firstDayOfWeek = WeekFields.of(locale).firstDayOfWeek
    val firstDate = month.atDay(1)
    val leadingDays = (firstDate.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    val weeks = (leadingDays + month.lengthOfMonth() + 6) / 7
    val today = LocalDate.now()

    Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MonthButton("‹", stringResource(R.string.previous_month), compact) { onMoveMonth(-1) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    formatMonth(month),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            MonthButton("›", stringResource(R.string.next_month), compact) { onMoveMonth(1) }
        }
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { index ->
                val day = DayOfWeek.of((firstDayOfWeek.value - 1 + index) % 7 + 1)
                Box(Modifier.weight(1f).height(if (compact) 22.dp else 30.dp), contentAlignment = Alignment.Center) {
                    Text(
                        day.getDisplayName(TextStyle.SHORT_STANDALONE, locale),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (day == DayOfWeek.SUNDAY) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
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
                            dayHeight = dayHeight,
                        )
                    } else {
                        Spacer(Modifier.weight(1f).height(dayHeight))
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthButton(symbol: String, label: String, compact: Boolean, onClick: () -> Unit) {
    val size = if (compact) Modifier.height(36.dp) else Modifier
    IconButton(onClick = onClick, modifier = size.semantics { contentDescription = label }) {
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
    dayHeight: Dp,
) {
    val colors = MaterialTheme.colorScheme
    val label = formatDate(date)
    val description = if (hasEntries) stringResource(R.string.date_has_entries, label) else label
    val fill = if (selected) colors.primary else Color.Transparent
    val ink = when {
        selected -> colors.onPrimary
        date.dayOfWeek == DayOfWeek.SUNDAY -> colors.tertiary
        else -> colors.onSurface
    }
    val outline = if (today && !selected) colors.primary else Color.Transparent
    Box(
        modifier.height(dayHeight)
            .selectable(selected = selected, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(minOf(36.dp, dayHeight)).background(fill, CircleShape).border(1.dp, outline, CircleShape),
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
                    Modifier.align(Alignment.BottomCenter).padding(bottom = if (dayHeight < 30.dp) 1.dp else 4.dp)
                        .size(if (dayHeight < 30.dp) 3.dp else 4.dp)
                        .background(if (selected) colors.onPrimary else colors.primary, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun EntryCard(record: EntryWithPhotos, onClick: () -> Unit) {
    val entry = record.entry
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    formatEntryTime(entry.createdAt),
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
                    Modifier.size(80.dp).clip(RoundedCornerShape(12.dp)),
                    description = stringResource(R.string.attached_photo),
                )
            }
        }
    }
}
