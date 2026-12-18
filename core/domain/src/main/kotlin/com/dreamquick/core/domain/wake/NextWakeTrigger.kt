package com.dreamquick.core.domain.wake

import com.dreamquick.core.model.settings.WakeAlarmSettings
import com.dreamquick.core.model.settings.WakeScheduleMode
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

fun isCurrentWakeReminder(settings: WakeAlarmSettings, version: Long, triggerAt: Long, now: Long): Boolean =
    settings.enabled && settings.updatedAt == version && triggerAt > 0 && triggerAt <= now

fun nextWakeTrigger(
    settings: WakeAlarmSettings,
    nowMillis: Long,
    zone: ZoneId,
    nextSystemAlarmMillis: Long?,
): Long? {
    if (!settings.enabled) return null
    if (settings.scheduleMode == WakeScheduleMode.NEXT_SYSTEM_ALARM) {
        return nextSystemAlarmMillis?.takeIf { it > nowMillis }
    }
    val time = LocalTime.of(settings.hour, settings.minute)
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val candidate = today.atTime(time).atZone(zone).toInstant().toEpochMilli()
    return if (candidate > nowMillis) candidate else today.plusDays(1).atTime(time).atZone(zone).toInstant().toEpochMilli()
}
