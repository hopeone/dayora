package com.hopeone.myjournal.ui

import android.app.Activity
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hopeone.myjournal.google.GoogleConnectionViewModel

@Composable
internal fun JournalApp(
    viewModel: JournalViewModel,
    googleViewModel: GoogleConnectionViewModel,
    activity: Activity,
) {
    val ui by viewModel.entryUi.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val timelineScroll = rememberLazyListState()
    val searchScroll = rememberLazyListState()
    val preferences = remember(activity.applicationContext) {
        activity.applicationContext.getSharedPreferences("journal_display", Context.MODE_PRIVATE)
    }
    // 화면 이동과 앱 재실행 후에도 마지막으로 선택한 달력 표시 상태를 사용한다.
    var calendarExpanded by remember(preferences) {
        mutableStateOf(preferences.getBoolean("calendar_expanded", true))
    }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    if (settingsOpen) {
        val google by googleViewModel.state.collectAsStateWithLifecycle()
        val deviceName by googleViewModel.deviceName.collectAsStateWithLifecycle()
        val contract = remember { ActivityResultContracts.StartIntentSenderForResult() }
        val launcher = rememberLauncherForActivityResult(contract) {
            googleViewModel.consentResult(it.resultCode, it.data)
        }
        LaunchedEffect(google.consent) {
            google.consent?.let { pending ->
                googleViewModel.consumeConsent()
                try {
                    launcher.launch(IntentSenderRequest.Builder(pending).build())
                } catch (_: RuntimeException) {
                    googleViewModel.consentLaunchFailed()
                }
            }
        }
        BackHandler { if (!google.busy) settingsOpen = false }
        GoogleSettingsScreen(
            state = google,
            deviceName = deviceName,
            onRenameDevice = googleViewModel::renameDevice,
            onBack = { settingsOpen = false },
            onConnect = { googleViewModel.connect(activity) },
            onTest = googleViewModel::testConnection,
            onDisconnect = googleViewModel::disconnect,
            onResetAuthentication = googleViewModel::resetAuthentication,
            onBackup = googleViewModel::createBackup,
            onShowBackups = googleViewModel::showBackups,
            onCloseBackups = googleViewModel::closeBackups,
            onRestore = googleViewModel::restore,
        )
        return
    }
    BackHandler(enabled = ui.screen != EntryScreen.Timeline || searchQuery != null) {
        if (ui.screen == EntryScreen.Timeline) viewModel.closeSearch() else viewModel.goBack()
    }

    when (val screen = ui.screen) {
        EntryScreen.Timeline -> {
            // 메인 화면에서만 달력 선택과 전체 기록 목록을 각각 구독한다.
            val selection by viewModel.calendarSelection.collectAsStateWithLifecycle()
            val timeline by viewModel.timeline.collectAsStateWithLifecycle()
            val photosOnly by viewModel.photosOnly.collectAsStateWithLifecycle()
            val selectedDayOnly by viewModel.selectedDayOnly.collectAsStateWithLifecycle()
            TimelineScreen(
                selection = selection,
                state = timeline,
                listState = if (searchQuery == null) timelineScroll else searchScroll,
                calendarExpanded = calendarExpanded,
                onToggleCalendar = {
                    calendarExpanded = !calendarExpanded
                    preferences.edit().putBoolean("calendar_expanded", calendarExpanded).apply()
                },
                searchQuery = searchQuery,
                onSearch = viewModel::openSearch,
                onCloseSearch = viewModel::closeSearch,
                onQueryChange = viewModel::search,
                onSelectDate = viewModel::selectDate,
                onVisibleDate = viewModel::followVisibleDate,
                onRetry = viewModel::retryTimeline,
                photosOnly = photosOnly,
                onPhotosOnly = { viewModel.photosOnly.value = it },
                selectedDayOnly = selectedDayOnly,
                onSelectedDayOnly = { viewModel.selectedDayOnly.value = it },
                onMoveCalendar = viewModel::moveCalendar,
                onAdd = viewModel::createEntry,
                onOpen = viewModel::openEntry,
                onSettings = { settingsOpen = true },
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
            onPhotosPicked = { viewModel.addPhotos(it) },
            onCameraPhoto = { uri, file -> viewModel.addPhotos(listOf(uri), file) },
            onRemovePhoto = viewModel::removePhoto,
            onSave = viewModel::saveEntry,
        )
    }
}
