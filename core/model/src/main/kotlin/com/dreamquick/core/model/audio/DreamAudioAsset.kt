package com.dreamquick.core.model.audio

data class DreamAudioAsset(
    val id: String,
    val dreamEntryId: String,
    val localUri: String,
    val fileFormat: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val createdAt: Long,
    val sourceAudioState: SourceAudioState = SourceAudioState.Available,
)
