package com.hopeone.myjournal.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.await
import androidx.work.workDataOf
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.hopeone.myjournal.JournalApplication
import com.hopeone.myjournal.google.GoogleDriveConnection
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class SyncOutcome { None, Success, Retrying, Failed, Permission, DifferentAccount }

internal data class SyncStatus(
    val enabled: Boolean,
    val outcome: SyncOutcome,
    val lastSuccess: Long,
    val running: Boolean = false,
    val queued: Boolean = false,
)

internal class JournalSyncSchedule(private val context: Context) {
    private val work by lazy { WorkManager.getInstance(context) }
    private val preferences = context.getSharedPreferences("journal_sync", Context.MODE_PRIVATE)
    private val status = MutableStateFlow(readStatus())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scheduling = Mutex()
    private var periodicRegistered = false
    @Volatile private var session = 0
    val lock = Mutex()

    val enabled: Boolean get() = preferences.getBoolean("enabled", false)

    val states get() = combine(status, work.getWorkInfosByTagFlow(TAG)) { saved, tasks ->
        saved.copy(
            running = saved.enabled && tasks.any { it.state == WorkInfo.State.RUNNING },
            queued = saved.enabled && tasks.any {
                (it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED) &&
                    (NOW in it.tags || MANUAL in it.tags)
            },
        )
    }

    fun start() {
        preferences.edit().putBoolean("enabled", true).apply()
        status.value = readStatus()
        schedule(manual = true, registerPeriodic = true)
    }

    fun stop() {
        preferences.edit().putBoolean("enabled", false).remove("outcome").apply()
        status.value = readStatus()
        session++
        scope.launch {
            try {
                scheduling.withLock {
                    periodicRegistered = false
                    if (!enabled) work.cancelAllWorkByTag(TAG).await()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // 이미 비활성화했으므로 남은 작업도 Drive에 접근하지 않는다.
            }
        }
    }

    fun onForeground() = schedule(registerPeriodic = true)

    fun poll() = schedule()

    fun onLocalChange() = schedule(localChange = true)

    fun onDriveVerified() {
        if (enabled && readStatus().outcome == SyncOutcome.Permission) {
            record(SyncOutcome.None)
            schedule(registerPeriodic = true)
        }
    }

    private fun schedule(
        manual: Boolean = false,
        localChange: Boolean = false,
        registerPeriodic: Boolean = false,
    ) {
        if (!enabled) return
        val requestedSession = session
        scope.launch {
            try {
                scheduling.withLock {
                    if (!enabled || requestedSession != session) return@withLock
                    val current = readStatus()
                    if (manual || canRefresh(current)) {
                        enqueueOneTime(manual, localChange)
                    }
                    if (registerPeriodic && !periodicRegistered) {
                        val periodic = PeriodicWorkRequestBuilder<JournalSyncWorker>(30, TimeUnit.MINUTES)
                            .setInitialDelay(30, TimeUnit.MINUTES)
                            .setConstraints(network)
                            .addTag(TAG).build()
                        work.enqueueUniquePeriodicWork(TAG, ExistingPeriodicWorkPolicy.UPDATE, periodic).await()
                        periodicRegistered = true
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // 저장된 Room 변경은 다음 앱 실행이나 수동 요청으로 다시 예약할 수 있다.
                if (requestedSession == session) record(SyncOutcome.Failed)
            }
        }
    }

    private suspend fun enqueueOneTime(manual: Boolean, localChange: Boolean) {
        val name = if (manual) MANUAL else NOW
        if (!manual) {
            val tasks = work.getWorkInfosForUniqueWorkFlow(NOW).first()
            if (!needsAutomaticRequest(tasks.map { it.state }, localChange)) return
        }
        val request = OneTimeWorkRequestBuilder<JournalSyncWorker>()
            .setConstraints(network)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInputData(workDataOf(MANUAL_REQUEST to manual))
            .addTag(TAG).addTag(name).build()
        // 저장 중이던 작업이 끝나기 전 새 변경이 생기면 후속 작업 하나만 남긴다.
        val policy = if (manual) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.APPEND_OR_REPLACE
        work.enqueueUniqueWork(name, policy, request).await()
    }

    fun record(outcome: SyncOutcome) {
        if (!enabled) return
        preferences.edit().apply {
            putString("outcome", outcome.name)
            if (outcome == SyncOutcome.Success) putLong("lastSuccess", System.currentTimeMillis())
        }.apply()
        status.value = readStatus()
    }

    fun readStatus(): SyncStatus = SyncStatus(
        enabled,
        SyncOutcome.valueOf(preferences.getString("outcome", null) ?: SyncOutcome.None.name),
        preferences.getLong("lastSuccess", 0),
    )

    private companion object {
        const val TAG = "journal-drive-sync"
        const val NOW = "journal-drive-sync-now"
        const val MANUAL = "journal-drive-sync-manual"
        val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    }
}

private const val MANUAL_REQUEST = "manualSync"

private fun canRefresh(status: SyncStatus): Boolean =
    status.outcome != SyncOutcome.Permission && status.outcome != SyncOutcome.DifferentAccount

internal fun needsAutomaticRequest(states: List<WorkInfo.State>, localChange: Boolean): Boolean =
    states.none { it == WorkInfo.State.ENQUEUED || it == WorkInfo.State.BLOCKED } &&
        (localChange || WorkInfo.State.RUNNING !in states)

internal fun recentlySynced(status: SyncStatus, now: Long = System.currentTimeMillis()): Boolean =
    status.outcome == SyncOutcome.Success && now - status.lastSuccess in 0 until 60_000L

class JournalSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as JournalApplication
        val schedule = app.syncSchedule
        schedule.lock.withLock {
            val connection = GoogleDriveConnection(app)
            val email = connection.savedEmail
            if (!schedule.enabled || email == null) return@withLock Result.success()
            val ensureAccount = {
                if (!schedule.enabled || connection.savedEmail != email) throw CancellationException("Sync stopped")
            }
            try {
                if (!inputData.getBoolean(MANUAL_REQUEST, false)) {
                    val status = schedule.readStatus()
                    if (!canRefresh(status)) return@withLock Result.success()
                    // 직전에 성공한 작업과 겹친 요청도 새 로컬 변경이 있으면 실행한다.
                    if (recentlySynced(status) && !app.repository.syncDao.hasPending()) {
                        return@withLock Result.success()
                    }
                }
                val accountKey = MessageDigest.getInstance("SHA-256")
                    .digest(email.lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
                val engine = JournalSyncEngine(app.repository, File(app.filesDir, "sync_staging"))
                var token = connection.syncToken(email) ?: return@withLock permission(schedule)
                try {
                    engine.sync(DriveSyncStore(token), accountKey, ensureAccount)
                } catch (error: DriveHttpError) {
                    if (error.status != 401) throw error
                    connection.clearToken(token)
                    token = connection.syncToken(email) ?: return@withLock permission(schedule)
                    engine.sync(DriveSyncStore(token), accountKey, ensureAccount)
                }
                ensureAccount()
                schedule.record(SyncOutcome.Success)
                Result.success()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: DifferentSyncAccount) {
                schedule.record(SyncOutcome.DifferentAccount)
                Result.success()
            } catch (error: DriveHttpError) {
                when {
                    error.status == 401 -> permission(schedule)
                    error.retryable -> retry(schedule)
                    else -> failed(schedule)
                }
            } catch (_: IOException) {
                retry(schedule)
            } catch (error: ApiException) {
                when (error.statusCode) {
                    CommonStatusCodes.NETWORK_ERROR,
                    CommonStatusCodes.TIMEOUT,
                    CommonStatusCodes.CONNECTION_SUSPENDED_DURING_CALL,
                    CommonStatusCodes.INTERNAL_ERROR,
                    -> retry(schedule)
                    CommonStatusCodes.SIGN_IN_REQUIRED,
                    CommonStatusCodes.INVALID_ACCOUNT,
                    CommonStatusCodes.RESOLUTION_REQUIRED,
                    -> permission(schedule)
                    else -> failed(schedule)
                }
            } catch (_: Exception) {
                failed(schedule)
            }
        }
    }

    private fun permission(schedule: JournalSyncSchedule): Result {
        schedule.record(SyncOutcome.Permission)
        return Result.success()
    }

    private fun retry(schedule: JournalSyncSchedule): Result {
        schedule.record(SyncOutcome.Retrying)
        return Result.retry()
    }

    private fun failed(schedule: JournalSyncSchedule): Result {
        // 예약 체인이 막히지 않게 상태에 실패를 남기고 다음 수동/정기 요청을 허용한다.
        schedule.record(SyncOutcome.Failed)
        return Result.success()
    }
}
