package com.dreamquick.core.domain.recorder

import com.dreamquick.core.model.audio.DreamAudioAsset

interface AudioRecorder : AutoCloseable {
    suspend fun start(): Long

    suspend fun stop(): DreamAudioAsset

    // A peak is observational. Absence of a meter never prevents recording or saving.
    suspend fun readPeakAmplitude(): Int? = null

    fun cancel()

    // Release the microphone without discarding the durable recovery ticket or audio.
    fun interrupt()

    override fun close() {
        interrupt()
    }
}
