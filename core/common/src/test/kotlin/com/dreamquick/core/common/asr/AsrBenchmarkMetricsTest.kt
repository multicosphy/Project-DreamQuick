package com.dreamquick.core.common.asr

import kotlin.test.Test
import kotlin.test.assertEquals

class AsrBenchmarkMetricsTest {
    @Test fun `numeric signs separators and negation remain measurable`() {
        for ((reference, hypothesis) in listOf("3.14" to "314", "07:30" to "0730", "-5" to "5", "我没有走" to "我走了")) {
            val result = AsrBenchmarkMetrics.summarize(listOf(AsrBenchmarkSample("a", reference, hypothesis, 1000L, 100L)))
            kotlin.test.assertTrue(result.characterErrorRate!! > 0)
        }
        assertEquals("3.14", AsrBenchmarkMetrics.normalizeForCer("３．１４"))
    }

    @Test fun `repeated term counts inside one sample cannot inflate recall`() {
        val result = AsrBenchmarkMetrics.summarize(listOf(AsrBenchmarkSample("a", "北京北京", "北京", 1000L, 100L, domainTerms = setOf("北京"))))
        assertEquals(0.5, result.domainTermRecall)
    }

    @Test fun `silence false positives are reported separately`() {
        val result = AsrBenchmarkMetrics.summarize(listOf(AsrBenchmarkSample("a", "", "谢谢", 1000L, 100L)))
        assertEquals(null, result.characterErrorRate)
        assertEquals(1, result.emptyReferenceHallucinationCount)
    }

    @Test fun `boundary score requires identical content and penalizes missing boundaries`() {
        assertEquals(1.0, AsrBenchmarkMetrics.sentenceBoundaryF1("我走了。后来醒了。", "我走了。后来醒了。"))
        assertEquals(2.0 / 3.0, AsrBenchmarkMetrics.sentenceBoundaryF1("我走了。后来醒了。", "我走了后来醒了。"))
        assertEquals(null, AsrBenchmarkMetrics.sentenceBoundaryF1("我没走。", "我走了。"))
        assertEquals(null, AsrBenchmarkMetrics.sentenceBoundaryF1("3.14", "3.14"))
    }

    @Test fun `invalid metadata and duplicate ids fail closed`() {
        val sample = AsrBenchmarkSample("a", "梦", "梦", 1000L, 100L)
        kotlin.test.assertFailsWith<IllegalArgumentException> { AsrBenchmarkMetrics.summarize(listOf(sample, sample)) }
        kotlin.test.assertFailsWith<IllegalArgumentException> { AsrBenchmarkMetrics.summarize(listOf(sample.copy(audioDurationMs = 0L))) }
        kotlin.test.assertFailsWith<IllegalArgumentException> { AsrBenchmarkMetrics.summarize(listOf(sample.copy(elapsedMs = -1L))) }
        kotlin.test.assertFailsWith<IllegalArgumentException> { AsrBenchmarkMetrics.summarize(listOf(sample), setOf("。")) }
    }
    @Test fun `cer excludes sentence punctuation but not numeric differences`() {
        val summary = AsrBenchmarkMetrics.summarize(listOf(AsrBenchmarkSample("a", "我没走，后来醒了。", "我没走后来醒了", 1000L, 100L)))
        assertEquals(0.0, summary.characterErrorRate)
    }

    @Test fun `empty dataset must not report perfect cer`() {
        assertEquals<Double?>(null, AsrBenchmarkMetrics.summarize(emptyList()).characterErrorRate)
    }

    @Test fun `failed output must not contribute successful term recall`() {
        val summary = AsrBenchmarkMetrics.summarize(listOf(AsrBenchmarkSample("a", "北京大学", "北京大学", 1000L, 100L, failed = true)), setOf("北京大学"))
        assertEquals(1.0, summary.characterErrorRate)
        assertEquals(0.0, summary.domainTermRecall)
    }
    @Test
    fun `summarizes cer terms speed and failure rates`() {
        val summary = AsrBenchmarkMetrics.summarize(
            samples = listOf(
                AsrBenchmarkSample("a", "北京大学", "北京大学", 1_000L, 2_000L),
                AsrBenchmarkSample("b", "人工智能", "", 2_000L, 1_000L, failed = true, timedOut = true),
            ),
            domainTerms = setOf("北京大学", "人工智能"),
        )

        assertEquals(2, summary.sampleCount)
        assertEquals(0.5, summary.failureRate)
        assertEquals(0.5, summary.timeoutRate)
        assertEquals(0.5, summary.domainTermRecall)
        assertEquals(1.0, summary.realTimeFactor)
    }

    @Test
    fun `uses unicode code points for edit distance`() {
        assertEquals(1, AsrBenchmarkMetrics.characterEditDistance("梦🙂", "梦🙃"))
    }

    @Test
    fun `counts repeated domain term occurrences instead of globally deduplicating terms`() {
        val summary = AsrBenchmarkMetrics.summarize(
            samples = listOf(
                AsrBenchmarkSample("a", "北京大学", "北京大学", 1_000L, 1_000L),
                AsrBenchmarkSample("b", "北京大学", "校园", 1_000L, 1_000L),
            ),
            domainTerms = setOf("北京大学"),
        )

        assertEquals(0.5, summary.domainTermRecall)
    }
}
