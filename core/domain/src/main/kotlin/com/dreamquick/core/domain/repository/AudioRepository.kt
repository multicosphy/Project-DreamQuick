package com.dreamquick.core.domain.repository

import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.audio.SourceAudioState

class SourceAudioDeletionIncompleteException(cause: Exception) :
    IllegalStateException("原始音频删除尚未完成，请重试。文字记录仍保留。", cause)

interface AudioRepository {
    suspend fun saveMainAudio(asset: DreamAudioAsset)

    suspend fun getMainAudio(dreamEntryId: String): DreamAudioAsset?

    suspend fun refreshSourceAudioState(dreamEntryId: String): SourceAudioState?

    suspend fun deleteSourceAudio(dreamEntryId: String): SourceAudioState

    suspend fun verifyAudioExists(dreamEntryId: String): Boolean
}
