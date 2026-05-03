package com.dreamquick.core.model.ai

data class AiCandidateTag(
    val value: String,
    val type: String,
    val confidence: Float,
    val sourceSpanStart: Int?,
    val sourceSpanEnd: Int?,
    val confirmed: Boolean,
)
