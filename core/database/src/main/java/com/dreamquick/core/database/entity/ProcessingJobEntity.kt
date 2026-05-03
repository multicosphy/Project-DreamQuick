package com.dreamquick.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "processing_job",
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
        Index(value = ["job_type"]),
        Index(value = ["status"]),
        Index(value = ["scheduled_at"]),
    ],
)
data class ProcessingJobEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "dream_entry_id")
    val dreamEntryId: String,
    @ColumnInfo(name = "job_type")
    val jobType: String,
    val status: String,
    @ColumnInfo(name = "attempt_count")
    val attemptCount: Int,
    @ColumnInfo(name = "error_code")
    val errorCode: String?,
    @ColumnInfo(name = "error_message")
    val errorMessage: String?,
    @ColumnInfo(name = "scheduled_at")
    val scheduledAt: Long,
    @ColumnInfo(name = "started_at")
    val startedAt: Long?,
    @ColumnInfo(name = "finished_at")
    val finishedAt: Long?,
)
