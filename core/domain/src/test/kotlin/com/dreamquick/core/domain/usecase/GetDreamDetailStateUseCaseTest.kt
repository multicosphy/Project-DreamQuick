package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.repository.AudioRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.ProcessingJobRepository
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.DreamSourceType
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import com.dreamquick.core.model.processing.ProcessingJobData
import com.dreamquick.core.model.processing.ProcessingJobStatus
import com.dreamquick.core.model.processing.ProcessingJobType
import com.dreamquick.core.model.transcript.TranscriptData
import com.dreamquick.core.model.transcript.TranscriptStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class GetDreamDetailStateUseCaseTest {
    @Test
    fun returnsAggregatedDreamDetailStateForExistingEntry() = runTest {
        val dreamEntry = detailDreamEntry("dream-1")
        val audioAsset = detailAudioAsset("dream-1")
        val transcript = detailTranscript("dream-1")
        val job = detailProcessingJob("dream-1")
        val useCase = GetDreamDetailStateUseCase(
            dreamRepository = DetailStateDreamRepository(dreamEntry),
            audioRepository = DetailStateAudioRepository(audioAsset, audioExists = true),
            transcriptRepository = DetailStateTranscriptRepository(transcript),
            processingJobRepository = DetailStateProcessingJobRepository(job),
        )

        val state = useCase("dream-1")

        assertSame(dreamEntry, state.dreamEntry)
        assertSame(audioAsset, state.mainAudioAsset)
        assertTrue(state.audioFileExists)
        assertSame(transcript, state.latestTranscript)
        assertSame(job, state.latestProcessingJob)
    }

    @Test
    fun missingEntryReturnsEmptyStateWithoutReadingDependentData() = runTest {
        val audioRepository = DetailStateAudioRepository(detailAudioAsset("dream-1"), audioExists = true)
        val transcriptRepository = DetailStateTranscriptRepository(detailTranscript("dream-1"))
        val processingJobRepository = DetailStateProcessingJobRepository(detailProcessingJob("dream-1"))
        val useCase = GetDreamDetailStateUseCase(
            dreamRepository = DetailStateDreamRepository(null),
            audioRepository = audioRepository,
            transcriptRepository = transcriptRepository,
            processingJobRepository = processingJobRepository,
        )

        val state = useCase("dream-1")

        assertNull(state.dreamEntry)
        assertNull(state.mainAudioAsset)
        assertFalse(state.audioFileExists)
        assertNull(state.latestTranscript)
        assertNull(state.latestProcessingJob)
        assertEquals(0, audioRepository.mainAudioReads)
        assertEquals(0, transcriptRepository.latestReads)
        assertEquals(0, processingJobRepository.latestReads)
    }
}

private class DetailStateDreamRepository(
    private val dreamEntry: DreamEntry?,
) : DreamRepository {
    override suspend fun saveRecordedDream(entry: DreamEntry, audioAsset: DreamAudioAsset) = detailStateUnused()
    override suspend fun getById(id: String): DreamEntry? = dreamEntry
    override suspend fun getRecent(limit: Int): List<DreamEntrySummary> = detailStateUnused()
    override suspend fun deleteDream(dreamEntryId: String) = detailStateUnused()
    override suspend fun updateTitleFinal(dreamEntryId: String, titleFinal: String?) = detailStateUnused()
    override suspend fun updateProcessingState(dreamEntryId: String, processingStatus: ProcessingStatus) = detailStateUnused()
    override suspend fun setTranscriptVersion(dreamEntryId: String, version: Int) = detailStateUnused()

    override suspend fun updateAiSnapshot(
        dreamEntryId: String,
        titleAi: String?,
        summaryAi: String?,
        aiResultVersion: Int,
    ) = detailStateUnused()

    override suspend fun updateFinalReview(
        dreamEntryId: String,
        titleFinal: String?,
        summaryFinal: String?,
        confirmedTags: List<AiCandidateTag>,
        reviewStatus: ReviewStatus,
    ) = detailStateUnused()

    override suspend fun updateReviewStatus(dreamEntryId: String, reviewStatus: ReviewStatus) = detailStateUnused()
}

private class DetailStateAudioRepository(
    private val audioAsset: DreamAudioAsset?,
    private val audioExists: Boolean,
) : AudioRepository {
    var mainAudioReads = 0

    override suspend fun saveMainAudio(asset: DreamAudioAsset) = detailStateUnused()

    override suspend fun getMainAudio(dreamEntryId: String): DreamAudioAsset? {
        mainAudioReads += 1
        return audioAsset
    }

    override suspend fun verifyAudioExists(dreamEntryId: String): Boolean = audioExists
}

private class DetailStateTranscriptRepository(
    private val transcript: TranscriptData?,
) : TranscriptRepository {
    var latestReads = 0

    override suspend fun saveTranscript(dreamEntryId: String, transcriptData: TranscriptData) = detailStateUnused()
    override suspend fun updateEditedText(transcriptId: String, editedText: String?) = detailStateUnused()

    override suspend fun getLatest(dreamEntryId: String): TranscriptData? {
        latestReads += 1
        return transcript
    }

    override suspend fun getVersion(dreamEntryId: String, version: Int): TranscriptData? = detailStateUnused()
    override suspend fun listVersions(dreamEntryId: String): List<TranscriptData> = detailStateUnused()
    override suspend fun getNextVersion(dreamEntryId: String): Int = detailStateUnused()
}

private class DetailStateProcessingJobRepository(
    private val job: ProcessingJobData?,
) : ProcessingJobRepository {
    var latestReads = 0

    override suspend fun enqueue(
        dreamEntryId: String,
        jobType: ProcessingJobType,
    ): ProcessingJobData = detailStateUnused()

    override suspend fun markRunning(jobId: String) = detailStateUnused()
    override suspend fun markSuccess(jobId: String) = detailStateUnused()
    override suspend fun markFailed(jobId: String, errorCode: String?, errorMessage: String?) = detailStateUnused()

    override suspend fun getLatestJob(
        dreamEntryId: String,
        jobType: ProcessingJobType,
    ): ProcessingJobData? {
        latestReads += 1
        assertEquals(ProcessingJobType.TRANSCRIBE, jobType)
        return job
    }

    override suspend fun listPendingJobs(jobType: ProcessingJobType): List<ProcessingJobData> = detailStateUnused()
}

private fun detailDreamEntry(id: String): DreamEntry = DreamEntry(
    id = id,
    createdAt = 1L,
    recordedAt = 1L,
    updatedAt = 1L,
    sourceType = DreamSourceType.MANUAL,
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

private fun detailAudioAsset(dreamEntryId: String): DreamAudioAsset = DreamAudioAsset(
    id = "audio-1",
    dreamEntryId = dreamEntryId,
    localUri = "file:///tmp/audio.m4a",
    fileFormat = "m4a",
    durationMs = 1_000L,
    fileSizeBytes = 100L,
    createdAt = 1L,
)

private fun detailTranscript(dreamEntryId: String): TranscriptData = TranscriptData(
    id = "transcript-1",
    dreamEntryId = dreamEntryId,
    version = 1,
    transcriptText = "raw",
    transcriptTextNormalized = "normalized",
    transcriptTextEdited = null,
    languageCode = "zh-CN",
    engineType = "local",
    engineName = "fake",
    confidenceAvg = 0.9f,
    status = TranscriptStatus.SUCCESS,
    errorCode = null,
    createdAt = 1L,
)

private fun detailProcessingJob(dreamEntryId: String): ProcessingJobData = ProcessingJobData(
    id = "job-1",
    dreamEntryId = dreamEntryId,
    jobType = ProcessingJobType.TRANSCRIBE,
    status = ProcessingJobStatus.SUCCESS,
    attemptCount = 1,
    errorCode = null,
    errorMessage = null,
    scheduledAt = 1L,
    startedAt = 2L,
    finishedAt = 3L,
)

private fun detailStateUnused(): Nothing = error("Unused in this test.")
