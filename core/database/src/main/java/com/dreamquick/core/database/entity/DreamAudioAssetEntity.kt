package com.dreamquick.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "dream_audio_asset",
    foreignKeys = [
        ForeignKey(
            entity = DreamEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["dream_entry_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["dream_entry_id"], unique = true),
    ],
)
data class DreamAudioAssetEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "dream_entry_id")
    val dreamEntryId: String,
    @ColumnInfo(name = "local_uri")
    val localUri: String,
    @ColumnInfo(name = "file_format")
    val fileFormat: String,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,
    @ColumnInfo(name = "file_size_bytes")
    val fileSizeBytes: Long,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "source_audio_state", defaultValue = "'Available'")
    val sourceAudioState: String,
)
