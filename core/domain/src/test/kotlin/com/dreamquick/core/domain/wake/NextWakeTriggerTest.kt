package com.dreamquick.core.domain.wake

import com.dreamquick.core.model.settings.WakeAlarmSettings
import com.dreamquick.core.model.settings.WakeScheduleMode
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class NextWakeTriggerTest {
    @Test fun staleEarlyOrDisabledRemindersAreRejected() {
        val settings = WakeAlarmSettings(enabled = true, updatedAt = 10L)
        assertTrue(isCurrentWakeReminder(settings, 10L, 1_000L, 1_000L))
        assertFalse(isCurrentWakeReminder(settings, 9L, 1_000L, 1_000L))
        assertFalse(isCurrentWakeReminder(settings, 10L, 1_001L, 1_000L))
        assertFalse(isCurrentWakeReminder(settings, 10L, 0L, 1_000L))
        assertFalse(isCurrentWakeReminder(settings.copy(enabled = false), 10L, 1_000L, 1_000L))
    }
    private val utc = ZoneId.of("UTC")
    private fun millis(value: String) = Instant.parse(value).toEpochMilli()

    @Test fun selfTimeRollsToTomorrowAtOrAfterTrigger() {
        val settings = WakeAlarmSettings(enabled = true, hour = 7, minute = 30)
        val today = millis("2026-09-16T07:30:00Z")
        assertEquals(today, nextWakeTrigger(settings, today - 1, utc, null))
        assertEquals(millis("2026-09-17T07:30:00Z"), nextWakeTrigger(settings, today, utc, null))
    }

    @Test fun missingAndExpiredSystemAlarmsNeverScheduleImmediateLoops() {
        val settings = WakeAlarmSettings(enabled = true, scheduleMode = WakeScheduleMode.NEXT_SYSTEM_ALARM)
        for (system in listOf(null, 999L, 1_000L)) assertNull(nextWakeTrigger(settings, 1_000L, utc, system))
        assertEquals(1_001L, nextWakeTrigger(settings, 1_000L, utc, 1_001L))
        assertNull(nextWakeTrigger(settings.copy(enabled = false), 1_000L, utc, 1_001L))
    }

    @Test fun dailyTimeUsesCalendarDateAcrossDaylightSaving() {
        val zone = ZoneId.of("America/New_York")
        val settings = WakeAlarmSettings(enabled = true, hour = 7)
        assertEquals(millis("2026-03-08T11:00:00Z"), nextWakeTrigger(settings, millis("2026-03-07T12:00:00Z"), zone, null))
    }
}
