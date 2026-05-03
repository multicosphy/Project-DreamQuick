package com.dreamquick.core.model.dream

data class DreamEntrySummary(
    val id: String,
    val recordedAt: Long,
    val durationMs: Long,
    val sourceType: DreamSourceType,
    val title: String?,
)
