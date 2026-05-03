package com.dreamquick.core.domain.repository

import com.dreamquick.core.model.audio.DreamAudioAsset

interface AudioRepository {
    suspend fun saveMainAudio(asset: DreamAudioAsset)

    suspend fun getMainAudio(dreamEntryId: String): DreamAudioAsset?

    suspend fun verifyAudioExists(dreamEntryId: String): Boolean
}
