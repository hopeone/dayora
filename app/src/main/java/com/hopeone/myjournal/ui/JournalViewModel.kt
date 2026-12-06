package com.hopeone.myjournal.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hopeone.myjournal.data.EntryWithPhotos
import com.hopeone.myjournal.data.JournalRepository
import com.hopeone.myjournal.data.PhotoFile
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CalendarSelection(val date: LocalDate, val month: YearMonth = YearMonth.from(date)) {
    fun dateInMonth(offset: Long): LocalDate {
        val target = month.plusMonths(offset)
        return target.atDay(date.dayOfMonth.coerceAtMost(target.lengthOfMonth()))
    }
}

data class TimelineState(
    val entriesByDate: Map<LocalDate, List<EntryWithPhotos>> = emptyMap(),
    val markedDates: Set<LocalDate> = emptySet(),
    val entryCount: Int = 0,
    val loading: Boolean = true,
    val failed: Boolean = false,
)

sealed interface EntryScreen {
    data object Timeline : EntryScreen
    data class Detail(val record: EntryWithPhotos) : EntryScreen
    data class Editor(
        val original: EntryWithPhotos?,
        val date: LocalDate,
        val title: String = "",
        val body: String = "",
        val photos: List<PhotoFile> = emptyList(),
        val quickEntry: QuickEntry = QuickEntry.Text,
    ) : EntryScreen {
        val canSave: Boolean get() = title.isNotBlank() || body.isNotBlank() || photos.isNotEmpty()
    }
}

data class EntryUiState(
    val screen: EntryScreen = EntryScreen.Timeline,
    val busy: Boolean = false,
    val error: EntryError? = null,
)

enum class QuickEntry { Text, Camera, Gallery }

enum class EntryError { Save, Delete, ImportPhotos }

private data class Records(
    val entries: List<EntryWithPhotos> = emptyList(),
    val loading: Boolean = true,
    val failed: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class JournalViewModel(private val repository: JournalRepository) : ViewModel() {
    private val selection = MutableStateFlow(CalendarSelection(LocalDate.now()))
    val calendarSelection = selection.asStateFlow()

    private val reload = MutableStateFlow(0)
    private val _searchQuery = MutableStateFlow<String?>(null)
    val searchQuery = _searchQuery.asStateFlow()
    val photosOnly = MutableStateFlow(false)
    val selectedDayOnly = MutableStateFlow(false)
    private var explicitlySelectedDate: LocalDate? = null
    private val _entryUi = MutableStateFlow(EntryUiState())
    val entryUi = _entryUi.asStateFlow()

    // 달력 선택과 전체 목록을 분리해 날짜나 월을 바꿔도 다시 조회하지 않는다.
    private val records = reload.flatMapLatest {
        repository.observeEntries()
            .map { Records(it, loading = false) }
            .onStart { emit(Records()) }
            .catch { emit(Records(loading = false, failed = true)) }
    }

    val timeline = combine(records, searchQuery, photosOnly, selectedDayOnly, selection) { result, input, photos, selectedOnly, calendar ->
        val query = input.orEmpty().trim()
        // 날짜 제한은 기본 목록에만 적용하고, 검색에서는 제목·본문과 첨부 사진 조건을 함께 적용한다.
        val visible = result.entries.filter {
            if (input == null) !selectedOnly || it.entry.date == calendar.date
            else (!photos || it.photos.isNotEmpty()) &&
                (it.entry.title.contains(query, ignoreCase = true) || it.entry.body.contains(query, ignoreCase = true))
        }
        TimelineState(
            entriesByDate = visible.groupBy { it.entry.date },
            markedDates = result.entries.mapTo(mutableSetOf()) { it.entry.date },
            entryCount = visible.size,
            loading = result.loading,
            failed = result.failed,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TimelineState())

    fun openSearch() { _searchQuery.value = "" }
    fun closeSearch() { _searchQuery.value = null; photosOnly.value = false }
    fun search(query: String) { _searchQuery.value = query }

    fun selectDate(date: LocalDate) {
        explicitlySelectedDate = date
        selection.value = CalendarSelection(date)
    }

    fun followVisibleDate(date: LocalDate) {
        if (!selectedDayOnly.value && selection.value.month != YearMonth.from(date)) {
            selection.value = selection.value.copy(month = YearMonth.from(date))
        }
    }

    fun retryTimeline() {
        reload.value += 1
    }

    fun moveCalendar(date: LocalDate) {
        if (selectedDayOnly.value) selectDate(date)
        else selection.value = selection.value.copy(month = YearMonth.from(date))
    }

    fun createEntry(source: QuickEntry = QuickEntry.Text) {
        _entryUi.value = EntryUiState(EntryScreen.Editor(null, explicitlySelectedDate ?: LocalDate.now(), quickEntry = source))
    }

    fun openEntry(record: EntryWithPhotos) {
        _entryUi.value = EntryUiState(EntryScreen.Detail(record))
    }

    fun editEntry() {
        val detail = _entryUi.value.screen as? EntryScreen.Detail ?: return
        val entry = detail.record.entry
        _entryUi.value = EntryUiState(
            EntryScreen.Editor(detail.record, entry.date, entry.title, entry.body, detail.record.photos.map { it.file }),
        )
    }

    fun changeDate(date: LocalDate) = updateEditor { copy(date = date) }
    fun changeTitle(title: String) = updateEditor { copy(title = title) }
    fun changeBody(body: String) = updateEditor { copy(body = body) }

    fun addPhotos(uris: List<Uri>, cameraFile: java.io.File? = null) {
        if (uris.isEmpty()) return
        val editor = _entryUi.value.screen as? EntryScreen.Editor ?: return
        writeEntry(EntryError.ImportPhotos) {
            try {
                val imported = repository.importPhotos(uris)
                editor.copy(photos = editor.photos + imported)
            } finally {
                cameraFile?.delete()
            }
        }
    }

    fun removePhoto(photo: PhotoFile) {
        val editor = _entryUi.value.screen as? EntryScreen.Editor ?: return
        // 기존 사진은 저장할 때만 제거하고, 이번 편집에서 복사한 사진은 즉시 정리한다.
        if (editor.original?.photos?.any { it.file.id == photo.id } == true) {
            updateEditor { copy(photos = photos - photo) }
        } else {
            writeEntry(EntryError.ImportPhotos) {
                repository.discardDraftPhotos(listOf(photo))
                editor.copy(photos = editor.photos - photo)
            }
        }
    }

    private fun updateEditor(change: EntryScreen.Editor.() -> EntryScreen.Editor) {
        if (_entryUi.value.busy) return
        val editor = _entryUi.value.screen as? EntryScreen.Editor ?: return
        _entryUi.value = EntryUiState(editor.change())
    }

    fun goBack() {
        if (_entryUi.value.busy) return
        val editor = _entryUi.value.screen as? EntryScreen.Editor
        val destination = editor?.original?.let { EntryScreen.Detail(it) } ?: EntryScreen.Timeline
        val existing = editor?.original?.photos.orEmpty().mapTo(hashSetOf()) { it.file.id }
        val draftPhotos = editor?.photos.orEmpty().filterNot { it.id in existing }
        if (draftPhotos.isEmpty()) {
            _entryUi.value = EntryUiState(destination)
        } else {
            writeEntry(EntryError.ImportPhotos) {
                repository.discardDraftPhotos(draftPhotos)
                destination
            }
        }
    }

    fun saveEntry() {
        val editor = _entryUi.value.screen as? EntryScreen.Editor ?: return
        if (!editor.canSave) return
        writeEntry(EntryError.Save) {
            repository.save(
                editor.original?.entry?.id, editor.date, editor.title, editor.body, editor.photos,
                editor.original,
            )
            // 작성일을 옮긴 경우에도 저장한 기록이 있는 날짜로 돌아간다.
            selectDate(editor.date)
            EntryScreen.Timeline
        }
    }

    fun deleteEntry() {
        val detail = _entryUi.value.screen as? EntryScreen.Detail ?: return
        writeEntry(EntryError.Delete) {
            repository.delete(detail.record.entry.id, detail.record)
            EntryScreen.Timeline
        }
    }

    private fun writeEntry(error: EntryError, operation: suspend () -> EntryScreen) {
        val current = _entryUi.value
        if (current.busy) return
        // 저장과 삭제를 한 번에 하나씩 실행하고 실패하면 입력을 유지한다.
        _entryUi.value = current.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                _entryUi.value = EntryUiState(operation())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _entryUi.value = current.copy(error = error)
            }
        }
    }
}
