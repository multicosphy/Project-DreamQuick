package com.dreamquick.core.common.lexicon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LexiconTextNormalizerTest {
    @Test
    fun `normalizes whitespace unicode width and latin case in one key`() {
        assertEquals("abc 测试", LexiconTextNormalizer.normalizeKey("  ＡＢＣ\t测试  "))
    }

    @Test
    fun `removes aliases that cannot produce a correction`() {
        val aliases = LexiconTextNormalizer.prepareAliasesForStorage(
            phrase = "梦境速记",
            aliases = listOf(" 梦境速记 ", "梦境 速记", "mengjing", "mengjing"),
        )

        assertEquals(listOf("梦境 速记", "mengjing"), aliases)
    }

    @Test
    fun `builds original position mapping for normalized text`() {
        val indexed = LexiconTextNormalizer.buildIndexedNormalizedText("Ａb")

        assertEquals("ab", indexed.normalizedText)
        assertTrue(indexed.originalStarts.contentEquals(intArrayOf(0, 1)))
        assertTrue(indexed.originalEnds.contentEquals(intArrayOf(1, 2)))
    }
}
