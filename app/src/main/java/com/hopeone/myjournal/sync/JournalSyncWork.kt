package com.hopeone.myjournal.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkInfo
import androidx.work.WorkerParameters

internal enum class SyncOutcome { None, Success, Retrying, Failed, Permission, DifferentAccount }

internal data class SyncStatus(
    val enabled: Boolean,
    val outcome: SyncOutcome,
    val lastSuccess: Long,
    val running: Boolean = false,
    val queued: Boolean = false,
)

internal fun needsAutomaticRequest(states: List<WorkInfo.State>, localChange: Boolean): Boolean =
    states.none { it == WorkInfo.State.ENQUEUED || it == WorkInfo.State.BLOCKED } &&
        (localChange || WorkInfo.State.RUNNING !in states)

internal fun recentlySynced(status: SyncStatus, now: Long = System.currentTimeMillis()): Boolean =
    status.outcome == SyncOutcome.Success && now - status.lastSuccess in 0 until 60_000L

// 이전 버전에서 예약된 작업이 업그레이드 후 Drive에 접근하지 않도록 종료한다.
class JournalSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = Result.success()
}
