package com.dreamquick.core.domain.usecase

import com.dreamquick.core.common.dream.resolvePreferredTranscriptText
import com.dreamquick.core.domain.repository.TranscriptRepository

class UpdateTranscriptUseCase(
    private val transcriptRepository: TranscriptRepository,
) {
    suspend operator fun invoke(
        dreamEntryId: String,
        editedTranscript: String,
    ) {
        val latestTranscript = transcriptRepository.getLatest(dreamEntryId)
            ?: error("Transcript is required before editing.")

        val sanitizedEditedTranscript = editedTranscript.trim()
        require(sanitizedEditedTranscript.isNotBlank()) {
            "Transcript 不能为空。"
        }

        val machinePreferredText = resolvePreferredTranscriptText(
            editedText = null,
            normalizedText = latestTranscript.transcriptTextNormalized,
            rawText = latestTranscript.transcriptText,
        )

        transcriptRepository.updateEditedText(
            transcriptId = latestTranscript.id,
            editedText = if (sanitizedEditedTranscript == machinePreferredText) {
                null
            } else {
                sanitizedEditedTranscript
            },
        )
    }
}
