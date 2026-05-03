package com.dreamquick.core.domain.repository

import com.dreamquick.core.model.settings.AppSettings

interface SettingsRepository {
    suspend fun getSettings(): AppSettings

    suspend fun updateLocalOnlyMode(enabled: Boolean)
}
