package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.dream.ReviewStatus

class ConfirmReviewUseCase(
    private val dreamRepository: DreamRepository,
) {
    suspend operator fun invoke(
        dreamEntryId: String,
        finalTitle: String?,
        finalSummary: String?,
        confirmedTags: List<AiCandidateTag>,
        reviewStatus: ReviewStatus,
    ) {
        dreamRepository.updateFinalReview(
            dreamEntryId = dreamEntryId,
            titleFinal = finalTitle,
            summaryFinal = finalSummary,
            confirmedTags = confirmedTags,
            reviewStatus = reviewStatus,
        )
    }
}
