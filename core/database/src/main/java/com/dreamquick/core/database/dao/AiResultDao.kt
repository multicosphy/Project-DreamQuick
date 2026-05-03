package com.dreamquick.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.dreamquick.core.database.entity.DreamAiResultEntity

@Dao
interface AiResultDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DreamAiResultEntity)

    @Query(
        """
        SELECT * FROM dream_ai_result
        WHERE dream_entry_id = :dreamEntryId
        ORDER BY version DESC
        LIMIT 1
        """
    )
    suspend fun getLatest(dreamEntryId: String): DreamAiResultEntity?

    @Query(
        """
        SELECT * FROM dream_ai_result
        WHERE dream_entry_id = :dreamEntryId AND version = :version
        LIMIT 1
        """
    )
    suspend fun getVersion(
        dreamEntryId: String,
        version: Int,
    ): DreamAiResultEntity?

    @Query(
        """
        SELECT * FROM dream_ai_result
        WHERE dream_entry_id = :dreamEntryId
        ORDER BY version DESC
        """
    )
    suspend fun listVersions(dreamEntryId: String): List<DreamAiResultEntity>

    @Query(
        """
        SELECT COALESCE(MAX(version), 0)
        FROM dream_ai_result
        WHERE dream_entry_id = :dreamEntryId
        """
    )
    suspend fun getMaxVersion(dreamEntryId: String): Int
}
