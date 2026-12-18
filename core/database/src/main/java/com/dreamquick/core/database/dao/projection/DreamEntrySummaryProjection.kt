package com.dreamquick.core.database.dao.projection

data class DreamEntrySummaryProjection(
    val id: String,
    val recordedAt: Long,
    val durationMs: Long,
    val sourceType: String,
    val title: String?,
    val sourceAudioState: String,
    val bodyPreview: String,
    val isTextOnly: Boolean,
)
