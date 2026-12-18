package com.dreamquick.core.domain.wake

import com.dreamquick.core.domain.repository.SettingsRepository
import com.dreamquick.core.model.settings.AppSettings
import com.dreamquick.core.model.settings.WakeAlarmSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WakeReminderCoordinatorTest {
    @Test fun staleReplanCannotOverwriteNewDisable() = runTest {
        val repo = WakeTestRepository()
        val scheduler = WakeTestScheduler()
        val coordinator = WakeReminderCoordinator(repo, scheduler)
        repo.readGate = CompletableDeferred()
        val replan = launch { coordinator.reconcile() }
        runCurrent()
        val disabled = repo.settings.copy(enabled = false, updatedAt = 2L)
        val save = launch { coordinator.save(disabled) }
        runCurrent()
        assertTrue(scheduler.history.isEmpty())
        repo.readGate!!.complete(Unit)
        replan.join()
        save.join()
        assertEquals(listOf(true, false), scheduler.history.map { it.enabled })
        assertEquals(disabled, repo.settings)
    }

    @Test fun cancellationReleasesReplanLock() = runTest {
        val repo = WakeTestRepository()
        val scheduler = WakeTestScheduler()
        val coordinator = WakeReminderCoordinator(repo, scheduler)
        repo.readGate = CompletableDeferred()
        val replan = launch { coordinator.reconcile() }
        runCurrent()
        replan.cancelAndJoin()
        coordinator.save(repo.settings.copy(enabled = false))
        assertEquals(false, scheduler.history.single().enabled)
    }

    @Test fun failedPreferenceWriteDoesNotChangeAlarmButSchedulingFailureKeepsSavedPreference() = runTest {
        val repo = WakeTestRepository()
        val scheduler = WakeTestScheduler()
        val coordinator = WakeReminderCoordinator(repo, scheduler)
        val changed = repo.settings.copy(hour = 8)
        repo.failWrite = true
        assertTrue(runCatching { coordinator.save(changed) }.isFailure)
        assertTrue(scheduler.history.isEmpty())
        assertEquals(7, repo.settings.hour)
        repo.failWrite = false
        scheduler.failSchedule = true
        assertFalse(coordinator.save(changed).scheduled)
        assertEquals(changed, repo.settings)
    }

    @Test fun staleDeliveryDoesNotNotifyAndNotificationFailureStillReplans() = runTest {
        val repo = WakeTestRepository()
        val scheduler = WakeTestScheduler()
        val coordinator = WakeReminderCoordinator(repo, scheduler)
        var count = 0
        coordinator.onAlarm(0L, 100L, 100L) { count++ }
        assertEquals(0, count)
        assertEquals(1, scheduler.history.size)
        assertTrue(runCatching {
            coordinator.onAlarm(1L, 100L, 100L) { count++; error("notification failed") }
        }.isFailure)
        assertEquals(1, count)
        assertEquals(2, scheduler.history.size)
    }
}

private class WakeTestRepository : SettingsRepository {
    var settings = WakeAlarmSettings(enabled = true, updatedAt = 1L)
    var readGate: CompletableDeferred<Unit>? = null
    var failWrite = false
    override suspend fun getSettings(): AppSettings {
        val snapshot = settings
        readGate?.await()
        return AppSettings(localOnlyModeEnabled = true, wakeAlarmSettings = snapshot)
    }
    override suspend fun updateWakeAlarmSettings(settings: WakeAlarmSettings) {
        check(!failWrite)
        this.settings = settings
    }
    override suspend fun updateLocalOnlyMode(enabled: Boolean) = Unit
}

private class WakeTestScheduler : WakeScheduler {
    val history = mutableListOf<WakeAlarmSettings>()
    var failSchedule = false
    override fun getCapability() = WakeScheduleCapability(true, false, "ready")
    override fun scheduleNext(settings: WakeAlarmSettings): WakeScheduleResult {
        check(!failSchedule)
        history += settings
        return WakeScheduleResult(settings.enabled, "scheduled")
    }
    override fun cancel() = WakeScheduleResult(false, "cancelled")
}
