package com.dreamquick.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.dreamquick.core.database.dao.projection.DreamEntrySummaryProjection
import com.dreamquick.core.database.entity.DreamEntryEntity

@Dao
interface DreamEntryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: DreamEntryEntity)

    @Query("SELECT * FROM dream_entry WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DreamEntryEntity?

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
            review_status = :reviewStatus
        WHERE id = :dreamEntryId
        """
    )
    suspend fun updateFinalReview(
        dreamEntryId: String,
        titleFinal: String?,
        summaryFinal: String?,
        confirmedTagsJson: String,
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
        SELECT 
            dream_entry.id AS id,
            dream_entry.recorded_at AS recordedAt,
            dream_audio_asset.duration_ms AS durationMs,
            dream_entry.source_type AS sourceType,
            COALESCE(dream_entry.title_final, dream_entry.title_ai) AS title
        FROM dream_entry
        INNER JOIN dream_audio_asset
            ON dream_audio_asset.dream_entry_id = dream_entry.id
        WHERE dream_entry.deleted_at IS NULL
        ORDER BY dream_entry.recorded_at DESC
        LIMIT :limit
        """
    )
    suspend fun getRecent(limit: Int): List<DreamEntrySummaryProjection>
}
