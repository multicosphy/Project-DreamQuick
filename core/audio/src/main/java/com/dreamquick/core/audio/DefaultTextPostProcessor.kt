package com.dreamquick.core.audio

import com.dreamquick.core.domain.transcript.PunctuationRestorer
import com.dreamquick.core.domain.transcript.TextPostProcessor

class DefaultTextPostProcessor(
    private val punctuationRestorer: PunctuationRestorer,
) : TextPostProcessor {
    override fun process(rawText: String): String {
        val whitespaceNormalized = TranscriptTextNormalizer.normalizeWhitespace(rawText)
        if (whitespaceNormalized.isBlank()) {
            return whitespaceNormalized
        }
        val punctuated = punctuationRestorer.restore(whitespaceNormalized)
        return TranscriptTextNormalizer.normalizeWhitespace(punctuated)
    }
}
