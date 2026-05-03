package com.dreamquick.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.dreamquick.core.database.entity.DreamTranscriptEntity

@Dao
interface DreamTranscriptDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DreamTranscriptEntity)

    @Query(
        """
        SELECT * FROM dream_transcript
        WHERE dream_entry_id = :dreamEntryId
        ORDER BY version DESC
        LIMIT 1
        """
    )
    suspend fun getLatest(dreamEntryId: String): DreamTranscriptEntity?

    @Query(
        """
        SELECT * FROM dream_transcript
        WHERE dream_entry_id = :dreamEntryId AND version = :version
        LIMIT 1
        """
    )
    suspend fun getVersion(
        dreamEntryId: String,
        version: Int,
    ): DreamTranscriptEntity?

    @Query(
        """
        SELECT * FROM dream_transcript
        WHERE dream_entry_id = :dreamEntryId
        ORDER BY version DESC
        """
    )
    suspend fun listVersions(dreamEntryId: String): List<DreamTranscriptEntity>

    @Query(
        """
        SELECT COALESCE(MAX(version), 0)
        FROM dream_transcript
        WHERE dream_entry_id = :dreamEntryId
        """
    )
    suspend fun getMaxVersion(dreamEntryId: String): Int

    @Query(
        """
        UPDATE dream_transcript
        SET transcript_text_edited = :editedText
        WHERE id = :transcriptId
        """
    )
    suspend fun updateEditedText(
        transcriptId: String,
        editedText: String?,
    )
}
