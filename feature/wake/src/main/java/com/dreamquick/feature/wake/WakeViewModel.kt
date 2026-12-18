package com.dreamquick.feature.wake

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dreamquick.core.domain.wake.WakeReminderCoordinator
import com.dreamquick.core.model.settings.WakeAlarmSettings
import com.dreamquick.core.model.settings.WakeScheduleMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

enum class WakeIssue(val defaultMessage: String) {
    READ("请先重新读取已保存的设置，避免覆盖原有提醒。"),
    PERMISSION_CHECK("无法检查提醒权限，请稍后重试。"),
    NOTIFICATIONS("未授予通知权限，唤醒设置未保存。请允许通知后再保存。"),
    INVALID_TIME("请输入有效时间，例如 07:30。"),
    SAVE("唤醒设置保存失败，请重试。"),
    SCHEDULE("提醒安排失败，请重新保存以重试。"),
}

enum class WakeSaveStatus(val defaultMessage: String) {
    SAVED("唤醒偏好已保存。"),
    EDITED_DURING_SAVE("此前设置已保存，当前修改尚未保存。"),
}

data class WakeUiState(
    val enabled: Boolean = false,
    val scheduleMode: WakeScheduleMode = WakeScheduleMode.APP_TIME,
    val hourInput: String = "7",
    val minuteInput: String = "00",
    val openRecordOnWake: Boolean = true,
    val showLockScreenShortcut: Boolean = false,
    val isLoading: Boolean = false,
    val hasLoadedSettings: Boolean = false,
    val isSaving: Boolean = false,
    val saveStatus: WakeSaveStatus? = null,
    val scheduleCapabilityMessage: String? = null,
    val requiresExactAlarmPermission: Boolean = false,
    val scheduleMessage: String? = null,
    val issue: WakeIssue? = null,
) {
    val saveMessage get() = saveStatus?.defaultMessage
    val errorMessage get() = if (issue == WakeIssue.SCHEDULE) scheduleMessage ?: issue.defaultMessage else issue?.defaultMessage
    val timeLabel: String
        get() = "${hourInput.padStart(2, '0')}:${minuteInput.padStart(2, '0')}"
}

class WakeViewModel(
    private val reminders: WakeReminderCoordinator,
) : ViewModel() {
    private val _uiState = MutableStateFlow(WakeUiState(isLoading = true))
    val uiState: StateFlow<WakeUiState> = _uiState.asStateFlow()
    private var loaded = false
    private var loading = false

    fun load() {
        if (loaded || loading) {
            refreshCapability()
            return
        }
        loading = true
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, issue = null) }
            runCatching {
                reminders.getSavedSettings() to reminders.getCapability()
            }.onSuccess { (settings, capability) ->
                _uiState.value = WakeUiState(
                    enabled = settings.enabled,
                    scheduleMode = settings.scheduleMode,
                    hourInput = settings.hour.toString(),
                    minuteInput = settings.minute.toString().padStart(2, '0'),
                    openRecordOnWake = settings.openRecordOnWake,
                    showLockScreenShortcut = settings.showLockScreenShortcut,
                    isLoading = false,
                    hasLoadedSettings = true,
                    scheduleCapabilityMessage = capability.message,
                    requiresExactAlarmPermission = capability.requiresUserPermission,
                )
                loaded = true
                loading = false
            }.onFailure { throwable ->
                loading = false
                if (throwable is CancellationException) throw throwable
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        issue = WakeIssue.READ,
                    )
                }
            }
        }
    }

    fun refreshCapability() {
        try {
            val capability = reminders.getCapability()
            _uiState.update { it.copy(
                scheduleCapabilityMessage = capability.message,
                requiresExactAlarmPermission = capability.requiresUserPermission,
                issue = it.issue.takeUnless { issue -> issue == WakeIssue.PERMISSION_CHECK },
            ) }
        } catch (_: Exception) {
            _uiState.update { it.copy(issue = WakeIssue.PERMISSION_CHECK) }
        }
    }

    fun updateEnabled(enabled: Boolean) {
        _uiState.update { it.copy(enabled = enabled, saveStatus = null, scheduleMessage = null, issue = null) }
    }

    fun updateScheduleMode(mode: WakeScheduleMode) {
        _uiState.update { it.copy(scheduleMode = mode, saveStatus = null, scheduleMessage = null, issue = null) }
    }

    fun updateHour(value: String) {
        _uiState.update {
            it.copy(
                hourInput = value.filter(Char::isDigit).take(2),
                saveStatus = null,
                scheduleMessage = null,
                issue = null,
            )
        }
    }

    fun updateMinute(value: String) {
        _uiState.update {
            it.copy(
                minuteInput = value.filter(Char::isDigit).take(2),
                saveStatus = null,
                scheduleMessage = null,
                issue = null,
            )
        }
    }

    fun updateOpenRecordOnWake(enabled: Boolean) {
        _uiState.update {
            it.copy(openRecordOnWake = enabled, saveStatus = null, scheduleMessage = null, issue = null)
        }
    }

    fun updateLockScreenShortcut(enabled: Boolean) {
        _uiState.update {
            it.copy(showLockScreenShortcut = enabled, saveStatus = null, scheduleMessage = null, issue = null)
        }
    }

    fun onNotificationPermissionDenied() {
        _uiState.update {
            it.copy(
                issue = WakeIssue.NOTIFICATIONS,
                saveStatus = null,
                scheduleMessage = null,
            )
        }
    }

    fun save() {
        val current = _uiState.value
        if (!loaded || current.isLoading) {
            _uiState.update { it.copy(issue = WakeIssue.READ) }
            return
        }
        if (current.isSaving) return
        val hour = current.hourInput.toIntOrNull()?.takeIf { it in 0..23 }
        val minute = current.minuteInput.toIntOrNull()?.takeIf { it in 0..59 }
        if (current.enabled && current.scheduleMode == WakeScheduleMode.APP_TIME && (hour == null || minute == null)) {
            _uiState.update { it.copy(issue = WakeIssue.INVALID_TIME, saveStatus = null) }
            return
        }

        _uiState.update { it.copy(isSaving = true, issue = null, saveStatus = null, scheduleMessage = null) }
        viewModelScope.launch {
            runCatching {
                val settings = WakeAlarmSettings(
                    enabled = current.enabled,
                    scheduleMode = current.scheduleMode,
                    hour = hour ?: 7,
                    minute = minute ?: 0,
                    openRecordOnWake = current.openRecordOnWake,
                    showLockScreenShortcut = current.showLockScreenShortcut,
                    updatedAt = System.currentTimeMillis(),
                )
                reminders.save(settings)
            }.onSuccess { scheduleResult ->
                _uiState.update { state ->
                    state.copy(
                        isSaving = false,
                        saveStatus = if (state.sameDraftAs(current)) WakeSaveStatus.SAVED else WakeSaveStatus.EDITED_DURING_SAVE,
                        scheduleMessage = scheduleResult.message,
                        issue = if (current.enabled && !scheduleResult.scheduled) WakeIssue.SCHEDULE else null,
                    )
                }
                refreshCapability()
            }.onFailure { throwable ->
                if (throwable is CancellationException) {
                    _uiState.update { it.copy(isSaving = false) }
                    throw throwable
                }
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        saveStatus = null,
                        issue = WakeIssue.SAVE,
                    )
                }
            }
        }
    }

    private fun WakeUiState.sameDraftAs(other: WakeUiState): Boolean =
        enabled == other.enabled && scheduleMode == other.scheduleMode &&
            hourInput == other.hourInput && minuteInput == other.minuteInput &&
            openRecordOnWake == other.openRecordOnWake && showLockScreenShortcut == other.showLockScreenShortcut

    companion object {
        fun factory(
            reminders: WakeReminderCoordinator,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WakeViewModel(
                        reminders = reminders,
                    ) as T
                }
            }
    }
}
