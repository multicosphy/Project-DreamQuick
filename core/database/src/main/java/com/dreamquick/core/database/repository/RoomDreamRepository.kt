package com.dreamquick.core.database.repository

import androidx.room.withTransaction
import com.dreamquick.core.database.dao.DreamAudioAssetDao
import com.dreamquick.core.database.dao.DreamEntryDao
import com.dreamquick.core.database.db.DreamDatabase
import com.dreamquick.core.database.entity.JournalDraftEntity
import com.dreamquick.core.database.mapper.searchableTagNames
import com.dreamquick.core.database.mapper.toEntity
import com.dreamquick.core.database.mapper.toModel
import com.dreamquick.core.database.mapper.toJsonString
import com.dreamquick.core.domain.repository.DreamRepository
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.DreamSourceType
import com.dreamquick.core.model.dream.JournalDraft
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import java.io.File
import java.util.UUID

class RoomDreamRepository(
    private val database: DreamDatabase,
    private val dreamEntryDao: DreamEntryDao,
    private val dreamAudioAssetDao: DreamAudioAssetDao,
) : DreamRepository {
    private val journal = database.journalDao()

    override suspend fun saveRecordedDream(
        entry: DreamEntry,
        audioAsset: DreamAudioAsset,
    ) {
        database.withTransaction {
            dreamEntryDao.insert(entry.toEntity())
            dreamAudioAssetDao.insert(audioAsset.toEntity())
        }
    }

    override suspend fun getById(id: String): DreamEntry? {
        return dreamEntryDao.getById(id)?.toModel()
    }

    override suspend fun getRecent(limit: Int): List<DreamEntrySummary> {
        return searchJournal("", limit, 0)
    }

    override suspend fun searchJournal(query: String, limit: Int, offset: Int): List<DreamEntrySummary> {
        require(limit > 0 && offset >= 0)
        return journal.search(query.trim(), limit, offset).map { it.toModel() }
    }

    override suspend fun createTextDream(title: String?, body: String, draftId: String): String {
        require(body.isNotBlank())
        val now = System.currentTimeMillis()
        val entry = DreamEntry(
            id = UUID.randomUUID().toString(),
            createdAt = now,
            recordedAt = now,
            updatedAt = now,
            sourceType = DreamSourceType.MANUAL,
            titleFinal = title?.trim()?.takeIf { it.isNotEmpty() },
            titleAi = null,
            summaryFinal = null,
            summaryAi = null,
            reviewStatus = ReviewStatus.UNREVIEWED,
            aiResultVersion = 0,
            confirmedTags = emptyList(),
            processingStatus = ProcessingStatus.COMPLETED,
            transcriptVersion = 0,
            deletedAt = null,
            userBody = body,
            isTextOnly = true,
        )
        database.withTransaction {
            dreamEntryDao.insert(entry.toEntity())
            journal.deleteDraft(draftKey(null, draftId))
        }
        return entry.id
    }

    override suspend fun saveJournalEdits(dreamEntryId: String, title: String?, body: String?) {
        require(body == null || body.isNotBlank())
        database.withTransaction {
            val count = dreamEntryDao.updateJournal(
                dreamEntryId, title?.trim()?.takeIf { it.isNotEmpty() }, body, System.currentTimeMillis(),
            )
            check(count == 1) { "Dream no longer available" }
            if (body != null) {
                // Preserve the version-specific revision too. Never modify raw/normalized text.
                val transcripts = database.dreamTranscriptDao()
                transcripts.getLatest(dreamEntryId)?.let { transcripts.updateEditedText(it.id, body) }
                journal.deleteVectors(dreamEntryId)
            }
            journal.deleteDraft(draftKey(dreamEntryId, dreamEntryId))
        }
    }

    override suspend fun saveDraft(draft: JournalDraft) {
        journal.saveDraft(
            JournalDraftEntity(
                key = draftKey(draft.dreamEntryId, draft.draftId),
                dreamEntryId = draft.dreamEntryId,
                title = draft.title,
                body = draft.body,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun loadDraft(dreamEntryId: String?, draftId: String): JournalDraft? =
        journal.loadDraft(draftKey(dreamEntryId, draftId))?.toDraft()

    override suspend fun listNewDrafts(): List<JournalDraft> = journal.listNewDrafts().map { it.toDraft() }

    override suspend fun deleteDraft(dreamEntryId: String?, draftId: String) =
        journal.deleteDraft(draftKey(dreamEntryId, draftId))

    private fun draftKey(dreamEntryId: String?, draftId: String): String {
        require(draftId.isNotBlank() && (dreamEntryId == null || draftId == dreamEntryId))
        return if (dreamEntryId == null) "new:$draftId" else "edit:$dreamEntryId"
    }

    private fun JournalDraftEntity.toDraft() = JournalDraft(dreamEntryId, title, body, key.substringAfter(':'))

    override suspend fun getRecentEntries(limit: Int): List<DreamEntry> {
        return dreamEntryDao.getRecentEntries(limit).map { it.toModel() }
    }

    override suspend fun deleteDream(dreamEntryId: String) {
        val audioAsset = dreamAudioAssetDao.getMainAudio(dreamEntryId)
        if (audioAsset != null) {
            database.withTransaction {
                dreamAudioAssetDao.updateSourceAudioState(
                    dreamEntryId = dreamEntryId,
                    sourceAudioState = "DeletedByUser",
                )
            }
            try {
                audioAsset.localUri
                    .takeIf { it.isNotBlank() }
                    ?.let(::deleteLocalAudioFileOrThrow)
            } catch (throwable: Throwable) {
                runCatching {
                    database.withTransaction {
                        dreamAudioAssetDao.updateSourceAudioState(
                            dreamEntryId = dreamEntryId,
                            sourceAudioState = "Available",
                        )
                    }
                }.onFailure { rollbackFailure ->
                    throwable.addSuppressed(rollbackFailure)
                }
                throw throwable
            }
        }

        database.withTransaction {
            dreamEntryDao.deleteById(dreamEntryId)
        }
    }

    override suspend fun updateTitleFinal(
        dreamEntryId: String,
        titleFinal: String?,
    ) {
        database.withTransaction {
            val entry = checkNotNull(dreamEntryDao.getById(dreamEntryId))
            dreamEntryDao.updateTitleFinal(
                dreamEntryId = dreamEntryId,
                titleFinal = titleFinal,
                updatedAt = System.currentTimeMillis(),
            )
            journal.renameDraft(dreamEntryId, entry.titleFinal.orEmpty(), titleFinal.orEmpty())
        }
    }

    override suspend fun updateProcessingState(
        dreamEntryId: String,
        processingStatus: ProcessingStatus,
    ) {
        dreamEntryDao.updateProcessingStatus(
            dreamEntryId = dreamEntryId,
            processingStatus = processingStatus.name,
        )
    }

    override suspend fun setTranscriptVersion(
        dreamEntryId: String,
        version: Int,
    ) {
        dreamEntryDao.updateTranscriptVersion(
            dreamEntryId = dreamEntryId,
            version = version,
        )
    }

    override suspend fun updateAiSnapshot(
        dreamEntryId: String,
        titleAi: String?,
        summaryAi: String?,
        aiResultVersion: Int,
    ) {
        dreamEntryDao.updateAiSnapshot(
            dreamEntryId = dreamEntryId,
            titleAi = titleAi,
            summaryAi = summaryAi,
            aiResultVersion = aiResultVersion,
        )
    }

    override suspend fun updateFinalReview(
        dreamEntryId: String,
        titleFinal: String?,
        summaryFinal: String?,
        confirmedTags: List<AiCandidateTag>,
        reviewStatus: ReviewStatus,
    ) {
        database.withTransaction {
            val entry = checkNotNull(dreamEntryDao.getById(dreamEntryId))
            dreamEntryDao.updateFinalReview(
                dreamEntryId = dreamEntryId,
                titleFinal = titleFinal,
                summaryFinal = summaryFinal,
                confirmedTagsJson = confirmedTags.toJsonString(),
                confirmedTagNames = confirmedTags.searchableTagNames(),
                reviewStatus = reviewStatus.name,
            )
            journal.renameDraft(dreamEntryId, entry.titleFinal.orEmpty(), titleFinal.orEmpty())
        }
    }

    override suspend fun updateReviewStatus(
        dreamEntryId: String,
        reviewStatus: ReviewStatus,
    ) {
        dreamEntryDao.updateReviewStatus(
            dreamEntryId = dreamEntryId,
            reviewStatus = reviewStatus.name,
        )
    }

    private fun deleteLocalAudioFileOrThrow(localUri: String) {
        val audioFile = File(localUri)
        if (!audioFile.exists()) return

        val deleted = audioFile.delete()
        check(deleted) { "音频文件删除失败，记录未移除。" }
    }
}
