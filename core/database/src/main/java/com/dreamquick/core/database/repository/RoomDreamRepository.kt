package com.dreamquick.core.database.repository

import androidx.room.withTransaction
import com.dreamquick.core.database.dao.DreamAudioAssetDao
import com.dreamquick.core.database.dao.DreamEntryDao
import com.dreamquick.core.database.db.DreamDatabase
import com.dreamquick.core.database.mapper.toEntity
import com.dreamquick.core.database.mapper.toModel
import com.dreamquick.core.database.mapper.toJsonString
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import java.io.File

class RoomDreamRepository(
    private val database: DreamDatabase,
    private val dreamEntryDao: DreamEntryDao,
    private val dreamAudioAssetDao: DreamAudioAssetDao,
) : DreamRepository {
    override suspend fun saveRecordedDream(
        entry: DreamEntry,
        audioAsset: DreamAudioAsset,
    ) {
        database.withTransaction {
            dreamEntryDao.insert(entry.toEntity())
            dreamAudioAssetDao.insert(audioAsset.toEntity())
        }
    }

    override suspend fun getById(id: String): DreamEntry? {
        return dreamEntryDao.getById(id)?.toModel()
    }

    override suspend fun getRecent(limit: Int): List<DreamEntrySummary> {
        return dreamEntryDao.getRecent(limit).map { it.toModel() }
    }

    override suspend fun deleteDream(dreamEntryId: String) {
        val audioAsset = dreamAudioAssetDao.getMainAudio(dreamEntryId)
        database.withTransaction {
            dreamEntryDao.deleteById(dreamEntryId)
        }
        audioAsset?.localUri
            ?.takeIf { it.isNotBlank() }
            ?.let { localUri ->
                runCatching {
                    val audioFile = File(localUri)
                    if (audioFile.exists()) {
                        audioFile.delete()
                    }
                }
            }
    }

    override suspend fun updateTitleFinal(
        dreamEntryId: String,
        titleFinal: String?,
    ) {
        dreamEntryDao.updateTitleFinal(
            dreamEntryId = dreamEntryId,
            titleFinal = titleFinal,
            updatedAt = System.currentTimeMillis(),
        )
    }

    override suspend fun updateProcessingState(
        dreamEntryId: String,
        processingStatus: ProcessingStatus,
    ) {
        dreamEntryDao.updateProcessingStatus(
            dreamEntryId = dreamEntryId,
            processingStatus = processingStatus.name,
        )
    }

    override suspend fun setTranscriptVersion(
        dreamEntryId: String,
        version: Int,
    ) {
        dreamEntryDao.updateTranscriptVersion(
            dreamEntryId = dreamEntryId,
            version = version,
        )
    }

    override suspend fun updateAiSnapshot(
        dreamEntryId: String,
        titleAi: String?,
        summaryAi: String?,
        aiResultVersion: Int,
    ) {
        dreamEntryDao.updateAiSnapshot(
            dreamEntryId = dreamEntryId,
            titleAi = titleAi,
            summaryAi = summaryAi,
            aiResultVersion = aiResultVersion,
        )
    }

    override suspend fun updateFinalReview(
        dreamEntryId: String,
        titleFinal: String?,
        summaryFinal: String?,
        confirmedTags: List<AiCandidateTag>,
        reviewStatus: ReviewStatus,
    ) {
        dreamEntryDao.updateFinalReview(
            dreamEntryId = dreamEntryId,
            titleFinal = titleFinal,
            summaryFinal = summaryFinal,
            confirmedTagsJson = confirmedTags.toJsonString(),
            reviewStatus = reviewStatus.name,
        )
    }

    override suspend fun updateReviewStatus(
        dreamEntryId: String,
        reviewStatus: ReviewStatus,
    ) {
        dreamEntryDao.updateReviewStatus(
            dreamEntryId = dreamEntryId,
            reviewStatus = reviewStatus.name,
        )
    }
}
