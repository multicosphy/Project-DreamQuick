package com.dreamquick.core.domain.recorder

import com.dreamquick.core.domain.usecase.GetPendingRecordingsUseCase
import com.dreamquick.core.domain.usecase.RetryPendingRecordingUseCase
import com.dreamquick.core.domain.usecase.StartRecordingUseCase
import com.dreamquick.core.domain.usecase.StopRecordingUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/** Shared process state; microphone operations run only in the owning service's scope. */
class RecordingSession(
    private val startRecording: StartRecordingUseCase,
    private val stopRecording: StopRecordingUseCase,
    private val retryRecording: RetryPendingRecordingUseCase,
    private val getPendingRecordings: GetPendingRecordingsUseCase,
    private val elapsedRealtime: () -> Long,
) {
    private val mutableState = MutableStateFlow(RecordingSessionState())
    val state = mutableState.asStateFlow()
    private val operation = Mutex()
    private var saveSequence = 0

    fun requestStart(): Long? {
        if (!operation.tryLock()) return null
        try {
            val current = state.value
            if (!current.canStart) return null
            val id = maxOf(current.sessionId + 1L, elapsedRealtime())
            mutableState.value = current.copy(
                sessionId = id, phase = RecordingPhase.STARTING,
                errorMessage = null, savedDreamEntryId = null, saveCompletedEventId = 0,
            )
            return id
        } finally {
            operation.unlock()
        }
    }

    fun isStartPending(id: Long): Boolean =
        state.value.sessionId == id && state.value.phase == RecordingPhase.STARTING

    fun rejectStart(id: Long, message: String) {
        mutableState.update {
            if (it.sessionId == id && it.phase == RecordingPhase.STARTING) {
                it.copy(phase = RecordingPhase.IDLE, errorMessage = message)
            } else it
        }
    }

    fun reportCommandFailure(message: String?) {
        mutableState.update { it.copy(errorMessage = message) }
    }

    suspend fun start(id: Long) {
        if (!operation.tryLock()) return
        try {
            if (!isStartPending(id)) return
            try {
                val recordedAt = startRecording()
                currentCoroutineContext().ensureActive()
                if (!isStartPending(id)) {
                    stopRecording.interrupt()
                    return
                }
                mutableState.update {
                    it.copy(phase = RecordingPhase.RECORDING, recordedAt = recordedAt, startedAtElapsedMs = elapsedRealtime())
                }
            } catch (cancelled: CancellationException) {
                stopRecording.interrupt()
                withContext(NonCancellable) { publishStopFailure("录音启动已中断，请检查待恢复录音。") }
                throw cancelled
            } catch (failure: Exception) {
                withContext(NonCancellable) { publishStopFailure(failure.message ?: "开始录音失败，请重试。") }
            }
        } finally {
            operation.unlock()
        }
    }

    suspend fun stopAndSave(id: Long) {
        if (!operation.tryLock()) return
        try {
            val current = state.value
            if (current.sessionId != id || current.phase != RecordingPhase.RECORDING) return
            val recordedAt = current.recordedAt ?: return
            mutableState.value = current.copy(phase = RecordingPhase.SAVING, errorMessage = null)
            try {
                val entryId = stopRecording(recordedAt)
                publishSaved(entryId)
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable) { publishStopFailure("保存已中断，请检查待恢复录音。") }
                throw cancelled
            } catch (failure: Exception) {
                withContext(NonCancellable) { publishStopFailure(failure.message ?: "停止录音失败，请重试。") }
            }
        } finally {
            operation.unlock()
        }
    }

    suspend fun discard(id: Long) {
        if (!operation.tryLock()) return
        try {
            if (state.value.sessionId != id || state.value.phase != RecordingPhase.RECORDING) return
            try {
                stopRecording.cancelAndDiscard()
                mutableState.update {
                    it.copy(phase = RecordingPhase.IDLE, recordedAt = null, startedAtElapsedMs = null, errorMessage = null)
                }
            } catch (failure: Exception) {
                withContext(NonCancellable) { publishStopFailure(failure.message ?: "未能放弃录音，请检查保留的文件。") }
                if (failure is CancellationException) throw failure
            }
        } finally {
            operation.unlock()
        }
    }

    // Called after the service cancels its scope. Never delete an audio asset being saved.
    fun serviceDestroyed(id: Long) {
        val current = state.value
        if (current.sessionId != id || current.phase !in listOf(RecordingPhase.STARTING, RecordingPhase.RECORDING)) return
        stopRecording.interrupt()
        mutableState.value = current.copy(
            phase = RecordingPhase.IDLE, recordedAt = null, startedAtElapsedMs = null,
            recoveryChecked = false,
            errorMessage = "录音服务已中断，请检查待恢复录音；未正常结束的音频可能无法恢复。",
        )
    }

    suspend fun refreshPendingRecordings() {
        if (!operation.tryLock()) return
        try {
            if (state.value.hasRecordingWork || state.value.phase == RecordingPhase.RECOVERING) return
            mutableState.update { it.copy(checkingRecovery = true) }
            try {
                val pending = getPendingRecordings.scan()
                mutableState.update { it.withRecovery(pending).copy(errorMessage = null) }
            } catch (cancelled: CancellationException) {
                mutableState.update { it.copy(checkingRecovery = false, recoveryChecked = false) }
                throw cancelled
            } catch (failure: Exception) {
                mutableState.update {
                    it.copy(checkingRecovery = false, recoveryChecked = false, errorMessage = failure.message ?: "检查待恢复录音失败。")
                }
            }
        } finally {
            operation.unlock()
        }
    }

    suspend fun retryPendingRecording() {
        if (!operation.tryLock()) return
        try {
            val current = state.value
            val id = current.pendingRecoveryId ?: return
            if (current.phase != RecordingPhase.IDLE || current.checkingRecovery) return
            mutableState.update { it.copy(phase = RecordingPhase.RECOVERING, errorMessage = null) }
            try {
                retryRecording(id)
                // The old queue head is no longer valid, even if re-reading the directory fails.
                mutableState.update { it.copy(pendingRecoveryId = null, pendingRecoveryCount = 0, recoveryChecked = false) }
                val pending = try {
                    getPendingRecordings.scan()
                } finally {
                    publishSaved(id)
                }
                mutableState.update { it.withRecovery(pending) }
            } catch (cancelled: CancellationException) {
                mutableState.update { it.copy(phase = RecordingPhase.IDLE) }
                throw cancelled
            } catch (failure: Exception) {
                mutableState.update {
                    it.copy(
                        phase = RecordingPhase.IDLE,
                        errorMessage = failure.message ?: "恢复保存失败，请重试。",
                    )
                }
            }
        } finally {
            operation.unlock()
        }
    }

    fun consumeSavedEvent(eventId: Int): Boolean {
        while (true) {
            val current = state.value
            if (eventId == 0 || current.saveCompletedEventId != eventId) return false
            if (mutableState.compareAndSet(current, current.copy(saveCompletedEventId = 0))) return true
        }
    }

    suspend fun retainInterruptedRecording() {
        if (!operation.tryLock()) return
        try {
            val current = state.value
            val id = current.pendingRecoveryId ?: return
            if (current.phase != RecordingPhase.IDLE || current.isBusy || current.pendingRecoveryCanSave) return
            mutableState.update { it.copy(phase = RecordingPhase.RECOVERING, errorMessage = null) }
            try {
                retryRecording.retainInterrupted(id)
                mutableState.update { it.copy(pendingRecoveryId = null, pendingRecoveryCount = 0, recoveryChecked = false) }
                val remaining = getPendingRecordings.scan()
                mutableState.update { it.withRecovery(remaining).copy(phase = RecordingPhase.IDLE) }
            } catch (failure: Exception) {
                mutableState.update { it.copy(phase = RecordingPhase.IDLE, errorMessage = "未能移出待恢复列表，请重新检查。") }
                if (failure is CancellationException) throw failure
            }
        } finally {
            operation.unlock()
        }
    }

    fun elapsedDurationMs(): Long = state.value.startedAtElapsedMs?.let {
        (elapsedRealtime() - it).coerceAtLeast(0L)
    } ?: 0L

    suspend fun readPeakAmplitude(): Int? =
        if (state.value.phase == RecordingPhase.RECORDING) startRecording.readPeakAmplitude() else null

    private fun RecordingSessionState.withRecovery(scan: RecoveryScan) = copy(
        checkingRecovery = false,
        recoveryChecked = true,
        pendingRecoveryId = scan.recordings.firstOrNull()?.dreamEntryId,
        pendingRecoveryCount = scan.recordings.size,
        pendingRecoveryCanSave = scan.recordings.firstOrNull()?.finalized ?: true,
        unreadableRecoveryCount = scan.unreadableCount,
    )

    private fun publishSaved(entryId: String) {
        saveSequence += 1
        mutableState.update {
            it.copy(
                phase = RecordingPhase.IDLE, recordedAt = null, startedAtElapsedMs = null,
                savedDreamEntryId = entryId, saveCompletedEventId = saveSequence,
                errorMessage = null,
            )
        }
    }

    private suspend fun publishStopFailure(message: String) {
        mutableState.update {
            it.copy(phase = RecordingPhase.IDLE, recordedAt = null, startedAtElapsedMs = null, errorMessage = message, recoveryChecked = false)
        }
        try {
            val pending = getPendingRecordings.scan()
            mutableState.update { it.withRecovery(pending) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutableState.update { it.copy(recoveryChecked = false, errorMessage = "$message 请重新检查待恢复录音。") }
        }
    }
}
