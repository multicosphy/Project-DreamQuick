package com.dreamquick.core.audio

import com.dreamquick.core.domain.transcript.SpeechPause
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpeechPausesTest {
    private val processor = DefaultTextPostProcessor(RuleBasedPunctuationRestorer())

    @Test fun `a long vowel alone never signals a break`() {
        val text = "我看见了月亮"
        val tokens = text.map { it.toString() }.toTypedArray()
        val timing = floatArrayOf(0f, .1f, .2f, .3f, 1.4f, 1.5f)
        val audio = FloatArray(2_000) { 0.02f }
        assertTrue(speechPauses(text, tokens, timing, audio, 1_000).isEmpty())
        audio.fill(0.0001f, 500, 1_400)
        assertEquals(listOf(SpeechPause(4, 900)), speechPauses(text, tokens, timing, audio, 1_000))
    }

    @Test fun `align on the original string including whitespace and subword tokens`() {
        val text = "看到了一座城堡   yesterday the gate was closed"
        val tokens = arrayOf("看", "到", "了", "一", "座", "城", "堡", "ye@@", "ster@@", "day", "the", "gate", "was", "closed")
        val timing = floatArrayOf(0f, .1f, .2f, .3f, .4f, .5f, .6f, 1.8f, 2.6f, 2.8f, 3f, 3.2f, 3.4f, 3.6f)
        val audio = FloatArray(4_000) { 0.2f }
        audio.fill(0f, 800, 1_800)
        audio.fill(0f, 2_000, 2_600)
        val pauses = speechPauses(text, tokens, timing, audio, 1_000)
        assertEquals(listOf(SpeechPause(text.indexOf("yesterday"), 1_000)), pauses)
        assertEquals("看到了一座城堡。yesterday the gate was closed.", processor.process(text, pauses))
    }

    @Test fun `unusable or misaligned timestamps leave the text-only path available`() {
        val samples = FloatArray(2_000)
        val words = arrayOf("one", "two")
        for (times in listOf(floatArrayOf(), floatArrayOf(0f), floatArrayOf(0f, Float.NaN),
            floatArrayOf(1f, 0f), floatArrayOf(0f, 3f))) {
            assertTrue(speechPauses("one two", words, times, samples, 1_000).isEmpty())
        }
        assertTrue(speechPauses("one 2", words, floatArrayOf(0f, 1.5f), samples, 1_000).isEmpty())
    }

    @Test fun `pauses distinguish clauses sentences and new paragraphs without changing raw wording`() {
        val text = "远处有一个渡口河面上有雾一条船开过来天已经亮了"
        val pauses = listOf(
            SpeechPause(text.indexOf("河面"), 450),
            SpeechPause(text.indexOf("一条船"), 820),
            SpeechPause(text.indexOf("天已"), 1_500),
        )
        val processed = processor.process(text, pauses)
        assertEquals("远处有一个渡口，河面上有雾。一条船开过来。\n\n天已经亮了。", processed)
        assertEquals(processed, processor.process(processed))
    }

    @Test fun `a breath within negation decimals names or subwords must not split them`() {
        val raw = "我听见有人说不要去3.14号门找Mary Ann"
        val hints = listOf("要去", "14号", "ary", "Ann").map { SpeechPause(raw.indexOf(it), 1_000) }
        assertEquals("$raw。", processor.process(raw, hints))
    }
}
