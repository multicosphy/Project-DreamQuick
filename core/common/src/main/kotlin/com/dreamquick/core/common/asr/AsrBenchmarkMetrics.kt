package com.dreamquick.core.common.asr

import java.text.Normalizer
import java.util.Locale

data class AsrBenchmarkSample(
    val id: String,
    val referenceText: String,
    val hypothesisText: String,
    val audioDurationMs: Long,
    val elapsedMs: Long,
    val failed: Boolean = false,
    val timedOut: Boolean = false,
    val domainTerms: Set<String> = emptySet(),
)

data class AsrBenchmarkSummary(
    val sampleCount: Int,
    val failureRate: Double,
    val timeoutRate: Double,
    val characterErrorRate: Double?,
    val domainTermRecall: Double?,
    val realTimeFactor: Double?,
    val emptyReferenceHallucinationCount: Int = 0,
)

object AsrBenchmarkMetrics {
    fun summarize(
        samples: List<AsrBenchmarkSample>,
        domainTerms: Set<String> = emptySet(),
    ): AsrBenchmarkSummary {
        require(samples.map { it.id }.distinct().size == samples.size) { "Duplicate sample ids." }
        require(samples.all { it.id.isNotBlank() && it.audioDurationMs > 0 && it.elapsedMs >= 0 }) { "Invalid sample metadata." }
        require((domainTerms + samples.flatMap { it.domainTerms }).all { normalizeForCer(it).isNotBlank() }) { "Empty domain term." }
        if (samples.isEmpty()) return AsrBenchmarkSummary(0, 0.0, 0.0, null, null, null)

        val references = samples.map { normalizeForCer(it.referenceText) }
        val hypotheses = samples.map { if (it.failed || it.timedOut) "" else normalizeForCer(it.hypothesisText) }
        val referenceLength = references.sumOf { it.codePointCount(0, it.length) }
        val editDistance = references.indices.sumOf { characterEditDistance(references[it], hypotheses[it]) }
        var expected = 0
        var recalled = 0
        samples.indices.forEach { index ->
            (samples[index].domainTerms + domainTerms).map(::normalizeForCer).toSet().forEach { term ->
                val count = occurrences(references[index], term)
                expected += count
                recalled += minOf(count, occurrences(hypotheses[index], term))
            }
        }
        return AsrBenchmarkSummary(
            sampleCount = samples.size,
            failureRate = samples.count { it.failed || it.timedOut }.toDouble() / samples.size,
            timeoutRate = samples.count { it.timedOut }.toDouble() / samples.size,
            characterErrorRate = if (referenceLength == 0) null else editDistance.toDouble() / referenceLength,
            domainTermRecall = if (expected == 0) null else recalled.toDouble() / expected,
            realTimeFactor = samples.sumOf { it.elapsedMs }.toDouble() / samples.sumOf { it.audioDurationMs },
            emptyReferenceHallucinationCount = references.indices.count { references[it].isEmpty() && hypotheses[it].isNotEmpty() },
        )
    }

    fun normalizeForCer(text: String): String {
        val points = normalizedPoints(text)
        return buildString { points.indices.forEach { if (!ignored(points, it)) appendCodePoint(points[it]) } }
    }

    // Boundary locations are comparable only when lexical content is identical.
    fun sentenceBoundaryF1(reference: String, hypothesis: String): Double? {
        if (normalizeForCer(reference) != normalizeForCer(hypothesis)) return null
        val expected = boundaries(reference)
        val predicted = boundaries(hypothesis)
        if (expected.isEmpty() && predicted.isEmpty()) return null
        return 2.0 * expected.intersect(predicted).size / (expected.size + predicted.size)
    }

    private fun boundaries(text: String): Set<Int> {
        val points = normalizedPoints(text)
        var position = 0
        return buildSet {
            points.indices.forEach { index ->
                if (!ignored(points, index)) position++
                else if (points[index] in SENTENCE_ENDINGS && position > 0) add(position)
            }
        }
    }

    private fun normalizedPoints(text: String) =
        Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT).codePoints().toArray()

    private fun ignored(points: IntArray, index: Int): Boolean {
        val point = points[index]
        if (Character.isWhitespace(point) || Character.isSpaceChar(point)) return true
        // Keep decimal/time/identifier separators: 3.14, 07:30 and A.12 must not score as 314, 0730 or A12.
        if (point == '.'.code || point == ':'.code) {
            val left = points.getOrNull(index - 1)
            val right = points.getOrNull(index + 1)
            if (left != null && right != null && asciiWord(left) && asciiWord(right)) return false
        }
        return point in SENTENCE_PUNCTUATION
    }

    private fun asciiWord(point: Int) = point in 'a'.code..'z'.code || point in '0'.code..'9'.code || point == '_'.code

    private fun occurrences(text: String, term: String): Int {
        var count = 0
        var start = 0
        while (true) {
            val index = text.indexOf(term, start)
            if (index < 0) return count
            count++
            start = index + term.length
        }
    }

    fun characterEditDistance(reference: String, hypothesis: String): Int {
        val referencePoints = reference.codePoints().toArray()
        val hypothesisPoints = hypothesis.codePoints().toArray()
        var previous = IntArray(hypothesisPoints.size + 1) { it }
        for (i in referencePoints.indices) {
            val current = IntArray(hypothesisPoints.size + 1)
            current[0] = i + 1
            for (j in hypothesisPoints.indices) {
                current[j + 1] = minOf(current[j] + 1, previous[j + 1] + 1,
                    previous[j] + if (referencePoints[i] == hypothesisPoints[j]) 0 else 1)
            }
            previous = current
        }
        return previous.last()
    }

    private val SENTENCE_PUNCTUATION = "，。！？；：、,.!?;:\"“”‘’()[]【】".codePoints().toArray().toSet()
    private val SENTENCE_ENDINGS = "。.!?".codePoints().toArray().toSet()
}
