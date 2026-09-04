package com.dreamquick.core.database.repository

import androidx.room.withTransaction
import com.dreamquick.core.database.dao.DreamEntryDao
import com.dreamquick.core.database.dao.DreamTranscriptDao
import com.dreamquick.core.database.dao.ProcessingJobDao
import com.dreamquick.core.database.db.DreamDatabase
import com.dreamquick.core.database.mapper.toEntity
import com.dreamquick.core.domain.repository.TranscriptionWorkflowRepository
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.processing.ProcessingJobData
import com.dreamquick.core.model.processing.ProcessingJobStatus
import com.dreamquick.core.model.processing.ProcessingJobType
import com.dreamquick.core.model.transcript.TranscriptData
import java.util.UUID

class RoomTranscriptionWorkflowRepository(
    private val database: DreamDatabase,
    private val dreamEntryDao: DreamEntryDao,
    private val dreamTranscriptDao: DreamTranscriptDao,
    private val processingJobDao: ProcessingJobDao,
) : TranscriptionWorkflowRepository {
    override suspend fun startTranscription(dreamEntryId: String): ProcessingJobData {
        return database.withTransaction {
            val now = System.currentTimeMillis()
            val latestJob = processingJobDao.getLatestJob(
                dreamEntryId = dreamEntryId,
                jobType = ProcessingJobType.TRANSCRIBE.name,
            )
            val queuedJob = ProcessingJobData(
                id = UUID.randomUUID().toString(),
                dreamEntryId = dreamEntryId,
                jobType = ProcessingJobType.TRANSCRIBE,
                status = ProcessingJobStatus.QUEUED,
                attemptCount = (latestJob?.attemptCount ?: 0) + 1,
                errorCode = null,
                errorMessage = null,
                scheduledAt = now,
                startedAt = null,
                finishedAt = null,
            )
            processingJobDao.insert(queuedJob.toEntity())
            processingJobDao.updateRunning(
                jobId = queuedJob.id,
                status = ProcessingJobStatus.RUNNING.name,
                startedAt = now,
            )
            dreamEntryDao.updateProcessingStatus(
                dreamEntryId = dreamEntryId,
                processingStatus = ProcessingStatus.TRANSCRIBING.name,
            )
            queuedJob.copy(
                status = ProcessingJobStatus.RUNNING,
                startedAt = now,
            )
        }
    }

    override suspend fun markTranscriptionSucceeded(
        jobId: String,
        transcriptData: TranscriptData,
    ): TranscriptData {
        return database.withTransaction {
            val version = dreamTranscriptDao.getMaxVersion(transcriptData.dreamEntryId) + 1
            val savedTranscript = transcriptData.copy(version = version)
            dreamTranscriptDao.insert(savedTranscript.toEntity())
            dreamEntryDao.updateTranscriptVersion(
                dreamEntryId = savedTranscript.dreamEntryId,
                version = version,
            )
            dreamEntryDao.updateProcessingStatus(
                dreamEntryId = savedTranscript.dreamEntryId,
                processingStatus = ProcessingStatus.COMPLETED.name,
            )
            processingJobDao.updateSuccess(
                jobId = jobId,
                status = ProcessingJobStatus.SUCCESS.name,
                finishedAt = System.currentTimeMillis(),
            )
            savedTranscript
        }
    }

    override suspend fun markTranscriptionFailed(
        dreamEntryId: String,
        jobId: String,
        errorCode: String?,
        errorMessage: String?,
    ) {
        database.withTransaction {
            dreamEntryDao.updateProcessingStatus(
                dreamEntryId = dreamEntryId,
                processingStatus = ProcessingStatus.FAILED.name,
            )
            processingJobDao.updateFailed(
                jobId = jobId,
                status = ProcessingJobStatus.FAILED.name,
                errorCode = errorCode,
                errorMessage = errorMessage,
                finishedAt = System.currentTimeMillis(),
            )
        }
    }
}
