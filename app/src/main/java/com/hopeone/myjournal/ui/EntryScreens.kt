package com.hopeone.myjournal.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.hopeone.myjournal.R
import com.hopeone.myjournal.data.EntryWithPhotos
import com.hopeone.myjournal.data.PhotoFile
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    record: EntryWithPhotos,
    busy: Boolean,
    error: EntryError?,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val entry = record.entry
    var confirmDelete by rememberSaveable(entry.id) { mutableStateOf(false) }
    var previewId by rememberSaveable(entry.id) { mutableStateOf<String?>(null) }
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
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { Text(formatDate(entry.date), style = MaterialTheme.typography.titleMedium) }
            if (record.sync?.conflict == true) {
                item { Text(stringResource(R.string.sync_conflict), color = MaterialTheme.colorScheme.primary) }
            }
            item {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (entry.title.isNotBlank()) {
                            Text(entry.title, style = MaterialTheme.typography.headlineMedium)
                        }
                        if (entry.body.isNotBlank()) {
                            JournalLinkedBody(entry.body)
                        }
                    }
                }
            }
            items(record.photos, key = { it.file.id }) { photo ->
                JournalPhotoImage(
                    photo.file,
                    Modifier.fillMaxWidth().height(220.dp).clip(MaterialTheme.shapes.medium)
                        .clickable { previewId = photo.file.id },
                    description = stringResource(R.string.open_photo),
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
        }
    }

    record.photos.firstOrNull { it.file.id == previewId }?.let {
        PhotoViewer(it.file) { previewId = null }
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
    onPhotosPicked: (List<Uri>) -> Unit,
    onCameraPhoto: (Uri, File) -> Unit,
    onRemovePhoto: (PhotoFile) -> Unit,
    onSave: () -> Unit,
) {
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var previewId by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.PickMultipleVisualMedia() },
        onResult = onPhotosPicked,
    )
    val context = LocalContext.current
    var quickActionStarted by rememberSaveable { mutableStateOf(false) }
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraFailed by rememberSaveable { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val file = cameraPath?.let(::File)
        cameraPath = null
        if (file != null) {
            if (saved && file.length() > 0) onCameraPhoto(Uri.fromFile(file), file)
            else file.delete()
        }
    }
    LaunchedEffect(editor.quickEntry) {
        if (quickActionStarted) return@LaunchedEffect
        quickActionStarted = true
        when (editor.quickEntry) {
            QuickEntry.Text -> Unit
            QuickEntry.Gallery -> picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            QuickEntry.Camera -> {
                // 카메라 원본은 캐시에 받고 기존 첨부 가져오기 경로로 복사한 후 정리한다.
                try {
                    val directory = File(context.cacheDir, "camera").apply { mkdirs() }
                    val file = File.createTempFile("journal-", ".jpg", directory)
                    cameraPath = file.path
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                    camera.launch(uri)
                } catch (_: Exception) {
                    cameraPath?.let { File(it).delete() }
                    cameraPath = null
                    cameraFailed = true
                }
            }
        }
    }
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
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { Text(stringResource(R.string.entry_date), style = MaterialTheme.typography.labelLarge) }
            item {
                FilledTonalButton(enabled = !busy, onClick = { pickingDate = true }) {
                    Text(formatDate(editor.date))
                }
            }
            item {
                OutlinedTextField(
                    value = editor.title,
                    onValueChange = onTitleChange,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    singleLine = true,
                    label = { Text(stringResource(R.string.optional_title)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }
            item {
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
            }
            item {
                Column {
                    FilledTonalButton(enabled = !busy, onClick = {
                        // Android 사진 선택기가 반환한 URI만 사용하므로 저장소 권한이 필요 없다.
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Text(stringResource(R.string.add_photos))
                    }
                    EntryOperationFeedback(busy, error)
                    if (cameraFailed) Text(stringResource(R.string.camera_unavailable), color = MaterialTheme.colorScheme.error)
                }
            }
            items(editor.photos, key = { it.id }) { photo ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    JournalPhotoImage(
                        photo,
                        Modifier.size(96.dp).clip(MaterialTheme.shapes.medium)
                            .clickable(enabled = !busy) { previewId = photo.id },
                        description = stringResource(R.string.open_photo),
                    )
                    TextButton(enabled = !busy, onClick = { onRemovePhoto(photo) }) {
                        Text(stringResource(R.string.remove_photo))
                    }
                }
            }
        }
    }

    editor.photos.firstOrNull { it.id == previewId }?.let {
        PhotoViewer(it) { previewId = null }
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
        EntryError.ImportPhotos -> R.string.photo_import_error
        null -> return
    }
    Text(stringResource(message), color = MaterialTheme.colorScheme.error)
}
