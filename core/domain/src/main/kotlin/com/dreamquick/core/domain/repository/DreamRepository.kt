package com.dreamquick.core.domain.repository

import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus

interface DreamRepository {
    suspend fun saveRecordedDream(
        entry: DreamEntry,
        audioAsset: DreamAudioAsset,
    )

    suspend fun getById(id: String): DreamEntry?

    suspend fun getRecent(limit: Int): List<DreamEntrySummary>

    suspend fun deleteDream(dreamEntryId: String)

    suspend fun updateTitleFinal(
        dreamEntryId: String,
        titleFinal: String?,
    )

    suspend fun updateProcessingState(
        dreamEntryId: String,
        processingStatus: ProcessingStatus,
    )

    suspend fun setTranscriptVersion(
        dreamEntryId: String,
        version: Int,
    )

    suspend fun updateAiSnapshot(
        dreamEntryId: String,
        titleAi: String?,
        summaryAi: String?,
        aiResultVersion: Int,
    )

    suspend fun updateFinalReview(
        dreamEntryId: String,
        titleFinal: String?,
        summaryFinal: String?,
        confirmedTags: List<AiCandidateTag>,
        reviewStatus: ReviewStatus,
    )

    suspend fun updateReviewStatus(
        dreamEntryId: String,
        reviewStatus: ReviewStatus,
    )
}
