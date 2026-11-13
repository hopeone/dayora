package com.hopeone.myjournal.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hopeone.myjournal.data.JournalEntry
import com.hopeone.myjournal.data.JournalRepository
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CalendarSelection(val date: LocalDate, val month: YearMonth = YearMonth.from(date))

data class TimelineState(
    val entriesByDate: Map<LocalDate, List<JournalEntry>> = emptyMap(),
    val entryCount: Int = 0,
    val loading: Boolean = true,
    val failed: Boolean = false,
)

sealed interface EntryScreen {
    data object Timeline : EntryScreen
    data class Detail(val entry: JournalEntry) : EntryScreen
    data class Editor(
        val original: JournalEntry?,
        val date: LocalDate,
        val title: String = "",
        val body: String = "",
    ) : EntryScreen {
        val canSave: Boolean get() = title.isNotBlank() || body.isNotBlank()
    }
}

data class EntryUiState(
    val screen: EntryScreen = EntryScreen.Timeline,
    val busy: Boolean = false,
    val error: EntryError? = null,
)

enum class EntryError { Save, Delete }

@OptIn(ExperimentalCoroutinesApi::class)
class JournalViewModel(private val repository: JournalRepository) : ViewModel() {
    private val selection = MutableStateFlow(CalendarSelection(LocalDate.now()))
    val calendarSelection = selection.asStateFlow()

    private val reload = MutableStateFlow(0)
    private val _entryUi = MutableStateFlow(EntryUiState())
    val entryUi = _entryUi.asStateFlow()

    // 달력 선택과 전체 목록을 분리해 날짜나 월을 바꿔도 다시 조회하지 않는다.
    val timeline = reload
        .flatMapLatest {
            repository.observeEntries()
                .map { entries ->
                    // groupBy는 조회된 순서를 보존하며, 날짜 키는 달력의 점 표시에도 사용한다.
                    TimelineState(entries.groupBy { it.date }, entries.size, loading = false)
                }
                .onStart { emit(TimelineState()) }
                .catch { emit(TimelineState(loading = false, failed = true)) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TimelineState())

    fun selectDate(date: LocalDate) {
        selection.value = CalendarSelection(date)
    }

    fun moveMonth(offset: Long) {
        val current = selection.value
        val nextMonth = current.month.plusMonths(offset)
        selectDate(nextMonth.atDay(current.date.dayOfMonth.coerceAtMost(nextMonth.lengthOfMonth())))
    }

    fun retryTimeline() {
        reload.value += 1
    }

    fun createEntry() {
        _entryUi.value = EntryUiState(EntryScreen.Editor(null, selection.value.date))
    }

    fun openEntry(entry: JournalEntry) {
        _entryUi.value = EntryUiState(EntryScreen.Detail(entry))
    }

    fun editEntry() {
        val detail = _entryUi.value.screen as? EntryScreen.Detail ?: return
        val entry = detail.entry
        _entryUi.value = EntryUiState(EntryScreen.Editor(entry, entry.date, entry.title, entry.body))
    }

    fun changeDate(date: LocalDate) = updateEditor { copy(date = date) }
    fun changeTitle(title: String) = updateEditor { copy(title = title) }
    fun changeBody(body: String) = updateEditor { copy(body = body) }

    private fun updateEditor(change: EntryScreen.Editor.() -> EntryScreen.Editor) {
        if (_entryUi.value.busy) return
        val editor = _entryUi.value.screen as? EntryScreen.Editor ?: return
        _entryUi.value = EntryUiState(editor.change())
    }

    fun goBack() {
        if (_entryUi.value.busy) return
        val editor = _entryUi.value.screen as? EntryScreen.Editor
        _entryUi.value = EntryUiState(
            editor?.original?.let { EntryScreen.Detail(it) } ?: EntryScreen.Timeline,
        )
    }

    fun saveEntry() {
        val editor = _entryUi.value.screen as? EntryScreen.Editor ?: return
        if (!editor.canSave) return
        writeEntry(EntryError.Save) {
            repository.save(editor.original?.id, editor.date, editor.title, editor.body)
            // 작성일을 옮긴 경우에도 저장한 기록이 있는 날짜로 돌아간다.
            selectDate(editor.date)
        }
    }

    fun deleteEntry() {
        val detail = _entryUi.value.screen as? EntryScreen.Detail ?: return
        writeEntry(EntryError.Delete) { repository.delete(detail.entry.id) }
    }

    private fun writeEntry(error: EntryError, operation: suspend () -> Unit) {
        val current = _entryUi.value
        if (current.busy) return
        // 저장과 삭제를 한 번에 하나씩 실행하고 실패하면 입력을 유지한다.
        _entryUi.value = current.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                operation()
                _entryUi.value = EntryUiState()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _entryUi.value = current.copy(error = error)
            }
        }
    }
}
