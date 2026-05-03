package com.dreamquick.core.domain.ai

import com.dreamquick.core.model.ai.AiExtractionResult
import com.dreamquick.core.model.transcript.TranscriptData

interface AiPostProcessor {
    suspend fun process(transcriptData: TranscriptData): AiExtractionResult
}
