package com.dreamquick.core.audio

import com.dreamquick.core.model.lexicon.LexiconCategory
import com.dreamquick.core.model.lexicon.UserLexiconItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RuleBasedLexiconCorrectorTest {
    private val corrector = RuleBasedLexiconCorrector()

    @Test
    fun `matches longer alias before shorter alias`() {
        val result = corrector.correct(
            rawText = "我去了上海交大然后回家",
            lexicon = listOf(
                item("上海", listOf("上海")),
                item("上海交通大学", listOf("上海交大", "上海交通大学")),
            ),
        )

        assertEquals("我去了上海交通大学然后回家", result.correctedText)
        assertEquals(1, result.appliedReplacements.size)
    }

    @Test
    fun `applies multiple aliases and keeps raw text outside matches`() {
        val result = corrector.correct(
            rawText = "我梦见了北大和人工智囊",
            lexicon = listOf(
                item("北京大学", listOf("北大")),
                item("人工智能", listOf("人工智囊")),
            ),
        )

        assertEquals("我梦见了北京大学和人工智能", result.correctedText)
        assertEquals(2, result.appliedReplacements.size)
        assertEquals("北大", result.appliedReplacements[0].from)
        assertEquals("北京大学", result.appliedReplacements[0].to)
    }

    @Test
    fun `ignores disabled items and aliases equal to phrase`() {
        val result = corrector.correct(
            rawText = "梦境速记和错误词",
            lexicon = listOf(
                item("梦境速记", listOf("梦境速记")),
                item("正确词", listOf("错误词"), enabled = false),
            ),
        )

        assertEquals("梦境速记和错误词", result.correctedText)
        assertTrue(result.appliedReplacements.isEmpty())
    }

    private fun item(
        phrase: String,
        aliases: List<String>,
        enabled: Boolean = true,
    ) = UserLexiconItem(
        id = phrase,
        phrase = phrase,
        normalizedPhrase = phrase,
        aliases = aliases,
        category = LexiconCategory.CUSTOM,
        enabled = enabled,
        weight = 1.0f,
        createdAt = 1L,
        updatedAt = 1L,
    )
}
