package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.repository.AudioRepository
import com.dreamquick.core.domain.repository.SourceAudioDeletionIncompleteException
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.domain.repository.ProcessingJobRepository
import com.dreamquick.core.domain.repository.TranscriptRepository
import com.dreamquick.core.domain.transcript.TextPostProcessor
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.audio.SourceAudioState
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.processing.ProcessingJobData
import com.dreamquick.core.model.processing.ProcessingJobType
import com.dreamquick.core.model.transcript.TranscriptData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DreamDetailState(
    val dreamEntry: DreamEntry?,
    val mainAudioAsset: DreamAudioAsset?,
    val audioFileExists: Boolean,
    val latestTranscript: TranscriptData?,
    val latestProcessingJob: ProcessingJobData?,
    val sourceAudioState: SourceAudioState? = null,
    val audioDeletionError: String? = null,
    /** A reading copy only. The stored transcript and its fingerprint stay unchanged. */
    val readingCopy: String? = null,
)

class GetDreamDetailStateUseCase(
    private val dreamRepository: DreamRepository,
    private val audioRepository: AudioRepository,
    private val transcriptRepository: TranscriptRepository,
    private val processingJobRepository: ProcessingJobRepository,
    private val textPostProcessor: TextPostProcessor? = null,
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

        val initialAsset = audioRepository.getMainAudio(dreamEntryId)
        var audioDeletionError: String? = null
        val sourceAudioState = try {
            initialAsset?.let { audioRepository.refreshSourceAudioState(dreamEntryId) }
        } catch (exception: SourceAudioDeletionIncompleteException) {
            audioDeletionError = exception.message
            SourceAudioState.DeletedByUser
        }
        val audioAsset = initialAsset?.let { asset ->
            sourceAudioState?.let { asset.copy(sourceAudioState = it) } ?: asset
        }
        val audioFileExists = sourceAudioState == SourceAudioState.Available
        // Read the job first. If SUCCESS is visible, the transaction publishing its text
        // has committed too. Otherwise the job observer will refresh when it completes.
        val latestJob = processingJobRepository.getLatestJob(
            dreamEntryId = dreamEntryId,
            jobType = ProcessingJobType.TRANSCRIBE,
        )
        val latestTranscript = transcriptRepository.getLatest(dreamEntryId)
        val readingCopy = if (textPostProcessor != null && latestTranscript != null &&
            dreamEntry.userBody == null && latestTranscript.transcriptTextEdited.isNullOrBlank()
        ) {
            val text = latestTranscript.transcriptTextNormalized.ifBlank { latestTranscript.transcriptText }
            // Older recognizers supplied either bare text or a single final period.
            // Keep existing pause-informed sentence breaks and never write on read.
            if (text.trimEnd().dropLast(1).none { it in "。！？，!?\n" }) {
                withContext(Dispatchers.Default) {
                    textPostProcessor.process(text).takeIf { it.isNotBlank() && it != text }
                }
            } else null
        } else null

        return DreamDetailState(
            dreamEntry = dreamEntry,
            mainAudioAsset = audioAsset,
            audioFileExists = audioFileExists,
            latestTranscript = latestTranscript,
            latestProcessingJob = latestJob,
            sourceAudioState = sourceAudioState,
            audioDeletionError = audioDeletionError,
            readingCopy = readingCopy,
        )
    }
}
