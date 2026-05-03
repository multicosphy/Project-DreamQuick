package com.dreamquick.core.model.ai

data class AiCandidateSummary(
    val value: String,
    val confidence: Float?,
    val generatedBy: String,
)
