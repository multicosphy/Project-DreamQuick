package com.dreamquick.core.audio

import com.dreamquick.core.common.lexicon.LexiconTextNormalizer
import com.dreamquick.core.domain.transcript.LexiconCorrector
import com.dreamquick.core.model.lexicon.AppliedReplacement
import com.dreamquick.core.model.lexicon.CorrectedTextResult
import com.dreamquick.core.model.lexicon.UserLexiconItem

class RuleBasedLexiconCorrector : LexiconCorrector {
    override fun correct(
        rawText: String,
        lexicon: List<UserLexiconItem>,
    ): CorrectedTextResult {
        if (rawText.isBlank()) {
            return CorrectedTextResult(correctedText = rawText)
        }

        val candidates = lexicon.asSequence()
            .filter { it.enabled }
            .flatMap { item ->
                LexiconTextNormalizer.prepareAliasesForStorage(
                    phrase = item.phrase,
                    aliases = item.aliases,
                ).asSequence().map { alias ->
                    AliasCandidate(
                        aliasKey = LexiconTextNormalizer.normalizeKey(alias),
                        replacement = item.phrase,
                    )
                }
            }
            .filter { it.aliasKey.isNotBlank() }
            .sortedWith(
                compareByDescending<AliasCandidate> { it.aliasKey.length }
                    .thenBy { it.aliasKey },
            )
            .toList()

        if (candidates.isEmpty()) {
            return CorrectedTextResult(correctedText = rawText)
        }

        val indexedText = LexiconTextNormalizer.buildIndexedNormalizedText(rawText)
        if (indexedText.normalizedText.isBlank()) {
            return CorrectedTextResult(correctedText = rawText)
        }

        val replacements = mutableListOf<AppliedReplacement>()
        val output = StringBuilder()
        var cursorOriginal = 0
        var index = 0

        while (index < indexedText.normalizedText.length) {
            val candidate = candidates.firstOrNull { match ->
                indexedText.normalizedText.startsWith(match.aliasKey, index)
            }

            if (candidate == null) {
                index += 1
                continue
            }

            val originalStart = indexedText.originalStarts[index]
            val originalEnd = indexedText.originalEnds[index + candidate.aliasKey.length - 1]
            if (originalStart < cursorOriginal) {
                index += 1
                continue
            }

            output.append(rawText.substring(cursorOriginal, originalStart))
            output.append(candidate.replacement)
            replacements.add(
                AppliedReplacement(
                    from = rawText.substring(originalStart, originalEnd),
                    to = candidate.replacement,
                    position = originalStart,
                ),
            )
            cursorOriginal = originalEnd
            index += candidate.aliasKey.length
        }

        output.append(rawText.substring(cursorOriginal))

        return CorrectedTextResult(
            correctedText = output.toString(),
            appliedReplacements = replacements,
        )
    }

    private data class AliasCandidate(
        val aliasKey: String,
        val replacement: String,
    )
}
