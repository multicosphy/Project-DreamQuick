package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.ai.AiPostProcessor
import com.dreamquick.core.domain.repository.AiResultRepository
import com.dreamquick.core.domain.repository.AiCandidateWorkflowRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.ai.AiExtractionResult
import com.dreamquick.core.model.ai.AiResultData
import com.dreamquick.core.model.ai.AiResultStatus
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import com.dreamquick.core.model.transcript.TranscriptData
import com.dreamquick.core.model.transcript.TranscriptStatus
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AiCandidateLifecycleTest {
    @Test
    fun generationBindsCandidateToPreferredTranscriptSource() = runTest {
        val transcript = transcript(edited = "我在房间里被追赶")
        val transcriptRepository = FakeTranscriptRepository(transcript)
        val aiResultRepository = FakeAiResultRepository()
        val useCase = GenerateAiCandidatesUseCase(
            transcriptRepository = transcriptRepository,
            aiCandidateWorkflowRepository = aiResultRepository,
            dreamRepository = FakeDreamRepository(),
            aiPostProcessor = FixedProcessor,
        )

        useCase("dream-1")

        val saved = aiResultRepository.saved ?: error("result was not saved")
        assertEquals(1, saved.version)
        assertEquals(transcript.version, saved.sourceTranscriptVersion)
        assertEquals(
            com.dreamquick.core.common.dream.transcriptSourceFingerprint(transcript),
            saved.sourceTranscriptHash,
        )
    }

    @Test
    fun staleCandidateCannotBeConfirmed() = runTest {
        val currentTranscript = transcript(edited = "新的文本")
        val staleCandidate = AiResultData(
            id = "ai-1",
            dreamEntryId = "dream-1",
            version = 1,
            titleCandidate = null,
            summaryCandidate = null,
            emotionCandidates = emptyList(),
            characterCandidates = emptyList(),
            sceneCandidates = emptyList(),
            motifCandidates = emptyList(),
            modelType = "rule",
            modelName = "local-reference-rules-v1",
            status = AiResultStatus.PARTIAL,
            errorCode = null,
            createdAt = 1L,
            sourceTranscriptVersion = 1,
            sourceTranscriptHash = "old-hash",
        )
        val dreamRepository = FakeDreamRepository()

        val error = try {
            ConfirmReviewUseCase(
                dreamRepository = dreamRepository,
                transcriptRepository = FakeTranscriptRepository(currentTranscript),
                aiResultRepository = FakeAiResultRepository(staleCandidate),
            )(
                dreamEntryId = "dream-1",
                finalTitle = null,
                finalSummary = null,
                confirmedTags = emptyList(),
                reviewStatus = ReviewStatus.CONFIRMED,
            )
            error("expected stale candidate to be rejected")
        } catch (expected: IllegalStateException) {
            expected
        }

        assertEquals("当前候选基于旧 transcript，请重新生成后再确认。", error.message)
        assertEquals(0, dreamRepository.finalReviewUpdates)
    }

    private class FakeTranscriptRepository(
        private val latest: TranscriptData,
    ) : TranscriptRepository {
        override suspend fun saveTranscript(dreamEntryId: String, transcriptData: TranscriptData) = Unit
        override suspend fun updateEditedText(transcriptId: String, editedText: String?) = Unit
        override suspend fun getLatest(dreamEntryId: String): TranscriptData = latest
        override suspend fun getVersion(dreamEntryId: String, version: Int): TranscriptData? = latest
        override suspend fun listVersions(dreamEntryId: String): List<TranscriptData> = listOf(latest)
        override suspend fun getNextVersion(dreamEntryId: String): Int = latest.version + 1
    }

    private class FakeAiResultRepository(
        private val latest: AiResultData? = null,
    ) : AiResultRepository, AiCandidateWorkflowRepository {
        var saved: AiResultData? = null

        override suspend fun saveCandidatesAndMarkUnreviewed(aiResultData: AiResultData): AiResultData =
            saveAiResultAndUpdateDream(aiResultData.dreamEntryId, aiResultData)

        override suspend fun saveAiResult(dreamEntryId: String, aiResultData: AiResultData) {
            saved = aiResultData
        }

        override suspend fun saveAiResultAndUpdateDream(
            dreamEntryId: String,
            aiResultData: AiResultData,
        ): AiResultData {
            saved = aiResultData.copy(version = 1)
            return saved!!
        }

        override suspend fun getLatest(dreamEntryId: String): AiResultData? = latest ?: saved
        override suspend fun getVersion(dreamEntryId: String, version: Int): AiResultData? = latest
        override suspend fun listVersions(dreamEntryId: String): List<AiResultData> = listOfNotNull(latest)
        override suspend fun getNextVersion(dreamEntryId: String): Int = 1
    }

    private class FakeDreamRepository : DreamRepository {
        var finalReviewUpdates = 0

        override suspend fun saveRecordedDream(entry: DreamEntry, audioAsset: DreamAudioAsset) = Unit
        override suspend fun getById(id: String): DreamEntry? = null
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
        ) {
            finalReviewUpdates++
        }
        override suspend fun updateReviewStatus(dreamEntryId: String, reviewStatus: ReviewStatus) = Unit
    }

    private object FixedProcessor : AiPostProcessor {
        override suspend fun process(transcriptData: TranscriptData): AiExtractionResult {
            return AiExtractionResult(
                titleCandidate = null,
                summaryCandidate = null,
                emotionCandidates = emptyList(),
                characterCandidates = emptyList(),
                sceneCandidates = emptyList(),
                motifCandidates = emptyList(),
                modelType = "rule",
                modelName = "test",
                status = AiResultStatus.PARTIAL,
                errorCode = null,
            )
        }
    }

    private fun transcript(edited: String): TranscriptData = TranscriptData(
        id = "transcript-1",
        dreamEntryId = "dream-1",
        version = 2,
        transcriptText = "原始文本",
        transcriptTextNormalized = "规范文本",
        transcriptTextEdited = edited,
        languageCode = "zh-CN",
        engineType = "test",
        engineName = "test",
        confidenceAvg = null,
        status = TranscriptStatus.SUCCESS,
        errorCode = null,
        createdAt = 1L,
    )
}
