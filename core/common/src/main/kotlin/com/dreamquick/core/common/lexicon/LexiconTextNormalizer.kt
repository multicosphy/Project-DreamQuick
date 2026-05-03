package com.dreamquick.core.common.lexicon

import java.text.Normalizer
import java.util.Locale

object LexiconTextNormalizer {
    fun sanitizeDisplayText(text: String): String {
        return text.trim().replace(WHITESPACE_REGEX, " ")
    }

    fun normalizeKey(text: String): String {
        return Normalizer.normalize(sanitizeDisplayText(text), Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
    }

    fun prepareAliasesForStorage(
        phrase: String,
        aliases: List<String>,
    ): List<String> {
        val normalizedPhrase = normalizeKey(phrase)
        return aliases.asSequence()
            .map(::sanitizeDisplayText)
            .filter { it.isNotBlank() }
            .distinctBy(::normalizeKey)
            .filter { normalizeKey(it) != normalizedPhrase }
            .toList()
    }

    fun buildIndexedNormalizedText(source: String): IndexedNormalizedText {
        if (source.isEmpty()) {
            return IndexedNormalizedText("", IntArray(0), IntArray(0))
        }

        val normalizedBuilder = StringBuilder()
        val originalStarts = ArrayList<Int>(source.length)
        val originalEnds = ArrayList<Int>(source.length)
        source.forEachIndexed { index, char ->
            val normalizedSegment = Normalizer.normalize(char.toString(), Normalizer.Form.NFKC)
                .lowercase(Locale.ROOT)
            normalizedSegment.forEach {
                normalizedBuilder.append(it)
                originalStarts += index
                originalEnds += index + 1
            }
        }
        return IndexedNormalizedText(
            normalizedText = normalizedBuilder.toString(),
            originalStarts = originalStarts.toIntArray(),
            originalEnds = originalEnds.toIntArray(),
        )
    }

    data class IndexedNormalizedText(
        val normalizedText: String,
        val originalStarts: IntArray,
        val originalEnds: IntArray,
    )

    private val WHITESPACE_REGEX = "\\s+".toRegex()
}
