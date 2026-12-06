package com.hopeone.myjournal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hopeone.myjournal.R
import com.hopeone.myjournal.google.ConnectionMessage
import com.hopeone.myjournal.google.ConnectionStatus
import com.hopeone.myjournal.google.GoogleConnectionState
import com.hopeone.myjournal.google.BackupMessage
import com.hopeone.myjournal.sync.DriveBackup
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoogleSettingsScreen(
    state: GoogleConnectionState,
    deviceName: String,
    onRenameDevice: (String) -> Unit,
    onBack: () -> Unit,
    onConnect: () -> Unit,
    onTest: () -> Unit,
    onDisconnect: () -> Unit,
    onResetAuthentication: () -> Unit,
    onBackup: () -> Unit,
    onShowBackups: () -> Unit,
    onCloseBackups: () -> Unit,
    onRestore: (DriveBackup) -> Unit,
) {
    var confirmDisconnect by rememberSaveable { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var editingName by rememberSaveable { mutableStateOf(false) }
    var inputName by rememberSaveable { mutableStateOf("") }
    var selectedBackup by remember(state.backups) { mutableStateOf<DriveBackup?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    TextButton(enabled = !state.busy, onClick = onBack) { Text(stringResource(R.string.back)) }
                },
            )
        },
    ) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            UpdateSettings()
            Text(stringResource(R.string.device_name, deviceName), style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = { inputName = deviceName; editingName = true }) {
                Text(stringResource(R.string.edit_device_name))
            }
            Text(stringResource(R.string.drive_backup_restore), style = MaterialTheme.typography.headlineSmall)
            state.email?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            Text(
                stringResource(
                    if (state.busy) R.string.google_working else when (state.status) {
                        ConnectionStatus.Disconnected -> R.string.google_not_connected
                        ConnectionStatus.Unverified -> R.string.google_unverified
                        ConnectionStatus.Verified -> R.string.google_verified
                        ConnectionStatus.PermissionRequired -> R.string.google_permission_required
                    },
                ),
            )
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.message?.let { message ->
                Text(
                    stringResource(message.resourceId()),
                    color = if (message == ConnectionMessage.Disconnected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }
            if (state.email == null) {
                Button(enabled = !state.busy, onClick = onConnect) {
                    Text(stringResource(R.string.google_connect))
                }
            }
            OutlinedButton(enabled = state.email != null && !state.busy, onClick = onTest) {
                Text(stringResource(R.string.google_test))
            }
            if (state.email != null) {
                TextButton(enabled = !state.busy, onClick = { confirmDisconnect = true }) {
                    Text(stringResource(R.string.google_disconnect))
                }
                TextButton(enabled = !state.busy, onClick = { confirmReset = true }) {
                    Text(stringResource(R.string.reset_google_auth))
                }
                state.lastBackup?.let { Text(stringResource(R.string.last_backup, backupLabel(it))) }
                Button(enabled = !state.busy, onClick = onBackup) { Text(stringResource(R.string.create_backup)) }
                OutlinedButton(enabled = !state.busy, onClick = onShowBackups) { Text(stringResource(R.string.restore_backup)) }
                state.backupMessage?.let {
                    Text(stringResource(when (it) {
                        BackupMessage.Saved -> R.string.backup_saved
                        BackupMessage.Restored -> R.string.backup_restored
                        BackupMessage.Failed -> R.string.backup_failed
                    }))
                }
            }
        }
    }

    if (editingName) {
        AlertDialog(
            onDismissRequest = { editingName = false },
            title = { Text(stringResource(R.string.edit_device_name)) },
            text = {
                OutlinedTextField(
                    value = inputName, onValueChange = { inputName = it.take(60) }, singleLine = true,
                    label = { Text(stringResource(R.string.device_name_input)) },
                )
            },
            dismissButton = { TextButton(onClick = { editingName = false }) { Text(stringResource(R.string.cancel)) } },
            confirmButton = { TextButton(onClick = {
                onRenameDevice(inputName)
                editingName = false
            }) { Text(stringResource(R.string.save)) } },
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.reset_google_auth)) },
            text = { Text(stringResource(R.string.reset_google_description)) },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.cancel)) } },
            confirmButton = { TextButton(onClick = {
                confirmReset = false
                onResetAuthentication()
            }) { Text(stringResource(R.string.reset_google_auth)) } },
        )
    }
    val backups = state.backups
    if (backups != null && selectedBackup == null && !state.busy) {
        AlertDialog(
            onDismissRequest = onCloseBackups,
            title = { Text(stringResource(R.string.restore_backup)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (backups.isEmpty()) Text(stringResource(R.string.no_backups))
                    for (backup in backups) {
                        TextButton(onClick = { selectedBackup = backup }) {
                            Text(backupLabel(backup) + " · " +
                                androidx.compose.ui.res.pluralStringResource(R.plurals.entry_count, backup.count, backup.count))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onCloseBackups) { Text(stringResource(R.string.close)) } },
        )
    }
    selectedBackup?.takeUnless { state.busy }?.let { backup ->
        AlertDialog(
            onDismissRequest = { selectedBackup = null },
            title = { Text(stringResource(R.string.restore_backup)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(backupLabel(backup))
                    Text(androidx.compose.ui.res.pluralStringResource(R.plurals.entry_count, backup.count, backup.count))
                    Text(stringResource(R.string.restore_warning))
                }
            },
            dismissButton = { TextButton(onClick = { selectedBackup = null }) { Text(stringResource(R.string.cancel)) } },
            confirmButton = { TextButton(onClick = {
                selectedBackup = null
                onRestore(backup)
            }) { Text(stringResource(R.string.restore_backup)) } },
        )
    }

    if (confirmDisconnect) {
        AlertDialog(
            onDismissRequest = { confirmDisconnect = false },
            title = { Text(stringResource(R.string.google_disconnect_title)) },
            text = { Text(stringResource(R.string.google_disconnect_description)) },
            dismissButton = {
                TextButton(onClick = { confirmDisconnect = false }) { Text(stringResource(R.string.cancel)) }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDisconnect = false
                    onDisconnect()
                }) { Text(stringResource(R.string.google_disconnect)) }
            },
        )
    }
}

private fun ConnectionMessage.resourceId(): Int = when (this) {
    ConnectionMessage.SignInCancelled -> R.string.google_sign_in_cancelled
    ConnectionMessage.NoAccount -> R.string.google_no_account
    ConnectionMessage.PermissionDenied -> R.string.google_permission_denied
    ConnectionMessage.NetworkError -> R.string.google_network_error
    ConnectionMessage.PlayServicesUnavailable -> R.string.google_play_services_error
    ConnectionMessage.MissingConfiguration -> R.string.google_configuration_error
    ConnectionMessage.GoogleError -> R.string.google_auth_error
    ConnectionMessage.DriveForbidden -> R.string.google_drive_forbidden
    ConnectionMessage.DriveError -> R.string.google_drive_error
    ConnectionMessage.DisconnectFailed -> R.string.google_disconnect_failed
    ConnectionMessage.Disconnected -> R.string.google_disconnected
    ConnectionMessage.CredentialClearFailed -> R.string.google_credential_clear_failed
}

@Composable
private fun backupLabel(backup: DriveBackup): String {
    val timestamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
        .withZone(ZoneId.systemDefault()).format(backup.createdAt)
    return "${backup.deviceName ?: stringResource(R.string.legacy_backup)} ($timestamp)"
}

@Composable
private fun UpdateSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installed = remember(context) { ReleaseUpdates.installedVersion(context) }
    var checking by remember { mutableStateOf(false) }
    var offered by remember { mutableStateOf<ReleaseUpdate?>(null) }
    var feedback by remember { mutableStateOf<Int?>(null) }
    Text(stringResource(R.string.current_version, installed), style = MaterialTheme.typography.titleMedium)
    OutlinedButton(enabled = !checking, onClick = {
        checking = true
        feedback = null
        scope.launch {
            try {
                offered = ReleaseUpdates.latest(installed)
                if (offered == null) feedback = R.string.version_current
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                feedback = R.string.update_check_failed
            } finally {
                checking = false
            }
        }
    }) { Text(stringResource(R.string.check_update)) }
    if (checking) LinearProgressIndicator(Modifier.fillMaxWidth())
    feedback?.let { Text(stringResource(it)) }
    offered?.takeUnless { checking }?.let { release ->
        AlertDialog(
            onDismissRequest = { offered = null },
            title = { Text(stringResource(R.string.update_available, release.version)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(release.notes.ifBlank { stringResource(R.string.update_no_notes) })
                }
            },
            dismissButton = { TextButton(onClick = { offered = null }) { Text(stringResource(R.string.cancel)) } },
            confirmButton = { TextButton(onClick = {
                checking = true
                offered = null
                scope.launch {
                    try {
                        if (!ReleaseUpdates.install(context, release)) feedback = R.string.update_permission
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        feedback = R.string.update_install_failed
                    } finally {
                        checking = false
                    }
                }
            }) { Text(stringResource(R.string.install_update)) } },
        )
    }
}
