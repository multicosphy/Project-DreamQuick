package com.dreamquick.core.audio

internal object TranscriptTextNormalizer {
    fun normalizeWhitespace(text: String): String {
        return text
            .replace(Regex("\\s+"), " ")
            .replace(" ,", ",")
            .replace(" .", ".")
            .replace(" !", "!")
            .replace(" ?", "?")
            .trim()
    }

    fun normalize(text: String): String = normalizeWhitespace(text)
}
