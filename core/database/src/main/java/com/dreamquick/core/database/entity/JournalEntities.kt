package com.dreamquick.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "journal_draft",
    foreignKeys = [
        ForeignKey(
            entity = DreamEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["dream_entry_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["dream_entry_id"], unique = true)],
)
data class JournalDraftEntity(
    @PrimaryKey @ColumnInfo(name = "draft_key") val key: String,
    @ColumnInfo(name = "dream_entry_id") val dreamEntryId: String?,
    val title: String,
    val body: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "journal_vector",
    primaryKeys = ["dream_entry_id", "start_offset", "end_offset"],
    foreignKeys = [
        ForeignKey(
            entity = DreamEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["dream_entry_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class JournalVectorEntity(
    @ColumnInfo(name = "dream_entry_id") val dreamEntryId: String,
    val model: String,
    val fingerprint: String,
    @ColumnInfo(name = "start_offset") val start: Int,
    @ColumnInfo(name = "end_offset") val end: Int,
    val bytes: ByteArray,
)

@Entity(
    tableName = "journal_feedback",
    primaryKeys = ["left_id", "right_id"],
    foreignKeys = [
        ForeignKey(
            entity = DreamEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["left_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = DreamEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["right_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["right_id"])],
)
data class JournalFeedbackEntity(
    @ColumnInfo(name = "left_id") val leftId: String,
    @ColumnInfo(name = "right_id") val rightId: String,
    val decision: String,
)
