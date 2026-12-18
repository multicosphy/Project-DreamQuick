package com.dreamquick.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "dream_ai_result",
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
data class DreamAiResultEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "dream_entry_id")
    val dreamEntryId: String,
    val version: Int,
    @ColumnInfo(name = "title_candidate")
    val titleCandidate: String?,
    @ColumnInfo(name = "summary_candidate")
    val summaryCandidate: String?,
    @ColumnInfo(name = "emotion_candidates_json")
    val emotionCandidatesJson: String,
    @ColumnInfo(name = "character_candidates_json")
    val characterCandidatesJson: String,
    @ColumnInfo(name = "scene_candidates_json")
    val sceneCandidatesJson: String,
    @ColumnInfo(name = "motif_candidates_json")
    val motifCandidatesJson: String,
    @ColumnInfo(name = "model_type")
    val modelType: String,
    @ColumnInfo(name = "model_name")
    val modelName: String,
    val status: String,
    @ColumnInfo(name = "error_code")
    val errorCode: String?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "source_transcript_version")
    val sourceTranscriptVersion: Int?,
    @ColumnInfo(name = "source_transcript_hash")
    val sourceTranscriptHash: String?,
    @ColumnInfo(name = "reflection_json")
    val reflectionJson: String,
)
