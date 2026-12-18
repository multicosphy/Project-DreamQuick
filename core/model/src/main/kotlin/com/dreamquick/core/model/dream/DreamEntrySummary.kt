package com.dreamquick.core.model.dream

import com.dreamquick.core.model.audio.SourceAudioState

data class DreamEntrySummary(
    val id: String,
    val recordedAt: Long,
    val durationMs: Long,
    val sourceType: DreamSourceType,
    val title: String?,
    val sourceAudioState: SourceAudioState = SourceAudioState.Available,
    val bodyPreview: String = "",
    val isTextOnly: Boolean = false,
)
