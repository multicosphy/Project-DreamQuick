package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.repository.AudioRepository
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.ProcessingJobRepository
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.processing.ProcessingJobData
import com.dreamquick.core.model.processing.ProcessingJobType
import com.dreamquick.core.model.transcript.TranscriptData

data class DreamDetailState(
    val dreamEntry: DreamEntry?,
    val mainAudioAsset: DreamAudioAsset?,
    val audioFileExists: Boolean,
    val latestTranscript: TranscriptData?,
    val latestProcessingJob: ProcessingJobData?,
)

class GetDreamDetailStateUseCase(
    private val dreamRepository: DreamRepository,
    private val audioRepository: AudioRepository,
    private val transcriptRepository: TranscriptRepository,
    private val processingJobRepository: ProcessingJobRepository,
) {
    suspend operator fun invoke(dreamEntryId: String): DreamDetailState {
        val dreamEntry = dreamRepository.getById(dreamEntryId)
            ?: return DreamDetailState(
                dreamEntry = null,
                mainAudioAsset = null,
                audioFileExists = false,
                latestTranscript = null,
                latestProcessingJob = null,
            )

        val audioAsset = audioRepository.getMainAudio(dreamEntryId)
        val audioFileExists = audioAsset != null && audioRepository.verifyAudioExists(dreamEntryId)
        val latestTranscript = transcriptRepository.getLatest(dreamEntryId)
        val latestJob = processingJobRepository.getLatestJob(
            dreamEntryId = dreamEntryId,
            jobType = ProcessingJobType.TRANSCRIBE,
        )

        return DreamDetailState(
            dreamEntry = dreamEntry,
            mainAudioAsset = audioAsset,
            audioFileExists = audioFileExists,
            latestTranscript = latestTranscript,
            latestProcessingJob = latestJob,
        )
    }
}
