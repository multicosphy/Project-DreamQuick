package com.dreamquick.core.model.processing

data class ProcessingJobData(
    val id: String,
    val dreamEntryId: String,
    val jobType: ProcessingJobType,
    val status: ProcessingJobStatus,
    val attemptCount: Int,
    val errorCode: String?,
    val errorMessage: String?,
    val scheduledAt: Long,
    val startedAt: Long?,
    val finishedAt: Long?,
)
