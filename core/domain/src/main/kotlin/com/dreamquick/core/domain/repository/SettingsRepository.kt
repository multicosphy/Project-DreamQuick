package com.dreamquick.core.domain.repository

import com.dreamquick.core.model.settings.AppSettings
import com.dreamquick.core.model.settings.WakeAlarmSettings

interface SettingsRepository {
    suspend fun getSettings(): AppSettings

    suspend fun updateLocalOnlyMode(enabled: Boolean)

    suspend fun updateWakeAlarmSettings(settings: WakeAlarmSettings)
}
