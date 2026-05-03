package com.dreamquick.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "dream_transcript",
    foreignKeys = [
        ForeignKey(
            entity = DreamEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["dream_entry_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["dream_entry_id"]),
        Index(value = ["status"]),
        Index(value = ["created_at"]),
        Index(value = ["dream_entry_id", "version"], unique = true),
    ],
)
data class DreamTranscriptEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "dream_entry_id")
    val dreamEntryId: String,
    val version: Int,
    @ColumnInfo(name = "transcript_text")
    val transcriptText: String,
    @ColumnInfo(name = "transcript_text_normalized")
    val transcriptTextNormalized: String,
    @ColumnInfo(name = "transcript_text_edited")
    val transcriptTextEdited: String?,
    @ColumnInfo(name = "language_code")
    val languageCode: String,
    @ColumnInfo(name = "engine_type")
    val engineType: String,
    @ColumnInfo(name = "engine_name")
    val engineName: String,
    @ColumnInfo(name = "confidence_avg")
    val confidenceAvg: Float?,
    val status: String,
    @ColumnInfo(name = "error_code")
    val errorCode: String?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
)
