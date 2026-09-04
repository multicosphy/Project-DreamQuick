package com.dreamquick.core.domain.repository

import com.dreamquick.core.model.processing.ProcessingJobData
import com.dreamquick.core.model.transcript.TranscriptData

interface TranscriptionWorkflowRepository {
    suspend fun startTranscription(dreamEntryId: String): ProcessingJobData

    suspend fun markTranscriptionSucceeded(
        jobId: String,
        transcriptData: TranscriptData,
    ): TranscriptData

    suspend fun markTranscriptionFailed(
        dreamEntryId: String,
        jobId: String,
        errorCode: String?,
        errorMessage: String?,
    )
}
