package com.dreamquick.core.database.repository

import com.dreamquick.core.database.dao.DreamAudioAssetDao
import com.dreamquick.core.database.mapper.toEntity
import com.dreamquick.core.database.mapper.toModel
import com.dreamquick.core.domain.repository.AudioRepository
import com.dreamquick.core.domain.repository.SourceAudioDeletionIncompleteException
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.audio.SourceAudioState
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

    override suspend fun refreshSourceAudioState(dreamEntryId: String): SourceAudioState? {
        val asset = dreamAudioAssetDao.getMainAudio(dreamEntryId) ?: return null
        val state = SourceAudioState.fromStorage(asset.sourceAudioState)
        if (state == SourceAudioState.DeletedByUser) completePendingDeletion(File(asset.localUri))
        if (state != SourceAudioState.Available) return state

        val file = File(asset.localUri)
        if (file.exists() && file.isFile && file.length() > 0L) {
            return SourceAudioState.Available
        }

        dreamAudioAssetDao.updateSourceAudioState(
            dreamEntryId = dreamEntryId,
            sourceAudioState = SourceAudioState.MissingUnexpectedly.name,
        )
        return SourceAudioState.MissingUnexpectedly
    }

    override suspend fun deleteSourceAudio(dreamEntryId: String): SourceAudioState {
        val asset = dreamAudioAssetDao.getMainAudio(dreamEntryId)?.toModel()
            ?: error("当前记录没有原始音频。")
        when (asset.sourceAudioState) {
            SourceAudioState.DeletedByUser -> {
                completePendingDeletion(File(asset.localUri))
                return SourceAudioState.DeletedByUser
            }
            SourceAudioState.MissingUnexpectedly -> return SourceAudioState.MissingUnexpectedly
            SourceAudioState.Available -> Unit
        }

        val file = File(asset.localUri)
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            dreamAudioAssetDao.updateSourceAudioState(
                dreamEntryId = dreamEntryId,
                sourceAudioState = SourceAudioState.MissingUnexpectedly.name,
            )
            return SourceAudioState.MissingUnexpectedly
        }

        dreamAudioAssetDao.updateSourceAudioState(
            dreamEntryId = dreamEntryId,
            sourceAudioState = SourceAudioState.DeletedByUser.name,
        )

        try {
            check(file.delete()) { "原始音频删除失败，文字记录未受影响。" }
        } catch (throwable: Throwable) {
            runCatching {
                dreamAudioAssetDao.updateSourceAudioState(
                    dreamEntryId = dreamEntryId,
                    sourceAudioState = SourceAudioState.Available.name,
                )
            }.onFailure { rollbackFailure ->
                throwable.addSuppressed(rollbackFailure)
            }
            throw throwable
        }
        return SourceAudioState.DeletedByUser
    }

    override suspend fun verifyAudioExists(dreamEntryId: String): Boolean {
        return refreshSourceAudioState(dreamEntryId) == SourceAudioState.Available
    }

    private fun completePendingDeletion(file: File) {
        try {
            if (file.exists()) check(file.isFile && file.delete())
        } catch (exception: Exception) {
            throw SourceAudioDeletionIncompleteException(exception)
        }
    }
}
