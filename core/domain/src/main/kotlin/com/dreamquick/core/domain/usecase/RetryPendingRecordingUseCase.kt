package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.recorder.RecordingRecoveryStore
import com.dreamquick.core.domain.repository.DreamRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import com.dreamquick.core.model.audio.PendingRecordingRecovery

class RetryPendingRecordingUseCase(
    private val dreamRepository: DreamRepository,
    private val recoveryStore: RecordingRecoveryStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onSaved: suspend (String) -> Unit = {},
) {
    suspend operator fun invoke(dreamEntryId: String): String {
        val recovery = withContext(ioDispatcher) {
            recoveryStore.get(dreamEntryId)
        } ?: error("No pending recording recovery for $dreamEntryId.")

        val alreadySaved = dreamRepository.getById(dreamEntryId) != null
        check(alreadySaved || recovery.finalized) {
            "这段录音未正常结束、缺失或无法读取，不能作为完整录音保存。请重新检查；不会自动删除现有文件。"
        }

        try {
            if (!alreadySaved) {
                // Persist inspected metadata before attempting the database transaction.
                withContext(ioDispatcher) { recoveryStore.save(recovery) }
                dreamRepository.saveRecordedDream(
                    entry = recovery.toDreamEntry(),
                    audioAsset = recovery.audioAsset,
                )
            }
        } catch (cancellationException: CancellationException) {
            throw cancellationException
        } catch (indexFailure: com.dreamquick.core.domain.recorder.RecordingRecoveryIndexWriteException) {
            throw indexFailure
        } catch (throwable: Throwable) {
            throw RecordingRecoveryPendingException(
                dreamEntryId = dreamEntryId,
                cause = throwable,
            )
        }

        try {
            withContext(NonCancellable + ioDispatcher) {
                notifySaved(dreamEntryId, onSaved)
                recoveryStore.remove(dreamEntryId)
            }
        } catch (throwable: Throwable) {
            throw RecordingRecoveryPendingException(
                dreamEntryId = dreamEntryId,
                cause = throwable,
            )
        }
        return dreamEntryId
    }

    suspend fun retainInterrupted(dreamEntryId: String) = withContext(ioDispatcher) {
        val recovery = recoveryStore.get(dreamEntryId) ?: return@withContext
        check(!recovery.finalized) { "录音可以恢复，请先恢复并保存。" }
        recoveryStore.archive(dreamEntryId)
    }
}

class GetPendingRecordingsUseCase(
    private val recoveryStore: RecordingRecoveryStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend operator fun invoke(): List<PendingRecordingRecovery> {
        return withContext(ioDispatcher) {
            recoveryStore.getAll().sortedByDescending(PendingRecordingRecovery::createdAt)
        }
    }

    suspend fun scan() = withContext(ioDispatcher) {
        val scan = recoveryStore.scan()
        scan.copy(recordings = scan.recordings.sortedByDescending(PendingRecordingRecovery::createdAt))
    }
}
