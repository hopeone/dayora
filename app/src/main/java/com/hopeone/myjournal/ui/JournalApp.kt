package com.hopeone.myjournal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun JournalApp(viewModel: JournalViewModel) {
    val ui by viewModel.entryUi.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    BackHandler(enabled = ui.screen != EntryScreen.Timeline || searchQuery != null) {
        if (ui.screen == EntryScreen.Timeline) viewModel.closeSearch() else viewModel.goBack()
    }

    when (val screen = ui.screen) {
        EntryScreen.Timeline -> {
            // 메인 화면에서만 달력 선택과 전체 기록 목록을 각각 구독한다.
            val selection by viewModel.calendarSelection.collectAsStateWithLifecycle()
            val timeline by viewModel.timeline.collectAsStateWithLifecycle()
            TimelineScreen(
                selection = selection,
                state = timeline,
                searchQuery = searchQuery,
                onSearch = viewModel::openSearch,
                onCloseSearch = viewModel::closeSearch,
                onQueryChange = viewModel::search,
                onSelectDate = viewModel::selectDate,
                onMoveMonth = viewModel::moveMonth,
                onRetry = viewModel::retryTimeline,
                onAdd = viewModel::createEntry,
                onOpen = viewModel::openEntry,
            )
        }
        is EntryScreen.Detail -> DetailScreen(
            record = screen.record,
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
            onPhotosPicked = viewModel::addPhotos,
            onRemovePhoto = viewModel::removePhoto,
            onSave = viewModel::saveEntry,
        )
    }
}
