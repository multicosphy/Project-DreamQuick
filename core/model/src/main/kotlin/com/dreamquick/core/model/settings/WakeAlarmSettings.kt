package com.dreamquick.core.model.settings

data class WakeAlarmSettings(
    val enabled: Boolean = false,
    val scheduleMode: WakeScheduleMode = WakeScheduleMode.APP_TIME,
    val hour: Int = 7,
    val minute: Int = 0,
    val openRecordOnWake: Boolean = true,
    val showLockScreenShortcut: Boolean = false,
    val updatedAt: Long = 0L,
)

enum class WakeScheduleMode {
    APP_TIME,
    NEXT_SYSTEM_ALARM,
}
