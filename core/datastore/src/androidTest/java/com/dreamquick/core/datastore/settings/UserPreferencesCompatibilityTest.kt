package com.dreamquick.core.datastore.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dreamquick.core.model.settings.WakeAlarmSettings
import com.dreamquick.core.model.settings.WakeScheduleMode
import java.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UserPreferencesCompatibilityTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun oldPreferencesSurviveReadUpdateAndReopen() = runBlocking {
        val file = temporary.newFile("legacy.preferences_pb")
        val encoded = InstrumentationRegistry.getInstrumentation().context.assets
            .open("legacy-preferences-1.1.1.base64").bufferedReader().use { it.readText().trim() }
        file.writeBytes(Base64.getDecoder().decode(encoded))
        val expected = WakeAlarmSettings(true, WakeScheduleMode.NEXT_SYSTEM_ALARM, 6, 47, true, true, 123456)
        val firstJob = SupervisorJob()
        val firstStore = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + firstJob)) { file }
        try {
            val repository = UserPreferencesDataSource(firstStore)
            assertEquals(expected, repository.getSettings().wakeAlarmSettings)
            assertFalse(repository.getSettings().localOnlyModeEnabled)
            repository.updateLocalOnlyMode(true)
            repository.updateWakeAlarmSettings(expected.copy(hour = 8, updatedAt = 234567))
            assertEquals("keep-me", firstStore.data.first()[stringPreferencesKey("legacy_extra")])
        } finally {
            firstJob.cancelAndJoin()
        }
        val secondJob = SupervisorJob()
        val secondStore = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + secondJob)) { file }
        try {
            val saved = UserPreferencesDataSource(secondStore).getSettings()
            assertTrue(saved.localOnlyModeEnabled)
            assertEquals(expected.copy(hour = 8, updatedAt = 234567), saved.wakeAlarmSettings)
            assertEquals("keep-me", secondStore.data.first()[stringPreferencesKey("legacy_extra")])
        } finally {
            secondJob.cancelAndJoin()
        }
    }

}
