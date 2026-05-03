package com.dreamquick.core.domain.recorder

import com.dreamquick.core.model.audio.DreamAudioAsset

interface AudioRecorder {
    suspend fun start()

    suspend fun stop(dreamEntryId: String): DreamAudioAsset
}
