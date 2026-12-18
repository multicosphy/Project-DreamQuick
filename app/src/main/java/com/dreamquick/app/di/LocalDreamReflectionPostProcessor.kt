package com.dreamquick.app.di

import com.dreamquick.core.common.dream.buildDreamReflection
import com.dreamquick.core.common.dream.extractDreamReferenceCandidates
import com.dreamquick.core.common.dream.resolvePreferredTranscriptText
import com.dreamquick.core.domain.ai.AiPostProcessor
import com.dreamquick.core.model.ai.AiCandidateSummary
import com.dreamquick.core.model.ai.AiCandidateTitle
import com.dreamquick.core.model.ai.AiExtractionResult
import com.dreamquick.core.model.ai.AiResultStatus
import com.dreamquick.core.model.transcript.TranscriptData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Extracts only phrases present in the user's text; it does not infer fixed meanings. */
class LocalDreamReflectionPostProcessor : AiPostProcessor {
    override suspend fun process(transcriptData: TranscriptData): AiExtractionResult =
        withContext(Dispatchers.Default) {
            val text = resolvePreferredTranscriptText(
                editedText = transcriptData.transcriptTextEdited,
                normalizedText = transcriptData.transcriptTextNormalized,
                rawText = transcriptData.transcriptText,
            ).trim()
            val titleText = text.substringBeforeAny("。", "！", "？", ".", "!", "?")
                .trim()
                .take(20)
            val tags = extractDreamReferenceCandidates(text)
            AiExtractionResult(
                titleCandidate = titleText.takeIf { it.isNotBlank() }?.let {
                    AiCandidateTitle(
                        value = it,
                        confidence = null,
                        generatedBy = "local-reference-rules-v1",
                    )
                },
                summaryCandidate = text.takeIf { it.isNotBlank() }?.let {
                    AiCandidateSummary(
                        value = it.take(120),
                        confidence = null,
                        generatedBy = "local-reference-rules-v1",
                    )
                },
                emotionCandidates = tags.filter { it.type == "emotion" },
                characterCandidates = tags.filter { it.type == "character" },
                sceneCandidates = tags.filter { it.type == "scene" },
                motifCandidates = tags.filter { it.type == "motif" },
                modelType = "rule",
                modelName = "local-reference-rules-v1",
                status = AiResultStatus.PARTIAL,
                errorCode = if (tags.isEmpty()) "NO_REFERENCE_MATCH" else null,
                reflection = buildDreamReflection(tags),
            )
        }

private fun String.substringBeforeAny(vararg delimiters: String): String {
    val end = delimiters.mapNotNull { delimiter -> findDelimiterIndex(delimiter) }.minOrNull() ?: length
    return substring(0, end)
}

private fun String.findDelimiterIndex(delimiter: String): Int? {
    val index = indexOf(delimiter)
    return index.takeIf { it >= 0 }
}

}
