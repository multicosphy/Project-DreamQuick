package com.dreamquick.core.model.ai

data class AiResultData(
    val id: String,
    val dreamEntryId: String,
    val version: Int,
    val titleCandidate: AiCandidateTitle?,
    val summaryCandidate: AiCandidateSummary?,
    val emotionCandidates: List<AiCandidateTag>,
    val characterCandidates: List<AiCandidateTag>,
    val sceneCandidates: List<AiCandidateTag>,
    val motifCandidates: List<AiCandidateTag>,
    val modelType: String,
    val modelName: String,
    val status: AiResultStatus,
    val errorCode: String?,
    val createdAt: Long,
    val sourceTranscriptVersion: Int? = null,
    val sourceTranscriptHash: String? = null,
    val reflection: AiReflection? = null,
)
