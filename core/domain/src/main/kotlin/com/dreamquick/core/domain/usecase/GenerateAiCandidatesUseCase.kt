package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.ai.AiPostProcessor
import com.dreamquick.core.domain.repository.AiResultRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.core.model.ai.AiResultData
import com.dreamquick.core.model.dream.ReviewStatus
import java.util.UUID

class GenerateAiCandidatesUseCase(
    private val transcriptRepository: TranscriptRepository,
    private val aiResultRepository: AiResultRepository,
    private val dreamRepository: DreamRepository,
    private val aiPostProcessor: AiPostProcessor,
) {
    suspend operator fun invoke(dreamEntryId: String) {
        val transcript = transcriptRepository.getLatest(dreamEntryId)
            ?: error("Transcript is required before generating AI candidates.")
        val result = aiPostProcessor.process(transcript)
        val version = aiResultRepository.getNextVersion(dreamEntryId)
        val aiResult = AiResultData(
            id = UUID.randomUUID().toString(),
            dreamEntryId = dreamEntryId,
            version = version,
            titleCandidate = result.titleCandidate,
            summaryCandidate = result.summaryCandidate,
            emotionCandidates = result.emotionCandidates,
            characterCandidates = result.characterCandidates,
            sceneCandidates = result.sceneCandidates,
            motifCandidates = result.motifCandidates,
            modelType = result.modelType,
            modelName = result.modelName,
            status = result.status,
            errorCode = result.errorCode,
            createdAt = System.currentTimeMillis(),
        )
        aiResultRepository.saveAiResult(
            dreamEntryId = dreamEntryId,
            aiResultData = aiResult,
        )
        dreamRepository.updateAiSnapshot(
            dreamEntryId = dreamEntryId,
            titleAi = aiResult.titleCandidate?.value,
            summaryAi = aiResult.summaryCandidate?.value,
            aiResultVersion = version,
        )
        dreamRepository.updateReviewStatus(
            dreamEntryId = dreamEntryId,
            reviewStatus = ReviewStatus.UNREVIEWED,
        )
    }
}
