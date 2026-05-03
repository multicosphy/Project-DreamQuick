package com.dreamquick.core.audio.api

interface AudioPlayer {
    suspend fun play(fileId: String)
    suspend fun stop()
}
