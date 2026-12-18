package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.repository.AudioRepository
import com.dreamquick.core.model.audio.SourceAudioState

class DeleteSourceAudioUseCase(
    private val audioRepository: AudioRepository,
) {
    suspend operator fun invoke(dreamEntryId: String): SourceAudioState {
        return audioRepository.deleteSourceAudio(dreamEntryId)
    }
}
