package com.dreamquick.core.model.ai

data class AiCandidateTitle(
    val value: String,
    val confidence: Float?,
    val generatedBy: String,
)
