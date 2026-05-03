package com.dreamquick.app.di

import com.dreamquick.core.common.dream.resolvePreferredTranscriptText
import com.dreamquick.core.domain.ai.AiPostProcessor
import com.dreamquick.core.model.ai.AiCandidateSummary
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.ai.AiCandidateTitle
import com.dreamquick.core.model.ai.AiExtractionResult
import com.dreamquick.core.model.ai.AiResultStatus
import com.dreamquick.core.model.transcript.TranscriptData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class StubAiPostProcessor : AiPostProcessor {
    override suspend fun process(transcriptData: TranscriptData): AiExtractionResult = withContext(Dispatchers.Default) {
        val baseText = resolvePreferredTranscriptText(
            editedText = transcriptData.transcriptTextEdited,
            normalizedText = transcriptData.transcriptTextNormalized,
            rawText = transcriptData.transcriptText,
        ).ifBlank { "梦境片段" }
        AiExtractionResult(
            titleCandidate = AiCandidateTitle(
                value = "梦见${baseText.take(8)}",
                confidence = 0.82f,
                generatedBy = "stub-ai",
            ),
            summaryCandidate = AiCandidateSummary(
                value = baseText.take(40),
                confidence = 0.8f,
                generatedBy = "stub-ai",
            ),
            emotionCandidates = listOf(
                AiCandidateTag("紧张", "emotion", 0.78f, null, null, false),
                AiCandidateTag("好奇", "emotion", 0.63f, null, null, false),
            ),
            characterCandidates = listOf(
                AiCandidateTag("朋友", "character", 0.74f, null, null, false),
            ),
            sceneCandidates = listOf(
                AiCandidateTag("房间", "scene", 0.71f, null, null, false),
            ),
            motifCandidates = emptyList(),
            modelType = "stub",
            modelName = "stub-ai-post-processor",
            status = AiResultStatus.SUCCESS,
            errorCode = null,
        )
    }
}
