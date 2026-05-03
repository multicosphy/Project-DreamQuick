package com.dreamquick.core.database.repository

import com.dreamquick.core.database.dao.DreamAudioAssetDao
import com.dreamquick.core.database.mapper.toEntity
import com.dreamquick.core.database.mapper.toModel
import com.dreamquick.core.domain.repository.AudioRepository
import com.dreamquick.core.model.audio.DreamAudioAsset
import java.io.File

class RoomAudioRepository(
    private val dreamAudioAssetDao: DreamAudioAssetDao,
) : AudioRepository {
    override suspend fun saveMainAudio(asset: DreamAudioAsset) {
        dreamAudioAssetDao.insert(asset.toEntity())
    }

    override suspend fun getMainAudio(dreamEntryId: String): DreamAudioAsset? {
        return dreamAudioAssetDao.getMainAudio(dreamEntryId)?.toModel()
    }

    override suspend fun verifyAudioExists(dreamEntryId: String): Boolean {
        val localUri = dreamAudioAssetDao.getMainAudioLocalUri(dreamEntryId)
        if (localUri.isNullOrBlank()) return false
        val audioFile = File(localUri)
        return audioFile.exists() && audioFile.isFile && audioFile.length() > 0L
    }
}
