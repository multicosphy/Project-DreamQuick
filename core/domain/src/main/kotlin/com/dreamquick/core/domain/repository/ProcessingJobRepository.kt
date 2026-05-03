package com.dreamquick.core.domain.repository

import com.dreamquick.core.model.processing.ProcessingJobData
import com.dreamquick.core.model.processing.ProcessingJobType

interface ProcessingJobRepository {
    suspend fun enqueue(
        dreamEntryId: String,
        jobType: ProcessingJobType,
    ): ProcessingJobData

    suspend fun markRunning(jobId: String)

    suspend fun markSuccess(jobId: String)

    suspend fun markFailed(
        jobId: String,
        errorCode: String?,
        errorMessage: String?,
    )

    suspend fun getLatestJob(
        dreamEntryId: String,
        jobType: ProcessingJobType,
    ): ProcessingJobData?

    suspend fun listPendingJobs(jobType: ProcessingJobType): List<ProcessingJobData>
}
