package com.hopeone.myjournal.google

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.hopeone.myjournal.sync.JournalSyncSchedule
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal enum class ConnectionStatus { Disconnected, Unverified, Verified, PermissionRequired }

internal enum class ConnectionMessage {
    SignInCancelled, NoAccount, PermissionDenied, NetworkError, PlayServicesUnavailable,
    MissingConfiguration, GoogleError, DriveForbidden, DriveError, DisconnectFailed,
    Disconnected, CredentialClearFailed,
}

internal data class GoogleConnectionState(
    val email: String? = null,
    val status: ConnectionStatus = ConnectionStatus.Disconnected,
    val busy: Boolean = false,
    val message: ConnectionMessage? = null,
    val consent: PendingIntent? = null,
)

internal class GoogleConnectionViewModel(
    context: Context,
    private val webClientId: String,
    private val sync: JournalSyncSchedule,
) : ViewModel() {
    val syncState = sync.states
    val initialSyncState get() = sync.readStatus()
    fun syncNow() {
        if (_state.value.email != null && !_state.value.busy) sync.start()
    }
    private val connection = GoogleDriveConnection(context.applicationContext)
    private val savedEmail = connection.savedEmail
    private val _state = MutableStateFlow(
        GoogleConnectionState(
            email = savedEmail,
            status = if (savedEmail == null) ConnectionStatus.Disconnected else ConnectionStatus.Unverified,
        ),
    )
    val state = _state.asStateFlow()
    private var consentEmail: String? = null

    init {
        // 앱 재실행 시 동의 화면을 자동으로 띄우지 않고 기존 권한만 재확인한다.
        savedEmail?.let { email -> runOperation { authorize(email, interactive = false) } }
    }

    fun connect(activity: Activity) = runOperation {
        if (webClientId.isBlank()) {
            finish(ConnectionMessage.MissingConfiguration)
            return@runOperation
        }
        val email = connection.chooseAccount(activity, webClientId)
        authorize(email, interactive = true)
    }

    fun testConnection() {
        val email = _state.value.email ?: return
        runOperation { authorize(email, interactive = true) }
    }

    fun disconnect() {
        val email = _state.value.email ?: return
        runOperation(error = ConnectionMessage.DisconnectFailed, invalidateStatus = false) {
            connection.revokeAccess(email)
            sync.stop()
            connection.forgetAccount()
            _state.value = GoogleConnectionState(busy = true)
            try {
                connection.clearCredentialState()
                finish(ConnectionMessage.Disconnected)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                finish(ConnectionMessage.CredentialClearFailed)
            }
        }
    }

    fun consumeConsent() {
        _state.value = _state.value.copy(consent = null)
    }

    fun consentResult(resultCode: Int, data: Intent?) {
        val email = consentEmail ?: return
        consentEmail = null
        if (resultCode != Activity.RESULT_OK || data == null) {
            permissionRequired()
            return
        }
        continueOperation {
            val consent = connection.authorizationResult(data)
            if (!hasDrivePermission(consent)) {
                permissionRequired()
            } else {
                // 동의 이후에도 같은 계정으로 다시 요청해 저장할 이메일과 토큰을 일치시킨다.
                val confirmed = connection.authorize(email)
                if (confirmed.hasResolution()) permissionRequired() else verify(email, confirmed)
            }
        }
    }

    fun consentLaunchFailed() {
        consentEmail = null
        finish(ConnectionMessage.GoogleError)
    }

    private suspend fun authorize(email: String, interactive: Boolean) {
        val result = connection.authorize(email)
        val pending = result.pendingIntent
        when {
            !result.hasResolution() -> verify(email, result)
            interactive && pending != null -> {
                consentEmail = email
                _state.value = _state.value.copy(consent = pending)
            }
            else -> permissionRequired(showMessage = interactive)
        }
    }

    private suspend fun verify(email: String, result: AuthorizationResult) {
        val token = result.accessToken
        if (token.isNullOrBlank() || !hasDrivePermission(result)) {
            permissionRequired()
            return
        }

        connection.rememberAccount(email)
        _state.value = _state.value.copy(email = email, status = ConnectionStatus.Unverified)
        when (connection.probe(token)) {
            in 200..299 -> {
                _state.value = _state.value.copy(status = ConnectionStatus.Verified)
                sync.onDriveVerified()
                finish()
            }
            401 -> {
                // 만료되거나 철회된 토큰은 Play 서비스 캐시에서 지워 다음 테스트 때 다시 요청한다.
                connection.clearToken(token)
                permissionRequired()
            }
            403 -> finish(ConnectionMessage.DriveForbidden)
            else -> finish(ConnectionMessage.DriveError)
        }
    }

    private fun hasDrivePermission(result: AuthorizationResult): Boolean =
        GoogleDriveConnection.APP_DATA_SCOPE in result.grantedScopes.orEmpty()

    private fun permissionRequired(showMessage: Boolean = true) {
        if (_state.value.email != null) {
            _state.value = _state.value.copy(status = ConnectionStatus.PermissionRequired)
        }
        finish(if (showMessage) ConnectionMessage.PermissionDenied else null)
    }

    private fun runOperation(
        error: ConnectionMessage = ConnectionMessage.GoogleError,
        invalidateStatus: Boolean = true,
        operation: suspend () -> Unit,
    ) {
        val current = _state.value
        if (current.busy) return
        val status = if (invalidateStatus && current.email != null) ConnectionStatus.Unverified else current.status
        _state.value = current.copy(busy = true, status = status, message = null)
        continueOperation(error) {
            when {
                !connection.isOnline() -> finish(ConnectionMessage.NetworkError)
                !connection.hasPlayServices() -> finish(ConnectionMessage.PlayServicesUnavailable)
                else -> operation()
            }
        }
    }

    private fun continueOperation(
        fallback: ConnectionMessage = ConnectionMessage.GoogleError,
        operation: suspend () -> Unit,
    ) {
        viewModelScope.launch {
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: GetCredentialCancellationException) {
                finish(ConnectionMessage.SignInCancelled)
            } catch (_: NoCredentialException) {
                finish(ConnectionMessage.NoAccount)
            } catch (_: IOException) {
                finish(ConnectionMessage.NetworkError)
            } catch (error: ApiException) {
                when {
                    error.statusCode == CommonStatusCodes.NETWORK_ERROR || !connection.isOnline() ->
                        finish(ConnectionMessage.NetworkError)
                    error.statusCode == CommonStatusCodes.CANCELED && fallback == ConnectionMessage.GoogleError ->
                        permissionRequired()
                    else -> finish(fallback)
                }
            } catch (_: Exception) {
                // SDK 오류 원문에는 인증 정보가 포함될 수 있어 화면이나 로그에 전달하지 않는다.
                finish(if (connection.isOnline()) fallback else ConnectionMessage.NetworkError)
            }
        }
    }

    private fun finish(message: ConnectionMessage? = null) {
        _state.value = _state.value.copy(busy = false, consent = null, message = message)
    }
}
