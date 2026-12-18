package com.dreamquick.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "dream_entry",
    indices = [Index(value = ["deleted_at", "recorded_at", "id"])],
)
data class DreamEntryEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "recorded_at")
    val recordedAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "source_type")
    val sourceType: String,
    @ColumnInfo(name = "title_final")
    val titleFinal: String?,
    @ColumnInfo(name = "title_ai")
    val titleAi: String?,
    @ColumnInfo(name = "summary_final")
    val summaryFinal: String?,
    @ColumnInfo(name = "summary_ai")
    val summaryAi: String?,
    @ColumnInfo(name = "review_status")
    val reviewStatus: String,
    @ColumnInfo(name = "ai_result_version")
    val aiResultVersion: Int,
    @ColumnInfo(name = "confirmed_tags_json")
    val confirmedTagsJson: String,
    @ColumnInfo(name = "processing_status")
    val processingStatus: String,
    @ColumnInfo(name = "transcript_version")
    val transcriptVersion: Int,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long?,
    @ColumnInfo(name = "user_body")
    val userBody: String? = null,
    @ColumnInfo(name = "is_text_only", defaultValue = "0")
    val isTextOnly: Boolean = false,
    @ColumnInfo(name = "confirmed_tag_names", defaultValue = "''")
    val confirmedTagNames: String = "",
)
