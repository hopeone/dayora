package com.hopeone.myjournal

import androidx.work.WorkInfo.State
import com.hopeone.myjournal.sync.SyncOutcome
import com.hopeone.myjournal.sync.SyncStatus
import com.hopeone.myjournal.sync.needsAutomaticRequest
import com.hopeone.myjournal.sync.recentlySynced
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JournalSyncScheduleTest {
    @Test
    fun savesDuringSyncKeepOneFollowUpAndPollingDoesNotAddWork() {
        assertFalse(needsAutomaticRequest(listOf(State.RUNNING), localChange = false))
        assertTrue(needsAutomaticRequest(listOf(State.RUNNING), localChange = true))
        assertFalse(needsAutomaticRequest(listOf(State.RUNNING, State.BLOCKED), localChange = true))
        assertFalse(needsAutomaticRequest(listOf(State.ENQUEUED), localChange = true))
        assertTrue(needsAutomaticRequest(listOf(State.SUCCEEDED), localChange = false))
    }

    @Test
    fun onlyRecentSuccessSuppressesRedundantChecks() {
        val success = SyncStatus(enabled = true, outcome = SyncOutcome.Success, lastSuccess = 100_000L)
        assertTrue(recentlySynced(success, now = 159_999L))
        assertFalse(recentlySynced(success, now = 160_000L))
        assertFalse(recentlySynced(success, now = 99_999L))
        assertFalse(recentlySynced(success.copy(outcome = SyncOutcome.Retrying), now = 101_000L))
    }
}
