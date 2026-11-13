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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hopeone.myjournal.R
import com.hopeone.myjournal.google.ConnectionMessage
import com.hopeone.myjournal.google.ConnectionStatus
import com.hopeone.myjournal.google.GoogleConnectionState
import com.hopeone.myjournal.sync.SyncOutcome
import com.hopeone.myjournal.sync.SyncStatus
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoogleSettingsScreen(
    state: GoogleConnectionState,
    sync: SyncStatus,
    onBack: () -> Unit,
    onConnect: () -> Unit,
    onTest: () -> Unit,
    onDisconnect: () -> Unit,
    onSync: () -> Unit,
) {
    var confirmDisconnect by rememberSaveable { mutableStateOf(false) }
    var confirmSync by rememberSaveable { mutableStateOf(false) }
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
            Text(stringResource(R.string.google_drive), style = MaterialTheme.typography.headlineSmall)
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
                Text(stringResource(R.string.sync_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(when {
                    !sync.enabled -> R.string.sync_off
                    sync.running -> R.string.sync_running
                    sync.outcome == SyncOutcome.DifferentAccount -> R.string.sync_other_account
                    sync.outcome == SyncOutcome.Permission -> R.string.sync_permission
                    sync.outcome == SyncOutcome.Retrying -> R.string.sync_retrying
                    sync.queued -> R.string.sync_queued
                    sync.outcome == SyncOutcome.Success -> R.string.sync_success
                    sync.outcome == SyncOutcome.Failed -> R.string.sync_failed
                    else -> R.string.sync_queued
                }))
                if (sync.lastSuccess != 0L) {
                    Text(stringResource(R.string.sync_last_success, formatTimestamp(Instant.ofEpochMilli(sync.lastSuccess))))
                }
                Button(enabled = !state.busy && !sync.running, onClick = {
                    if (sync.enabled) onSync() else confirmSync = true
                }) {
                    Text(stringResource(if (sync.enabled) R.string.sync_now else R.string.sync_start))
                }
            }
        }
    }

    if (confirmSync) {
        AlertDialog(
            onDismissRequest = { confirmSync = false },
            title = { Text(stringResource(R.string.sync_start)) },
            text = { Text(stringResource(R.string.sync_start_description)) },
            dismissButton = {
                TextButton(onClick = { confirmSync = false }) { Text(stringResource(R.string.cancel)) }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmSync = false
                    onSync()
                }) { Text(stringResource(R.string.sync_start)) }
            },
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
