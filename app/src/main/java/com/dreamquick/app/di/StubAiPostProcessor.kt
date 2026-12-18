package com.dreamquick.app.di

import com.dreamquick.core.domain.ai.AiPostProcessor
import com.dreamquick.core.model.ai.AiExtractionResult
import com.dreamquick.core.model.transcript.TranscriptData

@Deprecated("Use LocalDreamReflectionPostProcessor in production wiring.")
class StubAiPostProcessor : AiPostProcessor {
    private val delegate = LocalDreamReflectionPostProcessor()

    override suspend fun process(transcriptData: TranscriptData): AiExtractionResult =
        delegate.process(transcriptData)
}
