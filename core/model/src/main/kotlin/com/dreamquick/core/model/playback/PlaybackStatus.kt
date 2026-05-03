package com.dreamquick.core.model.playback

data class PlaybackStatus(
    val playbackState: PlaybackState = PlaybackState.IDLE,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val errorMessage: String? = null,
)
