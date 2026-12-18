package com.dreamquick.core.audio

import com.dreamquick.core.domain.transcript.PunctuationRestorer
import com.dreamquick.core.domain.transcript.SpeechPause
import com.dreamquick.core.domain.transcript.TextPostProcessor

class DefaultTextPostProcessor(
    private val punctuationRestorer: PunctuationRestorer,
) : TextPostProcessor {
    override fun process(rawText: String): String = process(rawText, emptyList())

    override fun process(rawText: String, pauses: List<SpeechPause>): String {
        // Normalizing spaces first would invalidate the token offsets.
        return TranscriptTextNormalizer.normalizeWhitespace(punctuationRestorer.restore(rawText, pauses))
    }
}
