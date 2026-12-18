package com.dreamquick.feature.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dreamquick.core.domain.recorder.RecordingController
import com.dreamquick.core.domain.recorder.RecordingPhase
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.sqrt

data class RecordUiState(
    val phase: RecordingPhase = RecordingPhase.IDLE,
    val isRecording: Boolean = false,
    val elapsedDurationMs: Long = 0L,
    val isBusy: Boolean = true,
    val canStart: Boolean = false,
    val canRetryRecoveryCheck: Boolean = false,
    val errorMessage: String? = null,
    val permissionMessage: String? = null,
    val saveFeedbackMessage: String? = null,
    val pendingRecoveryId: String? = null,
    val pendingRecoveryCount: Int = 0,
    val pendingRecoveryCanSave: Boolean = true,
    val unreadableRecoveryCount: Int = 0,
    val saveCompletedEventId: Int = 0,
)

class RecordViewModel(
    private val controller: RecordingController,
) : ViewModel() {
    private val mutableState = MutableStateFlow(RecordUiState())
    val uiState: StateFlow<RecordUiState> = mutableState.asStateFlow()
    private var discardPending = false

    init {
        viewModelScope.launch {
            controller.state.collectLatest { state ->
                mutableState.update { previous ->
                    RecordUiState(
                        phase = state.phase,
                        isRecording = state.phase == RecordingPhase.RECORDING,
                        elapsedDurationMs = controller.elapsedDurationMs(),
                        isBusy = state.isBusy,
                        canStart = state.canStart,
                        canRetryRecoveryCheck = !state.recoveryChecked && !state.isBusy,
                        errorMessage = state.errorMessage,
                        permissionMessage = previous.permissionMessage,
                        saveFeedbackMessage = state.savedDreamEntryId?.takeIf { state.saveCompletedEventId > 0 }?.let { "已保存" },
                        pendingRecoveryId = state.pendingRecoveryId,
                        pendingRecoveryCount = state.pendingRecoveryCount,
                        pendingRecoveryCanSave = state.pendingRecoveryCanSave,
                        unreadableRecoveryCount = state.unreadableRecoveryCount,
                        saveCompletedEventId = state.saveCompletedEventId,
                    )
                }
                while (state.phase == RecordingPhase.RECORDING) {
                    mutableState.update { it.copy(elapsedDurationMs = controller.elapsedDurationMs()) }
                    delay(1_000L)
                }
            }
        }
        refreshPendingRecordings()
    }

    fun refreshPendingRecordings() {
        viewModelScope.launch { controller.refreshPendingRecordings() }
    }

    fun startRecording() {
        if (!controller.state.value.canStart) return
        mutableState.update { it.copy(permissionMessage = null) }
        controller.start()
    }

    suspend fun readLevel(): Float = normalizedPeak(controller.readPeakAmplitude())

    fun stopRecording() = controller.stop()

    fun retryPendingRecording() {
        viewModelScope.launch { controller.retryPendingRecording() }
    }

    fun retainInterruptedRecording() {
        viewModelScope.launch { controller.retainInterruptedRecording() }
    }

    fun cancelAndDiscardRecording(onDiscarded: () -> Unit) {
        if (discardPending) return
        val sessionId = controller.state.value.sessionId
        if (!controller.discard()) return
        discardPending = true
        viewModelScope.launch {
            try {
                val state = controller.state.first {
                    it.sessionId != sessionId || it.phase == RecordingPhase.IDLE || it.errorMessage != null
                }
                if (state.sessionId == sessionId && state.phase == RecordingPhase.IDLE &&
                    state.errorMessage == null && state.savedDreamEntryId == null) onDiscarded()
            } finally {
                discardPending = false
            }
        }
    }

    fun consumeSavedEvent(eventId: Int): String? {
        val state = controller.state.value
        if (eventId <= 0 || state.saveCompletedEventId != eventId) return null
        val id = state.savedDreamEntryId ?: return null
        return id.takeIf { controller.consumeSavedEvent(eventId) }
    }

    fun onRecordPermissionDenied() {
        mutableState.update { it.copy(permissionMessage = "需要麦克风权限才能录音。") }
    }

    // Clearing a page only cancels its observers. The service owns microphone cleanup.
    companion object {
        fun factory(controller: RecordingController): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = RecordViewModel(controller) as T
            }
    }
}

/** Keep a quiet voice visible without turning a missing or silent sample into a pulse. */
internal fun normalizedPeak(peak: Int?): Float = sqrt((peak ?: 0).coerceIn(0, 32767) / 32767f)
