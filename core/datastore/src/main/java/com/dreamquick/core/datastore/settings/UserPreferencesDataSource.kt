package com.dreamquick.core.datastore.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.dreamquick.core.domain.repository.SettingsRepository
import com.dreamquick.core.model.settings.AppSettings
import com.dreamquick.core.model.settings.WakeAlarmSettings
import com.dreamquick.core.model.settings.WakeScheduleMode
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

class UserPreferencesDataSource(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {
    override suspend fun getSettings(): AppSettings {
        return dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    throw IOException("无法读取已保存的设置，未更改现有提醒。请稍后重试。", exception)
                } else {
                    throw exception
                }
            }
            .map { preferences ->
                AppSettings(
                    localOnlyModeEnabled = preferences[Keys.localOnlyModeEnabled] ?: true,
                    wakeAlarmSettings = WakeAlarmSettings(
                        enabled = preferences[Keys.wakeAlarmEnabled] ?: false,
                        scheduleMode = preferences[Keys.wakeScheduleMode]
                            ?.let { value -> WakeScheduleMode.entries.firstOrNull { it.name == value } }
                            ?: WakeScheduleMode.APP_TIME,
                        hour = preferences[Keys.wakeAlarmHour] ?: 7,
                        minute = preferences[Keys.wakeAlarmMinute] ?: 0,
                        openRecordOnWake = preferences[Keys.wakeOpenRecordOnWake] ?: true,
                        showLockScreenShortcut = preferences[Keys.wakeShowLockScreenShortcut] ?: false,
                        updatedAt = preferences[Keys.wakeUpdatedAt] ?: 0L,
                    ),
                )
            }
            .first()
    }

    override suspend fun updateLocalOnlyMode(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.localOnlyModeEnabled] = enabled
        }
    }

    override suspend fun updateWakeAlarmSettings(settings: WakeAlarmSettings) {
        dataStore.edit { preferences ->
            preferences[Keys.wakeAlarmEnabled] = settings.enabled
            preferences[Keys.wakeScheduleMode] = settings.scheduleMode.name
            preferences[Keys.wakeAlarmHour] = settings.hour
            preferences[Keys.wakeAlarmMinute] = settings.minute
            preferences[Keys.wakeOpenRecordOnWake] = settings.openRecordOnWake
            preferences[Keys.wakeShowLockScreenShortcut] = settings.showLockScreenShortcut
            preferences[Keys.wakeUpdatedAt] = settings.updatedAt
        }
    }

    private object Keys {
        val localOnlyModeEnabled = booleanPreferencesKey("local_only_mode_enabled")
        val wakeAlarmEnabled = booleanPreferencesKey("wake_alarm_enabled")
        val wakeScheduleMode = stringPreferencesKey("wake_schedule_mode")
        val wakeAlarmHour = intPreferencesKey("wake_alarm_hour")
        val wakeAlarmMinute = intPreferencesKey("wake_alarm_minute")
        val wakeOpenRecordOnWake = booleanPreferencesKey("wake_open_record_on_wake")
        val wakeShowLockScreenShortcut = booleanPreferencesKey("wake_show_lock_screen_shortcut")
        val wakeUpdatedAt = longPreferencesKey("wake_updated_at")
    }
}
