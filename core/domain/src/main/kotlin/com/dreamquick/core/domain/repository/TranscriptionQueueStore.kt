package com.dreamquick.core.domain.repository

import com.dreamquick.core.model.processing.ProcessingJobData
import kotlinx.coroutines.flow.Flow

/** All methods that transition jobs run in a transaction, including their dream status updates. */
interface TranscriptionQueueStore : TranscriptionWorkflowRepository {
    fun observeTranscription(dreamEntryId: String): Flow<ProcessingJobData?>
    suspend fun enqueueTranscription(dreamEntryId: String, automatic: Boolean): ProcessingJobData?
    suspend fun resetInterruptedAndListQueued(): List<ProcessingJobData>
    suspend fun claimQueued(jobId: String): ProcessingJobData?
    suspend fun cancelCurrent(dreamEntryId: String): String?
}
