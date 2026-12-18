package com.dreamquick.core.model.settings

data class AppSettings(
    val localOnlyModeEnabled: Boolean,
    val wakeAlarmSettings: WakeAlarmSettings = WakeAlarmSettings(),
)
