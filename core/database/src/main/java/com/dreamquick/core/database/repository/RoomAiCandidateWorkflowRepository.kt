package com.dreamquick.core.database.repository

import androidx.room.withTransaction
import com.dreamquick.core.database.dao.AiResultDao
import com.dreamquick.core.database.dao.DreamEntryDao
import com.dreamquick.core.database.db.DreamDatabase
import com.dreamquick.core.database.mapper.toEntity
import com.dreamquick.core.domain.repository.AiCandidateWorkflowRepository
import com.dreamquick.core.model.ai.AiResultData
import com.dreamquick.core.model.dream.ReviewStatus

class RoomAiCandidateWorkflowRepository(
    private val database: DreamDatabase,
    private val aiResultDao: AiResultDao,
    private val dreamEntryDao: DreamEntryDao,
) : AiCandidateWorkflowRepository {
    override suspend fun saveCandidatesAndMarkUnreviewed(aiResultData: AiResultData): AiResultData {
        return database.withTransaction {
            val version = aiResultDao.getMaxVersion(aiResultData.dreamEntryId) + 1
            val savedResult = aiResultData.copy(version = version)
            aiResultDao.insert(savedResult.toEntity())
            dreamEntryDao.updateAiSnapshot(
                dreamEntryId = savedResult.dreamEntryId,
                titleAi = savedResult.titleCandidate?.value,
                summaryAi = savedResult.summaryCandidate?.value,
                aiResultVersion = version,
            )
            dreamEntryDao.updateReviewStatus(
                dreamEntryId = savedResult.dreamEntryId,
                reviewStatus = ReviewStatus.UNREVIEWED.name,
            )
            savedResult
        }
    }
}
