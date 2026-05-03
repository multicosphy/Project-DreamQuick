package com.dreamquick.core.model.dream

import com.dreamquick.core.model.ai.AiCandidateTag

data class DreamEntry(
    val id: String,
    val createdAt: Long,
    val recordedAt: Long,
    val updatedAt: Long,
    val sourceType: DreamSourceType,
    val titleFinal: String?,
    val titleAi: String?,
    val summaryFinal: String?,
    val summaryAi: String?,
    val reviewStatus: ReviewStatus,
    val aiResultVersion: Int,
    val confirmedTags: List<AiCandidateTag>,
    val processingStatus: ProcessingStatus,
    val transcriptVersion: Int,
    val deletedAt: Long?,
)
