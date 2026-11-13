package com.hopeone.myjournal.google

import android.accounts.Account
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

internal class GoogleDriveConnection(private val context: Context) {
    private val preferences = context.getSharedPreferences("google_connection", Context.MODE_PRIVATE)
    private val credentials = CredentialManager.create(context)
    private val authorization get() = Identity.getAuthorizationClient(context)
    private val scopes = listOf(Scope(APP_DATA_SCOPE))

    val savedEmail: String? get() = preferences.getString("account_email", null)

    fun rememberAccount(email: String) {
        // 계정 재확인에 필요한 이메일만 저장한다. Google 토큰은 현재 요청에서만 사용한다.
        preferences.edit().putString("account_email", email).apply()
    }

    fun forgetAccount() {
        preferences.edit().remove("account_email").apply()
    }

    fun isOnline(): Boolean {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val capabilities = connectivity?.getNetworkCapabilities(connectivity.activeNetwork)
        return capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    fun hasPlayServices(): Boolean =
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == 0

    suspend fun chooseAccount(activity: Activity, webClientId: String): String {
        val option = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = credentials.getCredential(activity, request).credential
        check(credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
        // Google이 선택한 계정을 Drive 권한 요청에 지정한다. ID 토큰은 보관하지 않는다.
        return GoogleIdTokenCredential.createFrom(credential.data).id.also { check(it.isNotBlank()) }
    }

    suspend fun authorize(email: String): AuthorizationResult =
        authorization.authorize(
            AuthorizationRequest.builder()
                .setAccount(Account(email, "com.google"))
                .setRequestedScopes(scopes)
                .setOptOutIncludingGrantedScopes(true)
                .build(),
        ).await()

    fun authorizationResult(data: Intent): AuthorizationResult =
        authorization.getAuthorizationResultFromIntent(data)

    suspend fun syncToken(email: String): String? {
        val result = authorize(email)
        return if (!result.hasResolution() && APP_DATA_SCOPE in result.grantedScopes.orEmpty()) {
            result.accessToken?.takeIf { it.isNotBlank() }
        } else {
            null
        }
    }

    suspend fun clearToken(token: String) {
        authorization.clearToken(ClearTokenRequest.builder().setToken(token).build()).await()
    }

    suspend fun revokeAccess(email: String) {
        val request = RevokeAccessRequest.builder()
            .setAccount(Account(email, "com.google"))
            .setScopes(scopes)
            .build()
        authorization.revokeAccess(request).await()
    }

    suspend fun clearCredentialState() {
        credentials.clearCredentialState(ClearCredentialStateRequest())
    }

    suspend fun probe(token: String): Int = withContext(Dispatchers.IO) {
        // 빈 appDataFolder도 성공이다. 파일 목록의 최소 메타데이터만 요청한다.
        val url = URL("https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&pageSize=1&fields=files(id)")
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.responseCode
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val APP_DATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}
