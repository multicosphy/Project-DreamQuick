package com.dreamquick.core.domain.wake

import com.dreamquick.core.model.settings.WakeAlarmSettings

interface WakeScheduler {
    fun getCapability(): WakeScheduleCapability

    fun scheduleNext(settings: WakeAlarmSettings): WakeScheduleResult

    fun cancel(): WakeScheduleResult
}

data class WakeScheduleCapability(
    val canScheduleExactAlarms: Boolean,
    val requiresUserPermission: Boolean,
    val message: String,
)

data class WakeScheduleResult(
    val scheduled: Boolean,
    val message: String,
)
