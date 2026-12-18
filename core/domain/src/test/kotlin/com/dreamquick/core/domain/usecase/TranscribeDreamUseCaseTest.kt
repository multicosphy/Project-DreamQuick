package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.asr.AsrAvailabilityProvider
import com.dreamquick.core.domain.asr.AsrEngine
import com.dreamquick.core.domain.asr.AsrResult
import com.dreamquick.core.domain.repository.AudioRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.LexiconRepository
import com.dreamquick.core.domain.repository.TranscriptionWorkflowRepository
import com.dreamquick.core.domain.transcript.LexiconCorrector
import com.dreamquick.core.domain.transcript.SpeechPause
import com.dreamquick.core.domain.transcript.TextPostProcessor
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.asr.AsrAvailabilityStatus
import com.dreamquick.core.model.asr.AsrFailureReason
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.audio.SourceAudioState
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TranscribeDreamUseCaseTest {
    @Test fun missingModelMarksClaimedJobRetryableWithoutEnteringAsr() = runTest {
        val workflow = FakeTranscriptionWorkflowRepository(1)
        val running = workflow.startTranscription("dream-1")
        val useCase = newUseCase(
            workflow, successfulAsrResult("unused"),
            availability = AsrAvailabilityStatus.ModelMissing,
        )
        useCase.processClaimed(running)
        assertEquals(running.id, workflow.failedJobId)
        assertEquals("ModelNotReady", workflow.failedErrorCode)
        assertNull(workflow.completedTranscriptDraft)
    }

    @Test fun unavailableRecordingClosesTheClaimedJobWithoutStartingAnother() = runTest {
        val workflow = FakeTranscriptionWorkflowRepository(1)
        val running = workflow.startTranscription("dream-1").copy(id = "scheduler-claim")
        val useCase = newUseCase(workflow, successfulAsrResult("unused"), audioState = SourceAudioState.DeletedByUser)
        useCase.processClaimed(running)
        assertEquals("scheduler-claim", workflow.failedJobId)
        assertEquals("AudioFileMissing", workflow.failedErrorCode)
        assertNull(workflow.completedTranscriptDraft)
    }

    @Test fun successUsesTheScheduledClaimWithoutCreatingANewJob() = runTest {
        val workflow = FakeTranscriptionWorkflowRepository(1)
        val running = workflow.startTranscription("dream-1").copy(id = "scheduler-claim")
        newUseCase(workflow, successfulAsrResult("train")).processClaimed(running)
        assertEquals("scheduler-claim", workflow.completedJobId)
        assertEquals("train", workflow.completedTranscriptDraft?.transcriptText)
    }

    @Test fun cancelledEngineReturningLateSuccessCannotSaveTranscript() = runTest {
        val workflow = FakeTranscriptionWorkflowRepository(1)
        val useCase = newUseCase(workflow, successfulAsrResult("unused"), engine = object : AsrEngine {
            override suspend fun transcribe(localUri: String, fileFormat: String, preferredLanguage: String?): AsrResult {
                currentCoroutineContext().cancel()
                return successfulAsrResult("late result")
            }
        })
        val job = launch { useCase("dream-1") }
        job.join()
        assertEquals("CANCELED", workflow.failedErrorCode)
        assertNull(workflow.completedTranscriptDraft)
    }

    @Test fun resourceAndTimeoutFailuresPreserveCodesAndNeverSaveText() = runTest {
        for (reason in listOf(AsrFailureReason.AudioTooLong, AsrFailureReason.AudioResourceLimitExceeded,
            AsrFailureReason.AudioDecodeTimedOut, AsrFailureReason.UnsupportedAudioFormat, AsrFailureReason.RecognitionTimedOut)) {
            val workflow = FakeTranscriptionWorkflowRepository(1)
            newUseCase(workflow, failedAsrResult(reason).copy(errorCode = "SPECIFIC_${reason.name}"))("dream-1")
            assertEquals("SPECIFIC_${reason.name}", workflow.failedErrorCode)
            assertNull(workflow.completedTranscriptDraft)
            org.junit.Assert.assertTrue(!workflow.failedMessage.isNullOrBlank())
        }
    }
    @Test
    fun pausesReachFormatterAndLexiconFailurePreservesReadableText() = runTest {
        val workflow = FakeTranscriptionWorkflowRepository(1)
        val hints = listOf(SpeechPause(5, 900))
        val raw = "我在等火车大家都散了"
        val processor = object : TextPostProcessor {
            override fun process(rawText: String): String = error("Expected timing hints")

            override fun process(rawText: String, pauses: List<SpeechPause>): String {
                assertEquals(raw, rawText)
                assertEquals(hints, pauses)
                return "我在等火车。大家都散了。"
            }
        }
        val unavailable = object : LexiconRepository by EmptyLexiconRepository() {
            override suspend fun listEnabled(): List<UserLexiconItem> = error("Unavailable")
        }
        newUseCase(workflow, successfulAsrResult(raw).copy(pauses = hints), postProcessor = processor,
            lexicon = unavailable)("dream-1")
        assertEquals(raw, workflow.completedTranscriptDraft?.transcriptText)
        assertEquals("我在等火车。大家都散了。", workflow.completedTranscriptDraft?.transcriptTextNormalized)
        assertNull(workflow.completedTranscriptDraft?.transcriptTextEdited)
    }

    @Test
    fun normalizedTextDoesNotOverwriteRawOrCreateEditedText() = runTest {
        val workflow = FakeTranscriptionWorkflowRepository(1)
        val useCase = newUseCase(
            workflowRepository = workflow,
            asrResult = successfulAsrResult("raw text"),
            postProcessor = object : TextPostProcessor {
                override fun process(rawText: String) = "corrected text"
            },
        )
        useCase("dream-1")
        assertEquals("raw text", workflow.completedTranscriptDraft?.transcriptText)
        assertEquals("corrected text", workflow.completedTranscriptDraft?.transcriptTextNormalized)
        assertNull(workflow.completedTranscriptDraft?.transcriptTextEdited)
    }

    @Test
    fun unavailableSourceAudioDoesNotStartTranscription() = runTest {
        for (state in listOf(SourceAudioState.DeletedByUser, SourceAudioState.MissingUnexpectedly)) {
            val workflow = FakeTranscriptionWorkflowRepository(1)
            newUseCase(workflow, successfulAsrResult("text"), audioState = state)("dream-1")
            assertNull(workflow.startedDreamEntryId)
            assertNull(workflow.completedTranscriptDraft)
        }
    }

    @Test
    fun cancellationCleansUpRunningJobWithoutSavingTranscript() = runTest {
        val entered = CompletableDeferred<Unit>()
        val workflow = FakeTranscriptionWorkflowRepository(1)
        val useCase = newUseCase(
            workflowRepository = workflow,
            asrResult = successfulAsrResult("unused"),
            engine = object : AsrEngine {
                override suspend fun transcribe(localUri: String, fileFormat: String, preferredLanguage: String?): AsrResult {
                    entered.complete(Unit)
                    awaitCancellation()
                }
            },
        )
        val job = launch { useCase("dream-1") }
        entered.await()
        job.cancelAndJoin()
        assertEquals("CANCELED", workflow.failedErrorCode)
        assertNull(workflow.completedTranscriptDraft)
        org.junit.Assert.assertTrue(job.isCancelled)
    }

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
        engine: AsrEngine = FakeAsrEngine(asrResult),
        postProcessor: TextPostProcessor = NoOpTextPostProcessor(),
        audioState: SourceAudioState = SourceAudioState.Available,
        availability: AsrAvailabilityStatus = AsrAvailabilityStatus.Ready,
        lexicon: LexiconRepository = EmptyLexiconRepository(),
    ): TranscribeDreamUseCase {
        return TranscribeDreamUseCase(
            dreamRepository = FakeDreamRepository(),
            audioRepository = TranscriptionAudioRepository(audioState),
            transcriptionWorkflowRepository = workflowRepository,
            asrAvailabilityProvider = FakeAsrAvailabilityProvider(availability),
            asrEngine = engine,
            textPostProcessor = postProcessor,
            applyLexiconCorrectionUseCase = ApplyLexiconCorrectionUseCase(
                lexiconRepository = lexicon,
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
    var failedMessage: String? = null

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
        yield()
        failedDreamEntryId = dreamEntryId
        failedJobId = jobId
        failedErrorCode = errorCode
        failedMessage = errorMessage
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

private class TranscriptionAudioRepository(private val audioState: SourceAudioState) : AudioRepository {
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
    override suspend fun refreshSourceAudioState(dreamEntryId: String): SourceAudioState = audioState
    override suspend fun deleteSourceAudio(dreamEntryId: String): SourceAudioState = unused()
}

private class FakeAsrAvailabilityProvider(private val status: AsrAvailabilityStatus) : AsrAvailabilityProvider {
    override suspend fun getAvailabilityStatus(): AsrAvailabilityStatus = status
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
