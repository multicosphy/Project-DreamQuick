package com.dreamquick.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.dreamquick.core.database.entity.DreamEntryEntity

@Dao
interface DreamEntryDao {
    // REPLACE would delete existing transcripts, edits and relation data on a repeated save.
    @Insert
    suspend fun insert(entry: DreamEntryEntity)

    @Query("SELECT * FROM dream_entry WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DreamEntryEntity?

    @Query(
        """
        SELECT * FROM dream_entry
        WHERE deleted_at IS NULL
        ORDER BY recorded_at DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun getRecentEntries(limit: Int): List<DreamEntryEntity>

    @Query("DELETE FROM dream_entry WHERE id = :dreamEntryId")
    suspend fun deleteById(dreamEntryId: String)

    @Query(
        """
        UPDATE dream_entry
        SET title_final = :titleFinal,
            updated_at = :updatedAt
        WHERE id = :dreamEntryId
        """
    )
    suspend fun updateTitleFinal(
        dreamEntryId: String,
        titleFinal: String?,
        updatedAt: Long,
    )

    @Query(
        """
        UPDATE dream_entry
        SET processing_status = :processingStatus
        WHERE id = :dreamEntryId
        """
    )
    suspend fun updateProcessingStatus(
        dreamEntryId: String,
        processingStatus: String,
    )

    @Query(
        """
        UPDATE dream_entry
        SET transcript_version = :version
        WHERE id = :dreamEntryId
        """
    )
    suspend fun updateTranscriptVersion(
        dreamEntryId: String,
        version: Int,
    )

    @Query(
        """
        UPDATE dream_entry
        SET title_ai = :titleAi,
            summary_ai = :summaryAi,
            ai_result_version = :aiResultVersion
        WHERE id = :dreamEntryId
        """
    )
    suspend fun updateAiSnapshot(
        dreamEntryId: String,
        titleAi: String?,
        summaryAi: String?,
        aiResultVersion: Int,
    )

    @Query(
        """
        UPDATE dream_entry
        SET title_final = :titleFinal,
            summary_final = :summaryFinal,
            confirmed_tags_json = :confirmedTagsJson,
            confirmed_tag_names = :confirmedTagNames,
            review_status = :reviewStatus
        WHERE id = :dreamEntryId
        """
    )
    suspend fun updateFinalReview(
        dreamEntryId: String,
        titleFinal: String?,
        summaryFinal: String?,
        confirmedTagsJson: String,
        confirmedTagNames: String,
        reviewStatus: String,
    )

    @Query(
        """
        UPDATE dream_entry
        SET review_status = :reviewStatus
        WHERE id = :dreamEntryId
        """
    )
    suspend fun updateReviewStatus(
        dreamEntryId: String,
        reviewStatus: String,
    )

    @Query(
        """
        UPDATE dream_entry
        SET title_final = :title,
            user_body = coalesce(:body, user_body),
            updated_at = :updatedAt
        WHERE id = :id AND deleted_at IS NULL
        """,
    )
    suspend fun updateJournal(id: String, title: String?, body: String?, updatedAt: Long): Int
}
