package com.dreamquick.core.audio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Pcm16AudioConverterTest {
    @Test fun `invalid metadata and incomplete pcm frames are rejected`() {
        kotlin.test.assertFailsWith<IllegalArgumentException> {
            convertPcm16ToMonoFloatSamples(byteArrayOf(1, 0), 0, 16000, 16000)
        }
        kotlin.test.assertFailsWith<IllegalArgumentException> {
            convertPcm16ToMonoFloatSamples(byteArrayOf(1), 1, 16000, 16000)
        }
    }
    @Test
    fun `converts stereo pcm to mono without retaining an intermediate short array`() {
        val pcm = pcmBytes(32767, -32768, 0, 0)

        val samples = convertPcm16ToMonoFloatSamples(
            pcmBytes = pcm,
            channelCount = 2,
            sourceSampleRate = 16_000,
            targetSampleRate = 16_000,
        )

        assertEquals(2, samples.size)
        assertTrue(samples[0] in -0.001f..0.001f)
        assertTrue(samples[1] in -0.001f..0.001f)
    }

    @Test
    fun `resamples directly into the target length`() {
        val pcm = pcmBytes(0, 16_384, 32_768, 16_384)

        val samples = convertPcm16ToMonoFloatSamples(
            pcmBytes = pcm,
            channelCount = 1,
            sourceSampleRate = 4,
            targetSampleRate = 2,
        )

        assertEquals(2, samples.size)
        assertEquals(0f, samples[0])
        assertTrue(samples[1] in 0.99f..1.0f)
    }

    private fun pcmBytes(vararg samples: Int): ByteArray {
        return samples.flatMap { sample ->
            val value = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            listOf((value and 0xff).toByte(), ((value ushr 8) and 0xff).toByte())
        }.toByteArray()
    }
}
