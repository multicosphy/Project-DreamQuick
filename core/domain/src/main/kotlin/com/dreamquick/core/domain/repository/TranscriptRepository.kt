package com.dreamquick.core.domain.repository

import com.dreamquick.core.model.transcript.TranscriptData

interface TranscriptRepository {
    suspend fun saveTranscript(
        dreamEntryId: String,
        transcriptData: TranscriptData,
    )

    suspend fun updateEditedText(
        transcriptId: String,
        editedText: String?,
    )

    suspend fun getLatest(dreamEntryId: String): TranscriptData?

    suspend fun getVersion(
        dreamEntryId: String,
        version: Int,
    ): TranscriptData?

    suspend fun listVersions(dreamEntryId: String): List<TranscriptData>

    suspend fun getNextVersion(dreamEntryId: String): Int
}
