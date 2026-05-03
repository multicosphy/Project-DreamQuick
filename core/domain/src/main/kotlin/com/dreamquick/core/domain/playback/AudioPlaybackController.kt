package com.dreamquick.core.domain.playback

import com.dreamquick.core.model.playback.PlaybackStatus
import kotlinx.coroutines.flow.StateFlow

interface AudioPlaybackController {
    suspend fun prepare(uri: String)

    suspend fun play()

    suspend fun pause()

    suspend fun seekTo(positionMs: Long)

    suspend fun stop()

    fun release()

    fun currentPosition(): Long

    fun duration(): Long

    fun stateFlow(): StateFlow<PlaybackStatus>
}
