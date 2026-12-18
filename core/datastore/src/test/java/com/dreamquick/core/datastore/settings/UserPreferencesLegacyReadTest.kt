package com.dreamquick.core.datastore.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.stringPreferencesKey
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UserPreferencesLegacyReadTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun readsPreviousVersionPreferencesWithoutChangingTheirMeaning() = runBlocking {
        val encoded = checkNotNull(javaClass.getResourceAsStream("/legacy-preferences-1.1.1.base64"))
            .bufferedReader().use { it.readText().trim() }
        val file = temporary.newFile("legacy.preferences_pb")
        file.writeBytes(Base64.getDecoder().decode(encoded))
        val job = SupervisorJob()
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        try {
            val settings = UserPreferencesDataSource(store).getSettings()
            assertFalse(settings.localOnlyModeEnabled)
            assertEquals(WakeAlarmSettings(true, WakeScheduleMode.NEXT_SYSTEM_ALARM, 6, 47, true, true, 123456),
                settings.wakeAlarmSettings)
            assertEquals("keep-me", store.data.first()[stringPreferencesKey("legacy_extra")])
        } finally {
            job.cancelAndJoin()
        }
    }
}
