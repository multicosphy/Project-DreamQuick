package com.dreamquick.core.audio

import android.content.Context
import android.media.MediaPlayer
import com.dreamquick.core.domain.playback.AudioPlaybackController
import com.dreamquick.core.model.playback.PlaybackState
import com.dreamquick.core.model.playback.PlaybackStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class MediaPlayerAudioPlaybackController(
    private val context: Context,
) : AudioPlaybackController {
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlaybackStatus())

    private var mediaPlayer: MediaPlayer? = null
    private var preparedUri: String? = null
    private var progressJob: Job? = null

    override suspend fun prepare(uri: String) = withContext(Dispatchers.Main.immediate) {
        if (preparedUri == uri && mediaPlayer != null && _state.value.playbackState != PlaybackState.ERROR) {
            val currentPlayer = mediaPlayer ?: return@withContext
            _state.value = _state.value.copy(
                playbackState = when {
                    currentPlayer.isPlaying -> PlaybackState.PLAYING
                    _state.value.playbackState == PlaybackState.COMPLETED -> PlaybackState.COMPLETED
                    else -> PlaybackState.READY
                },
                durationMs = currentPlayer.duration.toLong().coerceAtLeast(0L),
                positionMs = currentPlayer.currentPosition.toLong().coerceAtLeast(0L),
                errorMessage = null,
            )
            return@withContext
        }

        val audioFile = File(uri)
        if (!audioFile.exists()) {
            releaseInternal(resetState = false)
            _state.value = PlaybackStatus(
                playbackState = PlaybackState.ERROR,
                errorMessage = "音频文件不存在或无法访问",
            )
            return@withContext
        }

        releaseInternal(resetState = false)
        _state.value = PlaybackStatus(playbackState = PlaybackState.PREPARING)

        val player = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            MediaPlayer(context)
        } else {
            @Suppress("DEPRECATION")
            MediaPlayer()
        }
        mediaPlayer = player
        preparedUri = uri

        try {
            suspendCancellableCoroutine<Unit> { continuation ->
                player.setOnPreparedListener {
                    if (continuation.isActive) continuation.resume(Unit)
                }
                player.setOnCompletionListener {
                    stopProgressUpdates()
                    _state.value = _state.value.copy(
                        playbackState = PlaybackState.COMPLETED,
                        positionMs = player.duration.toLong().coerceAtLeast(0L),
                        durationMs = player.duration.toLong().coerceAtLeast(0L),
                        errorMessage = null,
                    )
                }
                player.setOnErrorListener { _, _, _ ->
                    stopProgressUpdates()
                    _state.value = _state.value.copy(
                        playbackState = PlaybackState.ERROR,
                        errorMessage = "音频播放失败",
                    )
                    if (continuation.isActive) {
                        continuation.resumeWithException(IllegalStateException("Audio playback failed."))
                    }
                    true
                }
                player.reset()
                player.setDataSource(uri)
                player.prepareAsync()
            }

            _state.value = PlaybackStatus(
                playbackState = PlaybackState.READY,
                durationMs = player.duration.toLong().coerceAtLeast(0L),
                positionMs = 0L,
                errorMessage = null,
            )
        } catch (throwable: Throwable) {
            releaseInternal(resetState = false)
            _state.value = PlaybackStatus(
                playbackState = PlaybackState.ERROR,
                errorMessage = throwable.message ?: "音频准备失败",
            )
        }
    }

    override suspend fun play() = withContext(Dispatchers.Main.immediate) {
        val player = mediaPlayer
        if (player == null) {
            _state.value = PlaybackStatus(
                playbackState = PlaybackState.ERROR,
                errorMessage = "当前没有可播放的音频",
            )
            return@withContext
        }
        if (_state.value.playbackState == PlaybackState.COMPLETED) {
            player.seekTo(0)
        }
        player.start()
        _state.value = _state.value.copy(
            playbackState = PlaybackState.PLAYING,
            durationMs = player.duration.toLong().coerceAtLeast(0L),
            positionMs = player.currentPosition.toLong().coerceAtLeast(0L),
            errorMessage = null,
        )
        startProgressUpdates()
    }

    override suspend fun pause() = withContext(Dispatchers.Main.immediate) {
        val player = mediaPlayer ?: return@withContext
        if (player.isPlaying) {
            player.pause()
        }
        stopProgressUpdates()
        _state.value = _state.value.copy(
            playbackState = PlaybackState.PAUSED,
            positionMs = player.currentPosition.toLong().coerceAtLeast(0L),
            durationMs = player.duration.toLong().coerceAtLeast(0L),
        )
    }

    override suspend fun seekTo(positionMs: Long) = withContext(Dispatchers.Main.immediate) {
        val player = mediaPlayer ?: return@withContext
        player.seekTo(positionMs.coerceAtLeast(0L).toInt())
        _state.value = _state.value.copy(
            positionMs = player.currentPosition.toLong().coerceAtLeast(0L),
            durationMs = player.duration.toLong().coerceAtLeast(0L),
        )
    }

    override suspend fun stop() = withContext(Dispatchers.Main.immediate) {
        val player = mediaPlayer ?: return@withContext
        if (player.isPlaying) {
            player.pause()
        }
        player.seekTo(0)
        stopProgressUpdates()
        _state.value = _state.value.copy(
            playbackState = PlaybackState.READY,
            positionMs = 0L,
            durationMs = player.duration.toLong().coerceAtLeast(0L),
            errorMessage = null,
        )
    }

    override fun release() {
        controllerScope.launch {
            releaseInternal(resetState = true)
        }
    }

    override fun currentPosition(): Long {
        return mediaPlayer?.currentPosition?.toLong()?.coerceAtLeast(0L) ?: 0L
    }

    override fun duration(): Long {
        return mediaPlayer?.duration?.toLong()?.coerceAtLeast(0L) ?: 0L
    }

    override fun stateFlow(): StateFlow<PlaybackStatus> = _state.asStateFlow()

    private fun startProgressUpdates() {
        stopProgressUpdates()
        progressJob = controllerScope.launch {
            while (true) {
                val player = mediaPlayer ?: break
                if (!player.isPlaying) break
                _state.value = _state.value.copy(
                    playbackState = PlaybackState.PLAYING,
                    positionMs = player.currentPosition.toLong().coerceAtLeast(0L),
                    durationMs = player.duration.toLong().coerceAtLeast(0L),
                    errorMessage = null,
                )
                delay(250L)
            }
        }
    }

    private fun stopProgressUpdates() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun releaseInternal(resetState: Boolean) {
        stopProgressUpdates()
        mediaPlayer?.release()
        mediaPlayer = null
        preparedUri = null
        if (resetState) {
            _state.value = PlaybackStatus()
        }
    }
}
