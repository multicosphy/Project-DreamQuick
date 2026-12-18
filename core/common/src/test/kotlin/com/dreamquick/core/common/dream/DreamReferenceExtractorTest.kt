package com.dreamquick.core.common.dream

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DreamReferenceExtractorTest {
    @Test
    fun extractsOnlyMarkersPresentInTextWithSourceMetadata() {
        val candidates = extractDreamReferenceCandidates("我在房间里被追赶，醒来后很紧张。")

        assertEquals(3, candidates.size)
        assertTrue(candidates.any { it.referenceId == "continuity-place" && it.type == "scene" })
        assertTrue(candidates.any { it.referenceId == "continuity-threat" && it.type == "motif" })
        assertTrue(candidates.any { it.referenceId == "dream-emotion-fear" && it.type == "emotion" })
        assertTrue(candidates.all { it.confirmed.not() && it.evidenceLevel != null && it.explanation != null })
    }

    @Test
    fun doesNotInjectFixedTagsWhenTextHasNoKnownMarker() {
        assertTrue(extractDreamReferenceCandidates("一段没有词典条目的文字").isEmpty())
    }

    @Test
    fun reflectionHasFiveSafeSectionsAndExplicitTrendGate() {
        val reflection = buildDreamReflection(
            extractDreamReferenceCandidates("我在房间里被追赶。"),
        )

        assertEquals(
            listOf("observed", "possible_context", "questions", "recent_trend", "next_step"),
            reflection.sections.map { it.id },
        )
        assertTrue(reflection.sections.single { it.id == "recent_trend" }.body.contains("至少需要 3 条"))
        assertTrue(reflection.disclaimer.contains("不是固定释义"))
    }

    @Test
    fun recentTrendRequiresThreeConfirmedRecordsAndStaysDescriptive() {
        val reflection = buildDreamReflection(emptyList())
        val trend = reflection.withRecentDreamTrend(
            listOf(
                listOf(candidate("房间")),
                listOf(candidate("房间")),
                listOf(candidate("被追赶")),
            ),
        )

        val body = trend.sections.single { it.id == "recent_trend" }.body
        assertTrue(body.contains("房间（2次）"))
        assertTrue(body.contains("描述性统计"))
    }

    private fun candidate(value: String) = com.dreamquick.core.model.ai.AiCandidateTag(
        value = value,
        type = "motif",
        confidence = 0f,
        sourceSpanStart = null,
        sourceSpanEnd = null,
        confirmed = true,
    )
}
