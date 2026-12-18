package com.dreamquick.core.domain.repository

import com.dreamquick.core.model.ai.AiResultData

interface AiResultRepository {
    suspend fun saveAiResult(
        dreamEntryId: String,
        aiResultData: AiResultData,
    )

    suspend fun saveAiResultAndUpdateDream(
        dreamEntryId: String,
        aiResultData: AiResultData,
    ): AiResultData

    suspend fun getLatest(dreamEntryId: String): AiResultData?

    suspend fun getVersion(
        dreamEntryId: String,
        version: Int,
    ): AiResultData?

    suspend fun listVersions(dreamEntryId: String): List<AiResultData>

    suspend fun getNextVersion(dreamEntryId: String): Int
}
