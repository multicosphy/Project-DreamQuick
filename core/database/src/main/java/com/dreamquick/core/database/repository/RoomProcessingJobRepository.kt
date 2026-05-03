package com.dreamquick.core.database.repository

import com.dreamquick.core.database.dao.ProcessingJobDao
import com.dreamquick.core.database.mapper.toEntity
import com.dreamquick.core.database.mapper.toModel
import com.dreamquick.core.domain.repository.ProcessingJobRepository
import com.dreamquick.core.model.processing.ProcessingJobData
import com.dreamquick.core.model.processing.ProcessingJobStatus
import com.dreamquick.core.model.processing.ProcessingJobType
import java.util.UUID

class RoomProcessingJobRepository(
    private val processingJobDao: ProcessingJobDao,
) : ProcessingJobRepository {
    override suspend fun enqueue(
        dreamEntryId: String,
        jobType: ProcessingJobType,
    ): ProcessingJobData {
        val latestJob = getLatestJob(dreamEntryId, jobType)
        val job = ProcessingJobData(
            id = UUID.randomUUID().toString(),
            dreamEntryId = dreamEntryId,
            jobType = jobType,
            status = ProcessingJobStatus.QUEUED,
            attemptCount = (latestJob?.attemptCount ?: 0) + 1,
            errorCode = null,
            errorMessage = null,
            scheduledAt = System.currentTimeMillis(),
            startedAt = null,
            finishedAt = null,
        )
        processingJobDao.insert(job.toEntity())
        return job
    }

    override suspend fun markRunning(jobId: String) {
        processingJobDao.updateRunning(
            jobId = jobId,
            status = ProcessingJobStatus.RUNNING.name,
            startedAt = System.currentTimeMillis(),
        )
    }

    override suspend fun markSuccess(jobId: String) {
        processingJobDao.updateSuccess(
            jobId = jobId,
            status = ProcessingJobStatus.SUCCESS.name,
            finishedAt = System.currentTimeMillis(),
        )
    }

    override suspend fun markFailed(
        jobId: String,
        errorCode: String?,
        errorMessage: String?,
    ) {
        processingJobDao.updateFailed(
            jobId = jobId,
            status = ProcessingJobStatus.FAILED.name,
            errorCode = errorCode,
            errorMessage = errorMessage,
            finishedAt = System.currentTimeMillis(),
        )
    }

    override suspend fun getLatestJob(
        dreamEntryId: String,
        jobType: ProcessingJobType,
    ): ProcessingJobData? {
        return processingJobDao.getLatestJob(
            dreamEntryId = dreamEntryId,
            jobType = jobType.name,
        )?.toModel()
    }

    override suspend fun listPendingJobs(jobType: ProcessingJobType): List<ProcessingJobData> {
        return processingJobDao.listByStatus(
            jobType = jobType.name,
            status = ProcessingJobStatus.QUEUED.name,
        ).map { it.toModel() }
    }
}
