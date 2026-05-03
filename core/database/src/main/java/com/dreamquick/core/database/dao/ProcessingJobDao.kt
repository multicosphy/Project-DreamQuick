package com.dreamquick.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.dreamquick.core.database.entity.ProcessingJobEntity

@Dao
interface ProcessingJobDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ProcessingJobEntity)

    @Query(
        """
        UPDATE processing_job
        SET status = :status,
            started_at = :startedAt
        WHERE id = :jobId
        """
    )
    suspend fun updateRunning(
        jobId: String,
        status: String,
        startedAt: Long,
    )

    @Query(
        """
        UPDATE processing_job
        SET status = :status,
            finished_at = :finishedAt
        WHERE id = :jobId
        """
    )
    suspend fun updateSuccess(
        jobId: String,
        status: String,
        finishedAt: Long,
    )

    @Query(
        """
        UPDATE processing_job
        SET status = :status,
            error_code = :errorCode,
            error_message = :errorMessage,
            finished_at = :finishedAt
        WHERE id = :jobId
        """
    )
    suspend fun updateFailed(
        jobId: String,
        status: String,
        errorCode: String?,
        errorMessage: String?,
        finishedAt: Long,
    )

    @Query(
        """
        SELECT * FROM processing_job
        WHERE dream_entry_id = :dreamEntryId AND job_type = :jobType
        ORDER BY scheduled_at DESC
        LIMIT 1
        """
    )
    suspend fun getLatestJob(
        dreamEntryId: String,
        jobType: String,
    ): ProcessingJobEntity?

    @Query(
        """
        SELECT * FROM processing_job
        WHERE job_type = :jobType AND status = :status
        ORDER BY scheduled_at ASC
        """
    )
    suspend fun listByStatus(
        jobType: String,
        status: String,
    ): List<ProcessingJobEntity>
}
