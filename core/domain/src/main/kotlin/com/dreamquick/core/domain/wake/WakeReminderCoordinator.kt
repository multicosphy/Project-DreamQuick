package com.dreamquick.core.domain.wake

import com.dreamquick.core.domain.repository.SettingsRepository
import com.dreamquick.core.model.settings.WakeAlarmSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One application-scoped instance serializes preference writes and all alarm replans. */
class WakeReminderCoordinator(
    private val repository: SettingsRepository,
    private val scheduler: WakeScheduler,
) {
    private val mutex = Mutex()

    suspend fun getSavedSettings(): WakeAlarmSettings = repository.getSettings().wakeAlarmSettings
    fun getCapability(): WakeScheduleCapability = scheduler.getCapability()

    suspend fun save(settings: WakeAlarmSettings): WakeScheduleResult = mutex.withLock {
        repository.updateWakeAlarmSettings(settings)
        schedule(settings)
    }

    suspend fun reconcile(): WakeScheduleResult = mutex.withLock {
        schedule(getSavedSettings())
    }

    suspend fun onAlarm(version: Long, triggerAt: Long, now: Long, notify: (WakeAlarmSettings) -> Unit) {
        mutex.withLock {
            val settings = getSavedSettings()
            try {
                if (isCurrentWakeReminder(settings, version, triggerAt, now)) notify(settings)
            } finally {
                schedule(settings)
            }
        }
    }

    private fun schedule(settings: WakeAlarmSettings): WakeScheduleResult = try {
        scheduler.scheduleNext(settings)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        WakeScheduleResult(false, "提醒安排失败，请重新保存以重试。")
    }
}
