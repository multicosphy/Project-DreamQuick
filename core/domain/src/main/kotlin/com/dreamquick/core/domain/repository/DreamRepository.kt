package com.dreamquick.core.domain.repository

import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.JournalDraft
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus

interface DreamRepository {
    suspend fun saveRecordedDream(
        entry: DreamEntry,
        audioAsset: DreamAudioAsset,
    )

    suspend fun getById(id: String): DreamEntry?

    suspend fun getRecent(limit: Int): List<DreamEntrySummary>

    suspend fun getRecentEntries(limit: Int): List<DreamEntry> = emptyList()

    suspend fun searchJournal(query: String, limit: Int, offset: Int): List<DreamEntrySummary> {
        require(query.isBlank() && limit > 0 && offset >= 0)
        return getRecent(limit + offset).drop(offset)
    }

    suspend fun createTextDream(title: String?, body: String, draftId: String = "new"): String =
        throw UnsupportedOperationException()

    /** Null body updates only the title. A non-null body must contain text. */
    suspend fun saveJournalEdits(dreamEntryId: String, title: String?, body: String?): Unit =
        throw UnsupportedOperationException()

    suspend fun saveDraft(draft: JournalDraft): Unit = throw UnsupportedOperationException()

    suspend fun loadDraft(dreamEntryId: String?, draftId: String = dreamEntryId ?: "new"): JournalDraft? = null

    suspend fun listNewDrafts(): List<JournalDraft> = emptyList()

    suspend fun deleteDraft(dreamEntryId: String?, draftId: String = dreamEntryId ?: "new"): Unit =
        throw UnsupportedOperationException()

    suspend fun deleteDream(dreamEntryId: String)

    suspend fun updateTitleFinal(
        dreamEntryId: String,
        titleFinal: String?,
    )

    suspend fun updateProcessingState(
        dreamEntryId: String,
        processingStatus: ProcessingStatus,
    )

    suspend fun setTranscriptVersion(
        dreamEntryId: String,
        version: Int,
    )

    suspend fun updateAiSnapshot(
        dreamEntryId: String,
        titleAi: String?,
        summaryAi: String?,
        aiResultVersion: Int,
    )

    suspend fun updateFinalReview(
        dreamEntryId: String,
        titleFinal: String?,
        summaryFinal: String?,
        confirmedTags: List<AiCandidateTag>,
        reviewStatus: ReviewStatus,
    )

    suspend fun updateReviewStatus(
        dreamEntryId: String,
        reviewStatus: ReviewStatus,
    )
}
