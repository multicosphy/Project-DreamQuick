package com.dreamquick.core.domain.usecase

import com.dreamquick.core.domain.recorder.AudioRecorder
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import com.dreamquick.core.model.dream.DreamSourceType
import java.util.UUID

class StopRecordingUseCase(
    private val dreamRepository: DreamRepository,
    private val audioRecorder: AudioRecorder,
) {
    suspend operator fun invoke(
        recordedAt: Long,
        sourceType: DreamSourceType = DreamSourceType.MANUAL,
    ) {
        val dreamEntryId = UUID.randomUUID().toString()
        val asset = audioRecorder.stop(dreamEntryId)
        val now = System.currentTimeMillis()
        val entry = DreamEntry(
            id = dreamEntryId,
            createdAt = now,
            recordedAt = recordedAt,
            updatedAt = now,
            sourceType = sourceType,
            titleFinal = null,
            titleAi = null,
            summaryFinal = null,
            summaryAi = null,
            reviewStatus = ReviewStatus.UNREVIEWED,
            aiResultVersion = 0,
            confirmedTags = emptyList(),
            processingStatus = ProcessingStatus.PENDING,
            transcriptVersion = 0,
            deletedAt = null,
        )
        dreamRepository.saveRecordedDream(
            entry = entry,
            audioAsset = asset,
        )
    }
}
