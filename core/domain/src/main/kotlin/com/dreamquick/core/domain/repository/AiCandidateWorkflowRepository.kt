package com.dreamquick.core.domain.repository

import com.dreamquick.core.model.ai.AiResultData

interface AiCandidateWorkflowRepository {
    suspend fun saveCandidatesAndMarkUnreviewed(aiResultData: AiResultData): AiResultData
}
