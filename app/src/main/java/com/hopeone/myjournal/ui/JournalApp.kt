package com.hopeone.myjournal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun JournalApp(viewModel: JournalViewModel) {
    val ui by viewModel.entryUi.collectAsStateWithLifecycle()
    BackHandler(enabled = ui.screen != EntryScreen.Timeline, onBack = viewModel::goBack)

    when (val screen = ui.screen) {
        EntryScreen.Timeline -> {
            // 메인 화면에서만 달력 선택과 전체 기록 목록을 각각 구독한다.
            val selection by viewModel.calendarSelection.collectAsStateWithLifecycle()
            val timeline by viewModel.timeline.collectAsStateWithLifecycle()
            TimelineScreen(
                selection = selection,
                state = timeline,
                onSelectDate = viewModel::selectDate,
                onMoveMonth = viewModel::moveMonth,
                onRetry = viewModel::retryTimeline,
                onAdd = viewModel::createEntry,
                onOpen = viewModel::openEntry,
            )
        }
        is EntryScreen.Detail -> DetailScreen(
            entry = screen.entry,
            busy = ui.busy,
            error = ui.error,
            onBack = viewModel::goBack,
            onEdit = viewModel::editEntry,
            onDelete = viewModel::deleteEntry,
        )
        is EntryScreen.Editor -> EditorScreen(
            editor = screen,
            busy = ui.busy,
            error = ui.error,
            onBack = viewModel::goBack,
            onDateChange = viewModel::changeDate,
            onTitleChange = viewModel::changeTitle,
            onBodyChange = viewModel::changeBody,
            onSave = viewModel::saveEntry,
        )
    }
}
