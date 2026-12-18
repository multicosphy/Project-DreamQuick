package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.recorder.RecordingRecoveryStore
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.audio.PendingRecordingRecovery
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.DreamSourceType
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

class RetryPendingRecordingUseCaseTest {
    @Test fun `unsealed audio cannot be saved and can be retained without a dream entry`() = runTest {
        val recovery = pendingRecovery().copy(finalized = false)
        val store = RetryRecoveryStore(recovery)
        val repository = RetryDreamRepository()
        val useCase = RetryPendingRecordingUseCase(repository, store)
        val failure = assertFailsWith<IllegalStateException> { useCase(recovery.dreamEntryId) }
        assertEquals(true, failure.message!!.contains("不能作为完整录音保存"))
        assertEquals(0, repository.saveCount)
        assertEquals(recovery, store.get(recovery.dreamEntryId))
        useCase.retainInterrupted(recovery.dreamEntryId)
        assertEquals(recovery.dreamEntryId, store.archivedId)
        assertNull(store.get(recovery.dreamEntryId))
    }

    @Test fun `completed audio cannot be skipped as interrupted`() = runTest {
        val recovery = pendingRecovery()
        val store = RetryRecoveryStore(recovery)
        assertFailsWith<IllegalStateException> {
            RetryPendingRecordingUseCase(RetryDreamRepository(), store).retainInterrupted(recovery.dreamEntryId)
        }
        assertEquals(recovery, store.get(recovery.dreamEntryId))
    }

    @Test
    fun `retry saves deterministic pending record and clears recovery`() = runTest {
        val recovery = pendingRecovery()
        val store = RetryRecoveryStore(recovery)
        val repository = RetryDreamRepository()
        val useCase = RetryPendingRecordingUseCase(repository, store)

        val result = useCase(recovery.dreamEntryId)

        assertEquals(recovery.dreamEntryId, result)
        assertEquals(recovery.dreamEntryId, repository.savedEntry?.id)
        assertEquals(recovery.audioAsset, repository.savedAsset)
        assertNull(store.get(recovery.dreamEntryId))
    }

    @Test
    fun `retry clears stale recovery without duplicate insert when dream already exists`() = runTest {
        val recovery = pendingRecovery()
        val store = RetryRecoveryStore(recovery)
        val repository = RetryDreamRepository(existing = recovery.toDreamEntry())
        val useCase = RetryPendingRecordingUseCase(repository, store)

        useCase(recovery.dreamEntryId)

        assertEquals(0, repository.saveCount)
        assertNull(store.get(recovery.dreamEntryId))
    }
}

private fun pendingRecovery(): PendingRecordingRecovery {
    return PendingRecordingRecovery(
        dreamEntryId = "dream-1",
        recordedAt = 1_700_000_000_000L,
        createdAt = 1_700_000_001_000L,
        sourceType = DreamSourceType.MANUAL,
        audioAsset = DreamAudioAsset(
            id = "audio-1",
            dreamEntryId = "dream-1",
            localUri = "recordings/audio-1.m4a",
            fileFormat = "m4a",
            durationMs = 1_000L,
            fileSizeBytes = 100L,
            createdAt = 1_700_000_001_000L,
        ),
    )
}

private class RetryRecoveryStore(
    recovery: PendingRecordingRecovery,
) : RecordingRecoveryStore {
    private val pending = mutableMapOf(recovery.dreamEntryId to recovery)
    var archivedId: String? = null
    override fun archive(dreamEntryId: String) { archivedId = dreamEntryId; remove(dreamEntryId) }

    override fun save(recovery: PendingRecordingRecovery) {
        pending[recovery.dreamEntryId] = recovery
    }

    override fun get(dreamEntryId: String): PendingRecordingRecovery? = pending[dreamEntryId]

    override fun getAll(): List<PendingRecordingRecovery> = pending.values.toList()

    override fun remove(dreamEntryId: String) {
        pending.remove(dreamEntryId)
    }
}

private class RetryDreamRepository(
    private val existing: DreamEntry? = null,
) : DreamRepository {
    var saveCount = 0
    var savedEntry: DreamEntry? = null
    var savedAsset: DreamAudioAsset? = null

    override suspend fun saveRecordedDream(entry: DreamEntry, audioAsset: DreamAudioAsset) {
        saveCount += 1
        savedEntry = entry
        savedAsset = audioAsset
    }

    override suspend fun getById(id: String): DreamEntry? = existing
    override suspend fun getRecent(limit: Int): List<DreamEntrySummary> = emptyList()
    override suspend fun deleteDream(dreamEntryId: String) = Unit
    override suspend fun updateTitleFinal(dreamEntryId: String, titleFinal: String?) = Unit
    override suspend fun updateProcessingState(dreamEntryId: String, processingStatus: ProcessingStatus) = Unit
    override suspend fun setTranscriptVersion(dreamEntryId: String, version: Int) = Unit
    override suspend fun updateAiSnapshot(dreamEntryId: String, titleAi: String?, summaryAi: String?, aiResultVersion: Int) = Unit
    override suspend fun updateFinalReview(
        dreamEntryId: String,
        titleFinal: String?,
        summaryFinal: String?,
        confirmedTags: List<AiCandidateTag>,
        reviewStatus: ReviewStatus,
    ) = Unit
    override suspend fun updateReviewStatus(dreamEntryId: String, reviewStatus: ReviewStatus) = Unit
}
