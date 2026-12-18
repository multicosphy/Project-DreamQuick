package com.dreamquick.core.common.dream

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DreamTextResolversTest {
    @Test
    fun `resolvePreferredTranscriptText prefers edited text`() {
        val result = resolvePreferredTranscriptText(
            editedText = "人工修正文",
            normalizedText = "词表纠正文",
            rawText = "原始转写",
        )

        assertEquals("人工修正文", result)
    }

    @Test
    fun `resolvePreferredTranscriptText falls back from blank edited to normalized then raw`() {
        assertEquals(
            "词表纠正文",
            resolvePreferredTranscriptText(
                editedText = "   ",
                normalizedText = "词表纠正文",
                rawText = "原始转写",
            ),
        )
        assertEquals(
            "原始转写",
            resolvePreferredTranscriptText(
                editedText = null,
                normalizedText = "",
                rawText = "原始转写",
            ),
        )
    }

    @Test
    fun `resolveDreamTitle prefers final title then ai title then recorded time`() {
        val recordedAt = 1_700_000_000_000L

        assertEquals(
            "用户标题",
            resolveDreamTitle(
                titleFinal = " 用户标题 ",
                titleAi = "AI 标题",
                recordedAt = recordedAt,
            ),
        )
        assertEquals(
            "AI 标题",
            resolveDreamTitle(
                titleFinal = " ",
                titleAi = "AI 标题",
                recordedAt = recordedAt,
            ),
        )
        assertTrue(
            resolveDreamTitle(
                titleFinal = null,
                titleAi = null,
                recordedAt = recordedAt,
            ).startsWith("记录于 "),
        )
    }

    @Test
    fun `resolveTranscriptQualityHints reports edited and punctuation state`() {
        val hints = resolveTranscriptQualityHints(
            editedText = "我梦见了一个陌生房间。",
            normalizedText = "我梦见了一个陌生房间",
            rawText = "我梦见了一个陌生房间",
        )

        assertTrue(hints.any { it.contains("用户编辑") })
        assertTrue(hints.none { it.contains("缺少明显句末标点") })
    }

    @Test
    fun `resolveTranscriptQualityHints reports short raw transcript risk`() {
        val hints = resolveTranscriptQualityHints(
            editedText = null,
            normalizedText = "",
            rawText = "梦",
        )

        assertTrue(hints.any { it.contains("较短") })
        assertTrue(hints.any { it.contains("原始 transcript") })
        assertTrue(hints.any { it.contains("缺少明显句末标点") })
    }
}
