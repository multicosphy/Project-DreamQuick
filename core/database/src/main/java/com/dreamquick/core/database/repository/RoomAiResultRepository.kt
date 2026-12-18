package com.dreamquick.core.database.repository

import androidx.room.withTransaction
import com.dreamquick.core.database.dao.AiResultDao
import com.dreamquick.core.database.dao.DreamEntryDao
import com.dreamquick.core.database.db.DreamDatabase
import com.dreamquick.core.database.mapper.toEntity
import com.dreamquick.core.database.mapper.toModel
import com.dreamquick.core.domain.repository.AiResultRepository
import com.dreamquick.core.model.ai.AiResultData

class RoomAiResultRepository(
    private val database: DreamDatabase,
    private val aiResultDao: AiResultDao,
    private val dreamEntryDao: DreamEntryDao,
) : AiResultRepository {
    override suspend fun saveAiResult(
        dreamEntryId: String,
        aiResultData: AiResultData,
    ) {
        check(aiResultData.dreamEntryId == dreamEntryId) {
            "AI result dreamEntryId does not match save target."
        }
        aiResultDao.insert(aiResultData.toEntity())
    }

    override suspend fun saveAiResultAndUpdateDream(
        dreamEntryId: String,
        aiResultData: AiResultData,
    ): AiResultData {
        check(aiResultData.dreamEntryId == dreamEntryId) {
            "AI result dreamEntryId does not match save target."
        }
        return database.withTransaction {
            val persisted = aiResultData.copy(
                version = aiResultDao.getMaxVersion(dreamEntryId) + 1,
            )
            aiResultDao.insert(persisted.toEntity())
            dreamEntryDao.updateAiSnapshot(
                dreamEntryId = dreamEntryId,
                titleAi = persisted.titleCandidate?.value,
                summaryAi = persisted.summaryCandidate?.value,
                aiResultVersion = persisted.version,
            )
            dreamEntryDao.updateReviewStatus(
                dreamEntryId = dreamEntryId,
                reviewStatus = "UNREVIEWED",
            )
            persisted
        }
    }

    override suspend fun getLatest(dreamEntryId: String): AiResultData? {
        return aiResultDao.getLatest(dreamEntryId)?.toModel()
    }

    override suspend fun getVersion(
        dreamEntryId: String,
        version: Int,
    ): AiResultData? {
        return aiResultDao.getVersion(dreamEntryId, version)?.toModel()
    }

    override suspend fun listVersions(dreamEntryId: String): List<AiResultData> {
        return aiResultDao.listVersions(dreamEntryId).map { it.toModel() }
    }

    override suspend fun getNextVersion(dreamEntryId: String): Int {
        return aiResultDao.getMaxVersion(dreamEntryId) + 1
    }
}
