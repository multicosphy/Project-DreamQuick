package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.asr.AsrAvailabilityProvider
import com.dreamquick.core.domain.asr.AsrEngine
import com.dreamquick.core.domain.asr.AsrResult
import com.dreamquick.core.domain.repository.AudioRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.LexiconRepository
import com.dreamquick.core.domain.repository.TranscriptionWorkflowRepository
import com.dreamquick.core.domain.transcript.LexiconCorrector
import com.dreamquick.core.domain.transcript.TextPostProcessor
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.asr.AsrAvailabilityStatus
import com.dreamquick.core.model.asr.AsrFailureReason
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.DreamSourceType
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import com.dreamquick.core.model.lexicon.CorrectedTextResult
import com.dreamquick.core.model.lexicon.UserLexiconItem
import com.dreamquick.core.model.processing.ProcessingJobData
import com.dreamquick.core.model.processing.ProcessingJobStatus
import com.dreamquick.core.model.processing.ProcessingJobType
import com.dreamquick.core.model.transcript.TranscriptData
import com.dreamquick.core.model.transcript.TranscriptStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TranscribeDreamUseCaseTest {
    @Test
    fun successfulTranscriptionCompletesTranscriptThroughWorkflowRepository() = runTest {
        val workflowRepository = FakeTranscriptionWorkflowRepository(nextVersion = 3)
        val useCase = newUseCase(
            workflowRepository = workflowRepository,
            asrResult = successfulAsrResult("raw dream text"),
        )

        useCase("dream-1")

        assertEquals("dream-1", workflowRepository.startedDreamEntryId)
        assertEquals("job-1", workflowRepository.completedJobId)
        assertEquals(0, workflowRepository.completedTranscriptDraft?.version)
        assertEquals("raw dream text", workflowRepository.completedTranscriptDraft?.transcriptText)
        assertEquals("raw dream text", workflowRepository.completedTranscriptDraft?.transcriptTextNormalized)
        assertNull(workflowRepository.failedJobId)
    }

    @Test
    fun failedTranscriptionMarksWorkflowFailedWithoutSavingTranscript() = runTest {
        val workflowRepository = FakeTranscriptionWorkflowRepository(nextVersion = 3)
        val useCase = newUseCase(
            workflowRepository = workflowRepository,
            asrResult = failedAsrResult(AsrFailureReason.AudioDecodeFailed),
        )

        useCase("dream-1")

        assertEquals("dream-1", workflowRepository.failedDreamEntryId)
        assertEquals("job-1", workflowRepository.failedJobId)
        assertEquals("AudioDecodeFailed", workflowRepository.failedErrorCode)
        assertNull(workflowRepository.completedTranscriptDraft)
    }

    private fun newUseCase(
        workflowRepository: FakeTranscriptionWorkflowRepository,
        asrResult: AsrResult,
    ): TranscribeDreamUseCase {
        return TranscribeDreamUseCase(
            dreamRepository = FakeDreamRepository(),
            audioRepository = FakeAudioRepository(),
            transcriptionWorkflowRepository = workflowRepository,
            asrAvailabilityProvider = FakeAsrAvailabilityProvider(),
            asrEngine = FakeAsrEngine(asrResult),
            textPostProcessor = NoOpTextPostProcessor(),
            applyLexiconCorrectionUseCase = ApplyLexiconCorrectionUseCase(
                lexiconRepository = EmptyLexiconRepository(),
                lexiconCorrector = NoOpLexiconCorrector(),
            ),
        )
    }
}

private class FakeTranscriptionWorkflowRepository(
    private val nextVersion: Int,
) : TranscriptionWorkflowRepository {
    var startedDreamEntryId: String? = null
    var completedJobId: String? = null
    var completedTranscriptDraft: TranscriptData? = null
    var failedDreamEntryId: String? = null
    var failedJobId: String? = null
    var failedErrorCode: String? = null

    override suspend fun startTranscription(dreamEntryId: String): ProcessingJobData {
        startedDreamEntryId = dreamEntryId
        return ProcessingJobData(
            id = "job-1",
            dreamEntryId = dreamEntryId,
            jobType = ProcessingJobType.TRANSCRIBE,
            status = ProcessingJobStatus.RUNNING,
            attemptCount = 1,
            errorCode = null,
            errorMessage = null,
            scheduledAt = 1L,
            startedAt = 2L,
            finishedAt = null,
        )
    }

    override suspend fun markTranscriptionSucceeded(
        jobId: String,
        transcriptData: TranscriptData,
    ): TranscriptData {
        completedJobId = jobId
        completedTranscriptDraft = transcriptData
        return transcriptData.copy(version = nextVersion)
    }

    override suspend fun markTranscriptionFailed(
        dreamEntryId: String,
        jobId: String,
        errorCode: String?,
        errorMessage: String?,
    ) {
        failedDreamEntryId = dreamEntryId
        failedJobId = jobId
        failedErrorCode = errorCode
    }
}

private class FakeDreamRepository : DreamRepository {
    override suspend fun saveRecordedDream(entry: DreamEntry, audioAsset: DreamAudioAsset) = unused()

    override suspend fun getById(id: String): DreamEntry = DreamEntry(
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

    override suspend fun getRecent(limit: Int): List<DreamEntrySummary> = unused()
    override suspend fun deleteDream(dreamEntryId: String) = unused()
    override suspend fun updateTitleFinal(dreamEntryId: String, titleFinal: String?) = unused()
    override suspend fun updateProcessingState(dreamEntryId: String, processingStatus: ProcessingStatus) = unused()
    override suspend fun setTranscriptVersion(dreamEntryId: String, version: Int) = unused()
    override suspend fun updateAiSnapshot(
        dreamEntryId: String,
        titleAi: String?,
        summaryAi: String?,
        aiResultVersion: Int,
    ) = unused()

    override suspend fun updateFinalReview(
        dreamEntryId: String,
        titleFinal: String?,
        summaryFinal: String?,
        confirmedTags: List<AiCandidateTag>,
        reviewStatus: ReviewStatus,
    ) = unused()

    override suspend fun updateReviewStatus(dreamEntryId: String, reviewStatus: ReviewStatus) = unused()
}

private class FakeAudioRepository : AudioRepository {
    override suspend fun saveMainAudio(asset: DreamAudioAsset) = unused()

    override suspend fun getMainAudio(dreamEntryId: String): DreamAudioAsset = DreamAudioAsset(
        id = "audio-1",
        dreamEntryId = dreamEntryId,
        localUri = "file:///tmp/audio.m4a",
        fileFormat = "m4a",
        durationMs = 1_000L,
        fileSizeBytes = 100L,
        createdAt = 1L,
    )

    override suspend fun verifyAudioExists(dreamEntryId: String): Boolean = true
}

private class FakeAsrAvailabilityProvider : AsrAvailabilityProvider {
    override suspend fun getAvailabilityStatus(): AsrAvailabilityStatus = AsrAvailabilityStatus.Ready
}

private class FakeAsrEngine(
    private val result: AsrResult,
) : AsrEngine {
    override suspend fun transcribe(
        localUri: String,
        fileFormat: String,
        preferredLanguage: String?,
    ): AsrResult = result
}

private class NoOpTextPostProcessor : TextPostProcessor {
    override fun process(rawText: String): String = rawText
}

private class EmptyLexiconRepository : LexiconRepository {
    override suspend fun add(item: UserLexiconItem) = unused()
    override suspend fun update(item: UserLexiconItem) = unused()
    override suspend fun delete(id: String) = unused()
    override suspend fun getById(id: String): UserLexiconItem? = null
    override suspend fun listAll(): List<UserLexiconItem> = emptyList()
    override suspend fun listEnabled(): List<UserLexiconItem> = emptyList()
    override suspend fun search(query: String): List<UserLexiconItem> = emptyList()
}

private class NoOpLexiconCorrector : LexiconCorrector {
    override fun correct(
        rawText: String,
        lexicon: List<UserLexiconItem>,
    ): CorrectedTextResult = CorrectedTextResult(correctedText = rawText)
}

private fun successfulAsrResult(text: String): AsrResult = AsrResult(
    text = text,
    normalizedText = text,
    languageCode = "zh-CN",
    confidenceAvg = 0.9f,
    engineType = "local",
    engineName = "fake-asr",
    status = TranscriptStatus.SUCCESS,
    errorCode = null,
    failureReason = null,
)

private fun failedAsrResult(reason: AsrFailureReason): AsrResult = AsrResult(
    text = "",
    normalizedText = "",
    languageCode = "zh-CN",
    confidenceAvg = null,
    engineType = "local",
    engineName = "fake-asr",
    status = TranscriptStatus.FAILED,
    errorCode = reason.name,
    failureReason = reason,
)

private fun unused(): Nothing = error("Unused in this test.")
