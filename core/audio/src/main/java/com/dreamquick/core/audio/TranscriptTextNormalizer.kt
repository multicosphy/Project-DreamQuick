package com.dreamquick.core.audio

internal object TranscriptTextNormalizer {
    fun normalizeWhitespace(text: String): String =
        text.replace("\r\n", "\n").replace('\r', '\n')
            .split('\n')
            .joinToString("\n") { line ->
                line.replace(Regex("[\\p{Zs}\\t\\x0B\\f]+"), " ")
                    .replace(Regex(" +([,。！？，；：!?;:])"), "$1")
                    .trim()
            }.trim()

    fun normalize(text: String): String = normalizeWhitespace(text)
}
