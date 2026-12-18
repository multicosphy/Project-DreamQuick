package com.dreamquick.core.datastore.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import com.dreamquick.core.domain.wake.WakeReminderCoordinator
import com.dreamquick.core.domain.wake.WakeScheduleCapability
import com.dreamquick.core.domain.wake.WakeScheduleResult
import com.dreamquick.core.domain.wake.WakeScheduler
import com.dreamquick.core.model.settings.WakeAlarmSettings
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class UserPreferencesFailureTest {
    @Test fun readFailureDoesNotReplaceExistingReminderWithDefaults() = runBlocking {
        val store = FailingPreferences()
        val scheduled = mutableListOf<WakeAlarmSettings>()
        val scheduler = object : WakeScheduler {
            override fun getCapability() = WakeScheduleCapability(true, false, "ready")
            override fun scheduleNext(settings: WakeAlarmSettings): WakeScheduleResult {
                scheduled += settings
                return WakeScheduleResult(settings.enabled, "scheduled")
            }
            override fun cancel(): WakeScheduleResult = error("Must not cancel on read failure")
        }
        val reminders = WakeReminderCoordinator(UserPreferencesDataSource(store), scheduler)
        assertTrue(runCatching { reminders.reconcile() }.exceptionOrNull() is IOException)
        assertTrue(scheduled.isEmpty())
        assertTrue(runCatching { reminders.onAlarm(0, 100, 100) { error("Must not notify") } }.isFailure)
        assertTrue(scheduled.isEmpty())
        store.failure = null
        assertTrue(reminders.reconcile().scheduled)
        assertTrue(scheduled.single().enabled)
    }

    @Test fun cancellationIsNotConvertedToDefaultSettings() = runBlocking {
        val store = FailingPreferences().apply { failure = CancellationException("cancelled") }
        assertTrue(runCatching { UserPreferencesDataSource(store).getSettings() }.exceptionOrNull() is CancellationException)
    }
}

private class FailingPreferences : DataStore<Preferences> {
    var failure: Exception? = IOException("storage unavailable")
    override val data = flow {
        failure?.let { throw it }
        emit(preferencesOf(booleanPreferencesKey("wake_alarm_enabled") to true))
    }
    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
        error("No writes expected")
}
