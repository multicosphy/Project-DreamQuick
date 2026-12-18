package com.dreamquick.core.domain.transcript

import com.dreamquick.core.model.processing.ProcessingJobData
import kotlinx.coroutines.flow.Flow

interface BackgroundTranscription {
    fun observe(dreamEntryId: String): Flow<ProcessingJobData?>
    suspend fun submit(dreamEntryId: String)
    suspend fun cancel(dreamEntryId: String)
}
