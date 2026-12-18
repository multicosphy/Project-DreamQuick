package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.recorder.AudioRecorder
import com.dreamquick.core.domain.recorder.RecordingRecoveryStore
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.model.audio.PendingRecordingRecovery
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import com.dreamquick.core.model.dream.DreamSourceType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class StopRecordingUseCase(
    private val dreamRepository: DreamRepository,
    private val audioRecorder: AudioRecorder,
    private val recoveryStore: RecordingRecoveryStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onSaved: suspend (String) -> Unit = {},
) {
    suspend operator fun invoke(
        recordedAt: Long,
        sourceType: DreamSourceType = DreamSourceType.MANUAL,
    ): String {
        val recovery = withContext(NonCancellable + ioDispatcher) {
            val asset = audioRecorder.stop()
            PendingRecordingRecovery(
                dreamEntryId = asset.dreamEntryId,
                recordedAt = recordedAt,
                createdAt = asset.createdAt,
                sourceType = sourceType,
                audioAsset = asset,
            ).also(recoveryStore::save)
        }

        currentCoroutineContext().ensureActive()
        saveRecovery(recovery)
        return recovery.dreamEntryId
    }

    fun cancelAndDiscard() {
        audioRecorder.cancel()
    }

    fun interrupt() = audioRecorder.interrupt()

    private suspend fun saveRecovery(recovery: PendingRecordingRecovery) {
        try {
            dreamRepository.saveRecordedDream(
                entry = recovery.toDreamEntry(),
                audioAsset = recovery.audioAsset,
            )
        } catch (cancellationException: CancellationException) {
            throw cancellationException
        } catch (throwable: Throwable) {
            throw RecordingRecoveryPendingException(
                dreamEntryId = recovery.dreamEntryId,
                cause = throwable,
            )
        }

        try {
            withContext(NonCancellable + ioDispatcher) {
                notifySaved(recovery.dreamEntryId, onSaved)
                recoveryStore.remove(recovery.dreamEntryId)
            }
        } catch (throwable: Throwable) {
            throw RecordingRecoveryPendingException(
                dreamEntryId = recovery.dreamEntryId,
                cause = throwable,
            )
        }
    }
}

/** Scheduling happens after the audio transaction. Its failure never turns a saved dream into
 * a failed recording, and no private path or transcript is written to the diagnostic log. */
internal suspend fun notifySaved(id: String, onSaved: suspend (String) -> Unit) {
    try {
        onSaved(id)
    } catch (failure: Exception) {
        System.err.println("Transcription scheduling failed: ${failure.javaClass.simpleName}")
    }
}

class RecordingRecoveryPendingException(
    val dreamEntryId: String,
    cause: Throwable,
) : IllegalStateException("录音已安全保留，可稍后重试保存。", cause)

internal fun PendingRecordingRecovery.toDreamEntry(): DreamEntry {
    return DreamEntry(
        id = dreamEntryId,
        createdAt = createdAt,
        recordedAt = recordedAt,
        updatedAt = createdAt,
        sourceType = sourceType,
        titleFinal = null,
        titleAi = null,
        summaryFinal = null,
        summaryAi = null,
        reviewStatus = ReviewStatus.UNREVIEWED,
        aiResultVersion = 0,
        confirmedTags = emptyList(),
        processingStatus = ProcessingStatus.PENDING,
        transcriptVersion = 0,
        deletedAt = null,
    )
}
