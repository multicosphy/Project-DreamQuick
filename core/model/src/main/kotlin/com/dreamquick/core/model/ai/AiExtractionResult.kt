package com.dreamquick.core.model.ai

data class AiExtractionResult(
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
    val reflection: AiReflection? = null,
)
