package com.dreamquick.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.dreamquick.core.database.entity.DreamAudioAssetEntity

@Dao
interface DreamAudioAssetDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(asset: DreamAudioAssetEntity)

    @Query("SELECT * FROM dream_audio_asset WHERE dream_entry_id = :dreamEntryId LIMIT 1")
    suspend fun getMainAudio(dreamEntryId: String): DreamAudioAssetEntity?

    @Query("SELECT local_uri FROM dream_audio_asset WHERE dream_entry_id = :dreamEntryId LIMIT 1")
    suspend fun getMainAudioLocalUri(dreamEntryId: String): String?

    @Query(
        """
        UPDATE dream_audio_asset
        SET source_audio_state = :sourceAudioState
        WHERE dream_entry_id = :dreamEntryId
        """
    )
    suspend fun updateSourceAudioState(
        dreamEntryId: String,
        sourceAudioState: String,
    )
}
