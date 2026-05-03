package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.playback.AudioPlaybackController

class PauseAudioUseCase(
    private val audioPlaybackController: AudioPlaybackController,
) {
    suspend operator fun invoke() {
        audioPlaybackController.pause()
    }
}
