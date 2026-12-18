package com.dreamquick.core.audio

import com.dreamquick.core.model.asr.AsrFailureReason
import java.nio.ByteBuffer
import kotlin.math.roundToLong

/** Retains target samples, never the complete source PCM. Buffers may split a sample or stereo frame. */
internal class StreamingPcm16Converter(
    val channelCount: Int,
    val sourceSampleRate: Int,
    private val targetSampleRate: Int,
    maxDurationMs: Long = 600_000L,
    maxSampleBytes: Int = 40 * 1024 * 1024,
    private val checkpoint: () -> Unit = {},
) {
    private val maxFrames: Long
    private val maxSamples: Int
    private val frame: ByteArray
    private var frameBytes = 0
    private var frames = 0L
    private var previous = 0f
    private var sampleCount = 0
    private val chunks = mutableListOf<FloatArray>()
    private var finished = false

    init {
        require(channelCount in 1..2 && sourceSampleRate in 1..192_000 && targetSampleRate in 1..192_000)
        require(maxDurationMs in 1..(Long.MAX_VALUE / sourceSampleRate) && maxSampleBytes >= 4)
        maxFrames = maxDurationMs * sourceSampleRate / 1000L
        maxSamples = maxSampleBytes / 4
        frame = ByteArray(channelCount * 2)
    }

    fun accept(bytes: ByteBuffer) {
        check(!finished)
        checkpoint()
        while (bytes.hasRemaining()) {
            frame[frameBytes++] = bytes.get()
            if (frameBytes != frame.size) continue
            frameBytes = 0
            if (frames >= maxFrames) throw AsrProcessingException(AsrFailureReason.AudioTooLong, "AUDIO_DURATION_LIMIT_EXCEEDED")
            if (frames % CHUNK_SIZE == 0L) checkpoint()
            var mono = 0f
            for (channel in 0 until channelCount) {
                val offset = channel * 2
                val unsigned = (frame[offset].toInt() and 255) or ((frame[offset + 1].toInt() and 255) shl 8)
                mono += unsigned.toShort().toFloat() / 32768f
            }
            mono /= channelCount
            val index = frames++
            while (sampleCount.toDouble() * sourceSampleRate / targetSampleRate <= index) {
                val position = sampleCount.toDouble() * sourceSampleRate / targetSampleRate
                val fraction = (position - (index - 1)).toFloat().coerceIn(0f, 1f)
                append(if (index == 0L) mono else previous + (mono - previous) * fraction)
            }
            previous = mono
        }
    }

    fun finish(): FloatArray {
        check(!finished)
        checkpoint()
        require(frameBytes == 0) { "Incomplete PCM frame." }
        finished = true
        if (frames == 0L) return FloatArray(0)
        val length = (frames.toDouble() * targetSampleRate / sourceSampleRate).roundToLong().coerceAtLeast(1L)
        if (length > maxSamples) resourceLimit()
        while (sampleCount < length) append(previous)
        val output = FloatArray(length.toInt())
        var offset = 0
        for (chunk in chunks) {
            checkpoint()
            val count = minOf(chunk.size, output.size - offset)
            if (count <= 0) break
            chunk.copyInto(output, offset, 0, count)
            offset += count
        }
        chunks.clear()
        return output
    }

    private fun append(value: Float) {
        // One lookahead sample can be discarded when final output length is rounded down.
        if (sampleCount.toLong() >= maxSamples.toLong() + 1) resourceLimit()
        if (sampleCount % CHUNK_SIZE == 0) {
            checkpoint()
            chunks += FloatArray(minOf(CHUNK_SIZE, maxSamples + 1 - sampleCount))
        }
        chunks[sampleCount / CHUNK_SIZE][sampleCount % CHUNK_SIZE] = value
        sampleCount++
    }

    private fun resourceLimit(): Nothing =
        throw AsrProcessingException(AsrFailureReason.AudioResourceLimitExceeded, "AUDIO_SAMPLE_BUDGET_EXCEEDED")

    private companion object { const val CHUNK_SIZE = 4096 }
}

internal fun convertPcm16ToMonoFloatSamples(
    pcmBytes: ByteArray,
    channelCount: Int,
    sourceSampleRate: Int,
    targetSampleRate: Int,
): FloatArray = StreamingPcm16Converter(channelCount, sourceSampleRate, targetSampleRate).run {
    accept(ByteBuffer.wrap(pcmBytes))
    finish()
}
