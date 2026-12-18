package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.recorder.AudioRecorder
import com.dreamquick.core.domain.recorder.RecordingRecoveryStore
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.audio.PendingRecordingRecovery
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest

class StopRecordingUseCaseTest {
    @Test
    fun `scheduler failure does not suppress saved confirmation or leave a recovery ticket`() = runTest {
        val audio = File.createTempFile("dreamquick-hook-", ".m4a").apply { writeText("audio") }
        val repository = SavingDreamRepository()
        val recovery = FakeRecordingRecoveryStore()
        var notified: String? = null
        val stop = StopRecordingUseCase(repository, FakeAudioRecorder(audio), recovery, onSaved = {
            assertEquals(1, repository.saveCount)
            notified = it
            error("Simulated scheduler outage")
        })
        assertEquals(stop(42L), notified)
        assertTrue(recovery.pending.isEmpty())
        assertTrue(audio.exists())
        audio.delete()
    }

    @Test
    fun `keeps completed recording when saving metadata fails`() = runTest {
        val audioFile = File.createTempFile("dreamquick-unsaved-", ".m4a").apply {
            writeText("audio")
        }
        val recoveryStore = FakeRecordingRecoveryStore()
        val useCase = StopRecordingUseCase(
            dreamRepository = FailingDreamRepository(),
            audioRecorder = FakeAudioRecorder(audioFile),
            recoveryStore = recoveryStore,
        )

        val failure = assertFailsWith<RecordingRecoveryPendingException> {
            useCase(recordedAt = 1_700_000_000_000L)
        }

        assertTrue(audioFile.exists())
        val pending = recoveryStore.pending.single()
        assertEquals(pending.dreamEntryId, failure.dreamEntryId)
        assertTrue(pending.dreamEntryId.isNotBlank())
        assertEquals(audioFile.absolutePath, pending.audioAsset.localUri)
        assertEquals(1_700_000_000_000L, pending.recordedAt)
        audioFile.delete()
    }

    @Test
    fun `keeps newly recorded file when saving metadata succeeds`() = runTest {
        val audioFile = File.createTempFile("dreamquick-saved-", ".m4a").apply {
            writeText("audio")
        }
        val recoveryStore = FakeRecordingRecoveryStore()
        val useCase = StopRecordingUseCase(
            dreamRepository = SavingDreamRepository(),
            audioRecorder = FakeAudioRecorder(audioFile),
            recoveryStore = recoveryStore,
        )

        val dreamEntryId = useCase(recordedAt = 1_700_000_000_000L)

        assertTrue(dreamEntryId.isNotBlank())
        assertTrue(audioFile.exists())
        assertTrue(recoveryStore.pending.isEmpty())
        audioFile.delete()
    }

    @Test
    fun `rethrows cancellation and keeps completed recording recovery`() = runTest {
        val audioFile = File.createTempFile("dreamquick-cancelled-save-", ".m4a").apply {
            writeText("audio")
        }
        val recoveryStore = FakeRecordingRecoveryStore()
        val useCase = StopRecordingUseCase(
            dreamRepository = CancellingDreamRepository(),
            audioRecorder = FakeAudioRecorder(audioFile),
            recoveryStore = recoveryStore,
        )

        assertFailsWith<CancellationException> {
            useCase(recordedAt = 1_700_000_000_000L)
        }

        assertTrue(audioFile.exists())
        assertEquals(1, recoveryStore.pending.size)
        audioFile.delete()
    }

    @Test
    fun `cancel and discard does not stop or save recording`() {
        val audioFile = File.createTempFile("dreamquick-discard-", ".m4a")
        val recorder = FakeAudioRecorder(audioFile)
        val repository = SavingDreamRepository()
        val useCase = StopRecordingUseCase(
            dreamRepository = repository,
            audioRecorder = recorder,
            recoveryStore = FakeRecordingRecoveryStore(),
        )

        useCase.cancelAndDiscard()

        assertEquals(1, recorder.cancelCount)
        assertEquals(0, recorder.stopCount)
        assertEquals(0, repository.saveCount)
        audioFile.delete()
    }
}

private class FakeRecordingRecoveryStore : RecordingRecoveryStore {
    val pending = mutableListOf<PendingRecordingRecovery>()

    override fun save(recovery: PendingRecordingRecovery) {
        pending.removeAll { it.dreamEntryId == recovery.dreamEntryId }
        pending += recovery
    }

    override fun get(dreamEntryId: String): PendingRecordingRecovery? {
        return pending.firstOrNull { it.dreamEntryId == dreamEntryId }
    }

    override fun getAll(): List<PendingRecordingRecovery> = pending.toList()

    override fun remove(dreamEntryId: String) {
        pending.removeAll { it.dreamEntryId == dreamEntryId }
    }
    override fun archive(dreamEntryId: String) = remove(dreamEntryId)
}

private class FakeAudioRecorder(
    private val audioFile: File,
) : AudioRecorder {
    var cancelCount = 0
    var stopCount = 0

    override suspend fun start() = 1_700_000_000_000L
    override fun interrupt() = Unit

    override fun cancel() {
        cancelCount += 1
    }

    override suspend fun stop(): DreamAudioAsset {
        stopCount += 1
        return DreamAudioAsset(
            id = "audio-1",
            dreamEntryId = "dream-1",
            localUri = audioFile.absolutePath,
            fileFormat = "m4a",
            durationMs = 1_000L,
            fileSizeBytes = audioFile.length(),
            createdAt = 1_700_000_000_000L,
        )
    }
}

private class FailingDreamRepository : NoOpDreamRepository() {
    override suspend fun saveRecordedDream(
        entry: DreamEntry,
        audioAsset: DreamAudioAsset,
    ) {
        error("database write failed")
    }
}

private class CancellingDreamRepository : NoOpDreamRepository() {
    override suspend fun saveRecordedDream(
        entry: DreamEntry,
        audioAsset: DreamAudioAsset,
    ) {
        throw CancellationException("save cancelled")
    }
}

private class SavingDreamRepository : NoOpDreamRepository() {
    var saveCount = 0

    override suspend fun saveRecordedDream(
        entry: DreamEntry,
        audioAsset: DreamAudioAsset,
    ) {
        saveCount += 1
    }
}

private open class NoOpDreamRepository : DreamRepository {
    override suspend fun saveRecordedDream(
        entry: DreamEntry,
        audioAsset: DreamAudioAsset,
    ) = Unit

    override suspend fun getById(id: String): DreamEntry? = null

    override suspend fun getRecent(limit: Int): List<DreamEntrySummary> = emptyList()

    override suspend fun deleteDream(dreamEntryId: String) = Unit

    override suspend fun updateTitleFinal(
        dreamEntryId: String,
        titleFinal: String?,
    ) = Unit

    override suspend fun updateProcessingState(
        dreamEntryId: String,
        processingStatus: ProcessingStatus,
    ) = Unit

    override suspend fun setTranscriptVersion(
        dreamEntryId: String,
        version: Int,
    ) = Unit

    override suspend fun updateAiSnapshot(
        dreamEntryId: String,
        titleAi: String?,
        summaryAi: String?,
        aiResultVersion: Int,
    ) = Unit

    override suspend fun updateFinalReview(
        dreamEntryId: String,
        titleFinal: String?,
        summaryFinal: String?,
        confirmedTags: List<AiCandidateTag>,
        reviewStatus: ReviewStatus,
    ) = Unit

    override suspend fun updateReviewStatus(
        dreamEntryId: String,
        reviewStatus: ReviewStatus,
    ) = Unit
}
