package com.dreamquick.feature.wake

import com.dreamquick.core.domain.repository.SettingsRepository
import com.dreamquick.core.domain.wake.WakeScheduleCapability
import com.dreamquick.core.domain.wake.WakeScheduleResult
import com.dreamquick.core.domain.wake.WakeScheduler
import com.dreamquick.core.domain.wake.WakeReminderCoordinator
import com.dreamquick.core.model.settings.AppSettings
import com.dreamquick.core.model.settings.WakeAlarmSettings
import com.dreamquick.core.model.settings.WakeScheduleMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@OptIn(ExperimentalCoroutinesApi::class)
class WakeViewModelTest {
    @Test fun `localized permission errors clear on edit and a successful retry`() = runTest {
        val f = fixture()
        f.viewModel.load()
        advanceUntilIdle()
        f.viewModel.updateEnabled(true)
        f.viewModel.onNotificationPermissionDenied()
        assertEquals(WakeIssue.NOTIFICATIONS, f.viewModel.uiState.value.issue)
        f.viewModel.updateHour("25")
        f.viewModel.save()
        assertEquals(WakeIssue.INVALID_TIME, f.viewModel.uiState.value.issue)
        assertEquals(0, f.settingsRepository.writes)
        f.viewModel.updateHour("08")
        f.viewModel.save()
        advanceUntilIdle()
        assertEquals(WakeSaveStatus.SAVED, f.viewModel.uiState.value.saveStatus)
        assertNull(f.viewModel.uiState.value.issue)
    }

    @Test fun `alarm failure can be reported separately from a successful write`() = runTest {
        val f = fixture()
        f.viewModel.load()
        advanceUntilIdle()
        f.scheduler.failSchedule = true
        f.viewModel.updateEnabled(true)
        f.viewModel.save()
        advanceUntilIdle()
        assertEquals(WakeIssue.SCHEDULE, f.viewModel.uiState.value.issue)
        assertEquals(WakeSaveStatus.SAVED, f.viewModel.uiState.value.saveStatus)
    }

    @Test fun `read failure blocks saving defaults until explicit reload succeeds`() = runTest {
        val f = fixture()
        f.settingsRepository.failRead = true
        f.viewModel.load()
        advanceUntilIdle()
        assertEquals(false, f.viewModel.uiState.value.hasLoadedSettings)
        f.viewModel.save()
        advanceUntilIdle()
        assertEquals(0, f.settingsRepository.writes)
        assertNull(f.scheduler.scheduledSettings)
        f.settingsRepository.failRead = false
        f.viewModel.load()
        advanceUntilIdle()
        assertTrue(f.viewModel.uiState.value.hasLoadedSettings)
        f.viewModel.save()
        advanceUntilIdle()
        assertEquals(1, f.settingsRepository.writes)
    }

    @Test
    fun `permission return must not overwrite draft`() = runTest {
        val f = fixture()
        f.viewModel.load()
        advanceUntilIdle()
        f.viewModel.updateEnabled(true)
        f.viewModel.updateHour("8")
        f.viewModel.updateMinute("35")
        f.viewModel.load()
        advanceUntilIdle()
        assertEquals("8", f.viewModel.uiState.value.hourInput)
        assertEquals("35", f.viewModel.uiState.value.minuteInput)
        assertTrue(f.viewModel.uiState.value.enabled)
        assertNull(f.settingsRepository.updatedSettings)
    }

    @get:Rule
    val mainDispatcherRule = WakeMainDispatcherRule()

    @Test fun `duplicate save is ignored and disabling ignores invalid unused time`() = runTest {
        val f = fixture()
        f.viewModel.load()
        advanceUntilIdle()
        f.viewModel.updateHour("99")
        f.viewModel.updateEnabled(false)
        f.viewModel.save()
        f.viewModel.save()
        advanceUntilIdle()
        assertEquals(1, f.settingsRepository.writes)
        assertEquals(false, f.scheduler.scheduledSettings?.enabled)
    }

    @Test fun `scheduling failure reports already persisted preferences honestly`() = runTest {
        val f = fixture()
        f.viewModel.load()
        advanceUntilIdle()
        f.scheduler.failSchedule = true
        f.viewModel.updateEnabled(true)
        f.viewModel.save()
        advanceUntilIdle()
        assertEquals(true, f.settingsRepository.updatedSettings?.enabled)
        assertTrue(f.viewModel.uiState.value.saveMessage!!.contains("已保存"))
        assertTrue(f.viewModel.uiState.value.errorMessage!!.contains("安排失败"))
        assertEquals(false, f.viewModel.uiState.value.isSaving)
    }

    @Test fun `permission refresh retains draft and exposes explicit permission flag`() = runTest {
        val f = fixture()
        f.viewModel.load()
        advanceUntilIdle()
        f.viewModel.updateMinute("42")
        f.scheduler.allowed = false
        f.viewModel.refreshCapability()
        assertEquals("42", f.viewModel.uiState.value.minuteInput)
        assertTrue(f.viewModel.uiState.value.requiresExactAlarmPermission)
        assertNull(f.scheduler.scheduledSettings)
    }

    @Test fun `edits made while saving are retained as unsaved draft`() = runTest {
        val f = fixture()
        f.viewModel.load()
        advanceUntilIdle()
        f.viewModel.save()
        f.viewModel.updateMinute("48")
        advanceUntilIdle()
        assertEquals("48", f.viewModel.uiState.value.minuteInput)
        assertEquals(0, f.settingsRepository.updatedSettings?.minute)
        assertTrue(f.viewModel.uiState.value.saveMessage!!.contains("尚未保存"))
    }

    @Test
    fun `invalid time blocks persistence and scheduling`() = runTest {
        val fixture = fixture()
        fixture.viewModel.load()
        advanceUntilIdle()

        fixture.viewModel.updateEnabled(true)
        fixture.viewModel.updateHour("24")
        fixture.viewModel.updateMinute("00")
        fixture.viewModel.save()

        assertEquals("请输入有效时间，例如 07:30。", fixture.viewModel.uiState.value.errorMessage)
        assertNull(fixture.settingsRepository.updatedSettings)
        assertNull(fixture.scheduler.scheduledSettings)
    }

    @Test
    fun `save persists settings and reports scheduler result`() = runTest {
        val fixture = fixture()
        fixture.viewModel.load()
        advanceUntilIdle()

        fixture.viewModel.updateEnabled(true)
        fixture.viewModel.updateHour("6")
        fixture.viewModel.updateMinute("05")
        fixture.viewModel.save()
        advanceUntilIdle()

        assertEquals(true, fixture.settingsRepository.updatedSettings?.enabled)
        assertEquals(6, fixture.settingsRepository.updatedSettings?.hour)
        assertEquals(5, fixture.settingsRepository.updatedSettings?.minute)
        assertEquals(WakeScheduleMode.APP_TIME, fixture.scheduler.scheduledSettings?.scheduleMode)
        assertEquals("已安排", fixture.viewModel.uiState.value.scheduleMessage)
        assertTrue(fixture.viewModel.uiState.value.saveMessage?.contains("已保存") == true)
    }

    @Test
    fun `disabling wake preference asks scheduler to cancel`() = runTest {
        val fixture = fixture()
        fixture.viewModel.load()
        advanceUntilIdle()

        fixture.viewModel.updateEnabled(false)
        fixture.viewModel.save()
        advanceUntilIdle()

        assertEquals(false, fixture.settingsRepository.updatedSettings?.enabled)
        assertEquals(false, fixture.scheduler.scheduledSettings?.enabled)
        assertEquals("已关闭", fixture.viewModel.uiState.value.scheduleMessage)
    }

    @Test
    fun notificationPermissionDenied_doesNotReportSavedState() = runTest {
        val fixture = fixture()

        fixture.viewModel.onNotificationPermissionDenied()

        assertEquals("未授予通知权限，唤醒设置未保存。请允许通知后再保存。", fixture.viewModel.uiState.value.errorMessage)
        assertNull(fixture.viewModel.uiState.value.saveMessage)
        assertNull(fixture.settingsRepository.updatedSettings)
    }

    private fun fixture(): WakeFixture {
        val settingsRepository = FakeSettingsRepository()
        val scheduler = FakeWakeScheduler()
        return WakeFixture(
            viewModel = WakeViewModel(WakeReminderCoordinator(settingsRepository, scheduler)),
            settingsRepository = settingsRepository,
            scheduler = scheduler,
        )
    }
}

private data class WakeFixture(
    val viewModel: WakeViewModel,
    val settingsRepository: FakeSettingsRepository,
    val scheduler: FakeWakeScheduler,
)

private class FakeSettingsRepository : SettingsRepository {
    private var settings = AppSettings(localOnlyModeEnabled = true)
    var updatedSettings: WakeAlarmSettings? = null
    var writes = 0
    var failRead = false

    override suspend fun getSettings(): AppSettings {
        check(!failRead) { "settings unavailable" }
        return settings
    }

    override suspend fun updateLocalOnlyMode(enabled: Boolean) {
        settings = settings.copy(localOnlyModeEnabled = enabled)
    }

    override suspend fun updateWakeAlarmSettings(settings: WakeAlarmSettings) {
        writes++
        this.settings = this.settings.copy(wakeAlarmSettings = settings)
        updatedSettings = settings
    }
}

private class FakeWakeScheduler : WakeScheduler {
    var scheduledSettings: WakeAlarmSettings? = null
    var failSchedule = false
    var allowed = true

    override fun getCapability(): WakeScheduleCapability {
        return WakeScheduleCapability(
            canScheduleExactAlarms = allowed,
            requiresUserPermission = !allowed,
            message = "测试环境允许安排唤醒。",
        )
    }

    override fun scheduleNext(settings: WakeAlarmSettings): WakeScheduleResult {
        check(!failSchedule) { "schedule failed" }
        scheduledSettings = settings
        return WakeScheduleResult(
            scheduled = settings.enabled,
            message = if (settings.enabled) "已安排" else "已关闭",
        )
    }

    override fun cancel(): WakeScheduleResult {
        return WakeScheduleResult(scheduled = false, message = "已关闭")
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WakeMainDispatcherRule : TestWatcher() {
    private val dispatcher = StandardTestDispatcher()

    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
