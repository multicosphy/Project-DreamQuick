package com.dreamquick.core.audio

import com.dreamquick.core.domain.transcript.SpeechPause

/**
 * Paraformer reports token starts. A long vowel can separate two starts just as much
 * as a silence. Only suggest a break if both the text alignment and PCM agree.
 */
internal fun speechPauses(
    text: String,
    tokens: Array<String>,
    timestamps: FloatArray,
    samples: FloatArray,
    sampleRate: Int,
): List<SpeechPause> {
    if (tokens.size != timestamps.size || sampleRate < 50) return emptyList()
    val pauses = mutableListOf<SpeechPause>()
    var offset = 0
    var previous = 0
    for ((i, token) in tokens.withIndex()) {
        val time = timestamps[i]
        if (!time.isFinite() || time < 0) return emptyList()
        val position = (time * sampleRate).toInt()
        if (position !in previous..samples.size) return emptyList()
        val piece = token.removeSuffix("@@").removePrefix("▁").trim()
        while (offset < text.length && text[offset].isWhitespace()) offset++
        if (piece.isEmpty() || !text.regionMatches(offset, piece, 0, piece.length, ignoreCase = true)) {
            // Some recognizers rewrite numbers or omit special tokens. Never guess their offsets.
            return emptyList()
        }
        if (i > 0 && !tokens[i - 1].endsWith("@@") && position - previous >= sampleRate / 2) {
            val quietMs = longestQuietInterval(samples, previous, position, sampleRate / 50)
            if (quietMs >= 360) pauses += SpeechPause(offset, quietMs)
        }
        previous = position
        offset += piece.length
    }
    return if (offset == text.length) pauses else emptyList()
}

private fun longestQuietInterval(samples: FloatArray, start: Int, end: Int, frame: Int): Int {
    // Twenty millisecond frames, relative to the nearby speech level to accommodate quiet voices.
    val power = FloatArray((end - start) / frame)
    var i = start
    for (index in power.indices) {
        var energy = 0f
        repeat(frame) {
            val value = samples[i++]
            energy += value * value
        }
        power[index] = energy / frame
    }
    val threshold = (power.maxOrNull() ?: return 0) * 0.01f
    var quiet = 0
    var longest = 0
    for (energy in power) {
        quiet = if (energy < threshold) quiet + 20 else 0
        longest = maxOf(longest, quiet)
    }
    return longest
}
