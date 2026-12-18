package com.dreamquick.core.model.audio

import com.dreamquick.core.model.dream.DreamSourceType

data class PendingRecordingRecovery(
    val dreamEntryId: String,
    val recordedAt: Long,
    val createdAt: Long,
    val sourceType: DreamSourceType,
    val audioAsset: DreamAudioAsset,
    val finalized: Boolean = true,
) {
    init {
        require(audioAsset.dreamEntryId == dreamEntryId) {
            "Recovery entry and audio asset must reference the same dream."
        }
    }
}
