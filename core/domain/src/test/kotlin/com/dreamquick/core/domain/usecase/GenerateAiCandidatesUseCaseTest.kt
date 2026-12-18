package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.ai.AiPostProcessor
import com.dreamquick.core.domain.repository.AiCandidateWorkflowRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.core.model.ai.AiCandidateSummary
import com.dreamquick.core.model.ai.AiCandidateTitle
import com.dreamquick.core.model.ai.AiExtractionResult
import com.dreamquick.core.model.ai.AiResultData
import com.dreamquick.core.model.ai.AiResultStatus
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import com.dreamquick.core.model.transcript.TranscriptData
import com.dreamquick.core.model.transcript.TranscriptStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class GenerateAiCandidatesUseCaseTest {
    @Test
    fun generatedCandidatesAreSavedThroughWorkflowRepository() = runTest {
        val workflowRepository = FakeAiCandidateWorkflowRepository(nextVersion = 2)
        val useCase = GenerateAiCandidatesUseCase(
            transcriptRepository = FakeTranscriptRepository(),
            aiCandidateWorkflowRepository = workflowRepository,
            dreamRepository = CandidateDreamRepository(),
            aiPostProcessor = FakeAiPostProcessor(),
        )

        useCase("dream-1")

        assertEquals("dream-1", workflowRepository.savedDraft?.dreamEntryId)
        assertEquals(0, workflowRepository.savedDraft?.version)
        assertEquals("Dream Title", workflowRepository.savedDraft?.titleCandidate?.value)
        assertEquals("Dream summary", workflowRepository.savedDraft?.summaryCandidate?.value)
        assertEquals(1, workflowRepository.savedDraft?.sourceTranscriptVersion)
        assertEquals(
            com.dreamquick.core.common.dream.transcriptSourceFingerprint(FakeTranscriptRepository().getLatest("dream-1")),
            workflowRepository.savedDraft?.sourceTranscriptHash,
        )
    }
}

private class FakeAiCandidateWorkflowRepository(
    private val nextVersion: Int,
) : AiCandidateWorkflowRepository {
    var savedDraft: AiResultData? = null

    override suspend fun saveCandidatesAndMarkUnreviewed(aiResultData: AiResultData): AiResultData {
        savedDraft = aiResultData
        return aiResultData.copy(version = nextVersion)
    }
}

private class FakeTranscriptRepository : TranscriptRepository {
    override suspend fun saveTranscript(dreamEntryId: String, transcriptData: TranscriptData) = unused()
    override suspend fun updateEditedText(transcriptId: String, editedText: String?) = unused()

    override suspend fun getLatest(dreamEntryId: String): TranscriptData = TranscriptData(
        id = "transcript-1",
        dreamEntryId = dreamEntryId,
        version = 1,
        transcriptText = "raw text",
        transcriptTextNormalized = "normalized text",
        transcriptTextEdited = null,
        languageCode = "zh-CN",
        engineType = "local",
        engineName = "fake-asr",
        confidenceAvg = 0.9f,
        status = TranscriptStatus.SUCCESS,
        errorCode = null,
        createdAt = 1L,
    )

    override suspend fun getVersion(dreamEntryId: String, version: Int): TranscriptData? = unused()
    override suspend fun listVersions(dreamEntryId: String): List<TranscriptData> = unused()
    override suspend fun getNextVersion(dreamEntryId: String): Int = unused()
}

private class FakeAiPostProcessor : AiPostProcessor {
    override suspend fun process(transcriptData: TranscriptData): AiExtractionResult = AiExtractionResult(
        titleCandidate = AiCandidateTitle(
            value = "Dream Title",
            confidence = 0.8f,
            generatedBy = "fake-ai",
        ),
        summaryCandidate = AiCandidateSummary(
            value = "Dream summary",
            confidence = 0.8f,
            generatedBy = "fake-ai",
        ),
        emotionCandidates = emptyList(),
        characterCandidates = emptyList(),
        sceneCandidates = emptyList(),
        motifCandidates = emptyList(),
        modelType = "stub",
        modelName = "fake-ai",
        status = AiResultStatus.SUCCESS,
        errorCode = null,
    )
}

private fun unused(): Nothing = error("Unused in this test.")

private class CandidateDreamRepository : DreamRepository {
    override suspend fun saveRecordedDream(entry: DreamEntry, audioAsset: DreamAudioAsset) = unused()
    override suspend fun getById(id: String): DreamEntry? = unused()
    override suspend fun getRecent(limit: Int): List<DreamEntrySummary> = unused()
    override suspend fun getRecentEntries(limit: Int): List<DreamEntry> = emptyList()
    override suspend fun deleteDream(dreamEntryId: String) = unused()
    override suspend fun updateTitleFinal(dreamEntryId: String, titleFinal: String?) = unused()
    override suspend fun updateProcessingState(dreamEntryId: String, processingStatus: ProcessingStatus) = unused()
    override suspend fun setTranscriptVersion(dreamEntryId: String, version: Int) = unused()
    override suspend fun updateAiSnapshot(dreamEntryId: String, titleAi: String?, summaryAi: String?, aiResultVersion: Int) = unused()
    override suspend fun updateFinalReview(
        dreamEntryId: String,
        titleFinal: String?,
        summaryFinal: String?,
        confirmedTags: List<AiCandidateTag>,
        reviewStatus: ReviewStatus,
    ) = unused()
    override suspend fun updateReviewStatus(dreamEntryId: String, reviewStatus: ReviewStatus) = unused()
}
