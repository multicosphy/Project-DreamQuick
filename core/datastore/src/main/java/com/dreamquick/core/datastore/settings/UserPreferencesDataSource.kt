package com.dreamquick.core.datastore.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.dreamquick.core.domain.repository.SettingsRepository
import com.dreamquick.core.model.settings.AppSettings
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
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { preferences ->
                AppSettings(
                    localOnlyModeEnabled = preferences[Keys.localOnlyModeEnabled] ?: true,
                )
            }
            .first()
    }

    override suspend fun updateLocalOnlyMode(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.localOnlyModeEnabled] = enabled
        }
    }

    private object Keys {
        val localOnlyModeEnabled = booleanPreferencesKey("local_only_mode_enabled")
    }
}
