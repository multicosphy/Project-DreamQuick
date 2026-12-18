package com.dreamquick.core.audio

import com.dreamquick.core.model.asr.AsrFailureReason
import java.nio.ByteBuffer
import kotlinx.coroutines.CancellationException
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.test.*

class StreamingPcm16ConverterTest {
    @Test fun arbitraryByteSplitsMatchIndependentBatchInterpolation() {
        val random = Random(20260916)
        for (channels in 1..2) {
            val samples = ShortArray(2003 * channels) { (random.nextInt(65536) - 32768).toShort() }
            val bytes = ByteBuffer.allocate(samples.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
                samples.forEach { putShort(it) }
            }.array()
            for ((source, target) in listOf(44100 to 16000, 48000 to 16000, 8000 to 16000, 4 to 2)) {
                val expected = reference(samples, channels, source, target)
                for (chunkSize in listOf(1, 3, 8, 257, 4096)) {
                    val converter = StreamingPcm16Converter(channels, source, target)
                    for (offset in bytes.indices step chunkSize) {
                        converter.accept(ByteBuffer.wrap(bytes, offset, minOf(chunkSize, bytes.size - offset)))
                    }
                    val actual = converter.finish()
                    assertEquals(expected.size, actual.size)
                    actual.indices.forEach { assertEquals(expected[it], actual[it], 0.00001f, "$channels/$source/$target/$chunkSize/$it") }
                }
            }
        }
    }

    @Test fun durationAndSampleBudgetsFailBeforeUnboundedAccumulation() {
        val duration = StreamingPcm16Converter(1, 10, 10, maxDurationMs = 100L)
        assertEquals(AsrFailureReason.AudioTooLong, assertFailsWith<AsrProcessingException> {
            duration.accept(ByteBuffer.wrap(ByteArray(4)))
        }.reason)
        val samples = StreamingPcm16Converter(1, 10, 10, maxSampleBytes = 4)
        assertEquals(AsrFailureReason.AudioResourceLimitExceeded, assertFailsWith<AsrProcessingException> {
            samples.accept(ByteBuffer.wrap(ByteArray(6)))
        }.reason)
        val exact = StreamingPcm16Converter(1, 10, 10, maxDurationMs = 100L, maxSampleBytes = 4)
        exact.accept(ByteBuffer.wrap(byteArrayOf(0, 0)))
        assertEquals(1, exact.finish().size)
    }

    @Test fun finalRoundingDoesNotRejectValidDataAtExactBudget() {
        val converter = StreamingPcm16Converter(1, 5, 2, maxSampleBytes = 8)
        converter.accept(ByteBuffer.wrap(ByteArray(12)))
        assertEquals(2, converter.finish().size)
    }

    @Test fun incompleteStereoFrameIsNotSilentlyTruncated() {
        val converter = StreamingPcm16Converter(2, 16000, 16000)
        converter.accept(ByteBuffer.wrap(ByteArray(3)))
        assertFailsWith<IllegalArgumentException> { converter.finish() }
    }

    @Test fun cancellationIsCheckedDuringInputAndFinalCopy() {
        var checks = 0
        val converter = StreamingPcm16Converter(1, 16000, 16000, checkpoint = {
            if (++checks == 4) throw CancellationException("cancel")
        })
        assertFailsWith<CancellationException> { converter.accept(ByteBuffer.wrap(ByteArray(20_000))) }
        var cancelled = false
        val finishing = StreamingPcm16Converter(1, 16000, 16000, checkpoint = {
            if (cancelled) throw CancellationException("cancel finish")
        })
        finishing.accept(ByteBuffer.wrap(ByteArray(8)))
        cancelled = true
        assertFailsWith<CancellationException> { finishing.finish() }
    }

    @Test fun defaultBudgetAllowsTenMinutesOfTargetSamplesWithoutAllocatingThem() {
        val config = SherpaOnnxEngineConfig()
        assertTrue(config.maxAudioDurationMs * config.sampleRate / 1000L * 4 <= config.maxDecodedSampleBytes)
        assertFailsWith<IllegalArgumentException> { config.copy(sampleRate = 0) }
        assertFailsWith<IllegalArgumentException> { config.copy(decodeTimeoutMs = 1L) }
    }

    private fun reference(samples: ShortArray, channels: Int, source: Int, target: Int): FloatArray {
        val frames = samples.size / channels
        val mono = FloatArray(frames) { frame -> (0 until channels).sumOf { samples[frame * channels + it].toDouble() / 32768 } .toFloat() / channels }
        val ratio = target.toDouble() / source
        return FloatArray((frames * ratio).roundToInt().coerceAtLeast(1)) { index ->
            val position = index / ratio
            val left = position.toInt().coerceIn(0, frames - 1)
            val right = (left + 1).coerceAtMost(frames - 1)
            mono[left] + (mono[right] - mono[left]) * (position - left).toFloat()
        }
    }
}
