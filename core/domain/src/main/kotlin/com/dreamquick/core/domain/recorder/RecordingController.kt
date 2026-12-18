package com.dreamquick.core.domain.recorder

import kotlinx.coroutines.flow.StateFlow

enum class RecordingPhase { IDLE, STARTING, RECORDING, SAVING, RECOVERING }

data class RecordingSessionState(
    val sessionId: Long = 0L,
    val phase: RecordingPhase = RecordingPhase.IDLE,
    val recordedAt: Long? = null,
    val startedAtElapsedMs: Long? = null,
    val checkingRecovery: Boolean = true,
    val recoveryChecked: Boolean = false,
    val pendingRecoveryId: String? = null,
    val pendingRecoveryCount: Int = 0,
    val pendingRecoveryCanSave: Boolean = true,
    val unreadableRecoveryCount: Int = 0,
    val errorMessage: String? = null,
    val savedDreamEntryId: String? = null,
    val saveCompletedEventId: Int = 0,
) {
    val isBusy: Boolean
        get() = checkingRecovery || phase in listOf(RecordingPhase.STARTING, RecordingPhase.SAVING, RecordingPhase.RECOVERING)
    val hasRecordingWork: Boolean
        get() = phase in listOf(RecordingPhase.STARTING, RecordingPhase.RECORDING, RecordingPhase.SAVING)
    val canStart: Boolean
        get() = phase == RecordingPhase.IDLE && !isBusy && recoveryChecked
}

/** Platform boundary: UI commands never directly acquire or release the microphone. */
interface RecordingController {
    val state: StateFlow<RecordingSessionState>
    fun start()
    fun stop()
    fun discard(): Boolean
    suspend fun refreshPendingRecordings()
    suspend fun retryPendingRecording()
    suspend fun retainInterruptedRecording()
    fun consumeSavedEvent(eventId: Int): Boolean
    fun elapsedDurationMs(): Long
    suspend fun readPeakAmplitude(): Int? = null
}
