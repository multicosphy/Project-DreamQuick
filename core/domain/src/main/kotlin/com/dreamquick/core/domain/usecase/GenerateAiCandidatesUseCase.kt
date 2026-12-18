package com.dreamquick.core.domain.usecase

import com.dreamquick.core.common.dream.transcriptSourceFingerprint
import com.dreamquick.core.common.dream.withRecentDreamTrend
import com.dreamquick.core.domain.ai.AiPostProcessor
import com.dreamquick.core.domain.repository.AiCandidateWorkflowRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.core.model.ai.AiResultData
import com.dreamquick.core.model.dream.ReviewStatus
import java.util.UUID

class GenerateAiCandidatesUseCase(
    private val transcriptRepository: TranscriptRepository,
    private val aiCandidateWorkflowRepository: AiCandidateWorkflowRepository,
    private val dreamRepository: DreamRepository,
    private val aiPostProcessor: AiPostProcessor,
) {
    suspend operator fun invoke(dreamEntryId: String) {
        val transcript = transcriptRepository.getLatest(dreamEntryId)
            ?: error("Transcript is required before generating AI candidates.")
        val result = aiPostProcessor.process(transcript)
        val confirmedRecentTagSets = dreamRepository.getRecentEntries(30)
            .asSequence()
            .filter { it.id != dreamEntryId && it.reviewStatus == ReviewStatus.CONFIRMED }
            .map { it.confirmedTags }
            .toList()
        val aiResult = AiResultData(
            id = UUID.randomUUID().toString(),
            dreamEntryId = dreamEntryId,
            version = 0,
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
            sourceTranscriptVersion = transcript.version,
            sourceTranscriptHash = transcriptSourceFingerprint(transcript),
            reflection = result.reflection?.withRecentDreamTrend(confirmedRecentTagSets),
        )
        aiCandidateWorkflowRepository.saveCandidatesAndMarkUnreviewed(aiResult)
    }
}
