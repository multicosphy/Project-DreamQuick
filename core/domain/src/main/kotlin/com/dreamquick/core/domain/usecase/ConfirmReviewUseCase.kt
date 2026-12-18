package com.dreamquick.core.domain.usecase

import com.dreamquick.core.common.dream.isAiResultCurrent
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.AiResultRepository
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.dream.ReviewStatus

class ConfirmReviewUseCase(
    private val dreamRepository: DreamRepository,
    private val transcriptRepository: TranscriptRepository,
    private val aiResultRepository: AiResultRepository,
) {
    suspend operator fun invoke(
        dreamEntryId: String,
        finalTitle: String?,
        finalSummary: String?,
        confirmedTags: List<AiCandidateTag>,
        reviewStatus: ReviewStatus,
    ) {
        val transcript = transcriptRepository.getLatest(dreamEntryId)
            ?: error("Transcript is required before confirming review.")
        val latestAiResult = aiResultRepository.getLatest(dreamEntryId)
            ?: error("请先生成候选，再确认 review。")
        check(isAiResultCurrent(latestAiResult, transcript)) {
            "当前候选基于旧 transcript，请重新生成后再确认。"
        }
        dreamRepository.updateFinalReview(
            dreamEntryId = dreamEntryId,
            titleFinal = finalTitle,
            summaryFinal = finalSummary,
            confirmedTags = confirmedTags,
            reviewStatus = reviewStatus,
        )
    }
}
