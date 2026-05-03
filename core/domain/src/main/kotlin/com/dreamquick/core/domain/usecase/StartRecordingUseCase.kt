package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.recorder.AudioRecorder

class StartRecordingUseCase(
    private val audioRecorder: AudioRecorder,
) {
    suspend operator fun invoke(): Long {
        val recordedAt = System.currentTimeMillis()
        audioRecorder.start()
        return recordedAt
    }
}
