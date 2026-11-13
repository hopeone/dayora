package com.hopeone.myjournal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.hopeone.myjournal.R
import com.hopeone.myjournal.data.JournalEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    entry: JournalEntry,
    busy: Boolean,
    error: EntryError?,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var confirmDelete by rememberSaveable(entry.id) { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.entry_details)) },
                navigationIcon = { BackButton(enabled = !busy, onBack = onBack) },
                actions = {
                    TextButton(enabled = !busy, onClick = onEdit) {
                        Text(stringResource(R.string.edit))
                    }
                },
            )
        },
    ) { insets ->
        Column(
            modifier = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(formatDate(entry.date), style = MaterialTheme.typography.titleMedium)
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (entry.title.isNotBlank()) {
                        Text(entry.title, style = MaterialTheme.typography.headlineMedium)
                    }
                    if (entry.body.isNotBlank()) {
                        Text(entry.body, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Text(
                stringResource(R.string.created_at, formatTimestamp(entry.createdAt)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.updated_at, formatTimestamp(entry.updatedAt)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(enabled = !busy, onClick = { confirmDelete = true }) {
                Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
            }
            EntryOperationFeedback(busy, error)
        }
    }

    // 확인 버튼을 눌렀을 때만 ViewModel에 삭제를 요청한다.
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_message)) },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    editor: EntryScreen.Editor,
    busy: Boolean,
    error: EntryError?,
    onBack: () -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onTitleChange: (String) -> Unit,
    onBodyChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    val heading = if (editor.original == null) R.string.add_entry else R.string.edit_entry
    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(heading)) },
                navigationIcon = { BackButton(enabled = !busy, onBack = onBack) },
                actions = {
                    Button(
                        enabled = editor.canSave && !busy,
                        onClick = onSave,
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Text(stringResource(R.string.save))
                    }
                },
            )
        },
    ) { insets ->
        Column(
            modifier = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.entry_date), style = MaterialTheme.typography.labelLarge)
            FilledTonalButton(enabled = !busy, onClick = { pickingDate = true }) {
                Text(formatDate(editor.date))
            }
            OutlinedTextField(
                value = editor.title,
                onValueChange = onTitleChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy,
                singleLine = true,
                label = { Text(stringResource(R.string.optional_title)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            OutlinedTextField(
                value = editor.body,
                onValueChange = onBodyChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy,
                minLines = 7,
                maxLines = 12,
                label = { Text(stringResource(R.string.body)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            EntryOperationFeedback(busy, error)
        }
    }

    if (pickingDate) {
        EntryDateDialog(
            date = editor.date,
            onDismiss = { pickingDate = false },
            onSelect = {
                onDateChange(it)
                pickingDate = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryDateDialog(date: LocalDate, onDismiss: () -> Unit, onSelect: (LocalDate) -> Unit) {
    // Material 3 날짜 선택기는 UTC 자정을 사용하므로 양방향 변환 모두 UTC를 적용한다.
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        yearRange = minOf(1900, date.year)..maxOf(2100, date.year),
    )
    val selectedMillis = picker.selectedDateMillis
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = selectedMillis != null, onClick = {
                selectedMillis?.let { onSelect(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate()) }
            }) {
                Text(stringResource(R.string.select_date))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    ) {
        DatePicker(state = picker, modifier = Modifier.verticalScroll(rememberScrollState()))
    }
}

@Composable
private fun BackButton(enabled: Boolean, onBack: () -> Unit) {
    TextButton(enabled = enabled, onClick = onBack) { Text(stringResource(R.string.back)) }
}

@Composable
private fun EntryOperationFeedback(busy: Boolean, error: EntryError?) {
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    val message = when (error) {
        EntryError.Save -> R.string.save_error
        EntryError.Delete -> R.string.delete_error
        null -> return
    }
    Text(stringResource(message), color = MaterialTheme.colorScheme.error)
}
