package com.dreamquick.core.audio

import com.dreamquick.core.domain.transcript.PunctuationRestorer

class RuleBasedPunctuationRestorer : PunctuationRestorer {
    override fun restore(text: String): String {
        val normalized = text.trim()
        if (normalized.isBlank()) return normalized

        val chunks = buildList {
            var index = 0
            while (index < normalized.length) {
                val nextIndex = (index + DEFAULT_SEGMENT_LENGTH).coerceAtMost(normalized.length)
                add(normalized.substring(index, nextIndex).trim())
                index = nextIndex
            }
        }.filter { it.isNotBlank() }

        return chunks.joinToString(separator = "") { chunk ->
            val punctuation = when {
                QUESTION_HINTS.any { hint -> chunk.contains(hint) } -> "？"
                else -> "。"
            }
            val trimmedChunk = chunk.trimEnd('。', '！', '？', '.', '!', '?', ',')
            trimmedChunk + punctuation
        }
    }

    private companion object {
        const val DEFAULT_SEGMENT_LENGTH = 24
        val QUESTION_HINTS = listOf("吗", "么", "呢", "？", "?")
    }
}
