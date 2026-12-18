package com.dreamquick.core.database.repository

import androidx.room.withTransaction
import com.dreamquick.core.database.dao.DreamEntryDao
import com.dreamquick.core.database.dao.DreamTranscriptDao
import com.dreamquick.core.database.dao.ProcessingJobDao
import com.dreamquick.core.database.db.DreamDatabase
import com.dreamquick.core.database.mapper.toEntity
import com.dreamquick.core.database.mapper.toModel
import com.dreamquick.core.domain.repository.TranscriptionQueueStore
import com.dreamquick.core.model.audio.SourceAudioState
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.processing.ProcessingJobData
import com.dreamquick.core.model.processing.ProcessingJobStatus
import com.dreamquick.core.model.processing.ProcessingJobType
import com.dreamquick.core.model.transcript.TranscriptData
import java.util.UUID
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class RoomTranscriptionWorkflowRepository(
    private val database: DreamDatabase,
    private val dreamEntryDao: DreamEntryDao,
    private val dreamTranscriptDao: DreamTranscriptDao,
    private val processingJobDao: ProcessingJobDao,
) : TranscriptionQueueStore {
    override fun observeTranscription(dreamEntryId: String) =
        processingJobDao.observeTranscription(dreamEntryId).map { it?.toModel() }.distinctUntilChanged()

    private suspend fun latest(dreamEntryId: String) =
        processingJobDao.getLatestJob(dreamEntryId, ProcessingJobType.TRANSCRIBE.name)?.toModel()

    override suspend fun enqueueTranscription(dreamEntryId: String, automatic: Boolean): ProcessingJobData? =
        database.withTransaction {
            val previous = latest(dreamEntryId)
            if (automatic && (previous != null || dreamTranscriptDao.getLatest(dreamEntryId) != null)) {
                return@withTransaction null
            }
            if (previous?.status == ProcessingJobStatus.RUNNING || previous?.status == ProcessingJobStatus.QUEUED) {
                return@withTransaction null
            }
            if (dreamEntryDao.getById(dreamEntryId) == null ||
                database.dreamAudioAssetDao().getMainAudio(dreamEntryId)?.sourceAudioState != SourceAudioState.Available.name
            ) return@withTransaction null
            val job = ProcessingJobData(
                id = UUID.randomUUID().toString(),
                dreamEntryId = dreamEntryId,
                jobType = ProcessingJobType.TRANSCRIBE,
                status = ProcessingJobStatus.QUEUED,
                attemptCount = (previous?.attemptCount ?: 0) + 1,
                errorCode = null, errorMessage = null,
                scheduledAt = System.currentTimeMillis(), startedAt = null, finishedAt = null,
            )
            processingJobDao.insert(job.toEntity())
            dreamEntryDao.updateProcessingStatus(dreamEntryId, ProcessingStatus.PENDING.name)
            job
        }

    override suspend fun resetInterruptedAndListQueued() = database.withTransaction {
        // Called exactly once before any worker in this process can claim a job.
        val type = ProcessingJobType.TRANSCRIBE.name
        processingJobDao.listByStatus(type, ProcessingJobStatus.RUNNING.name).forEach { interrupted ->
            finishFailed(interrupted.dreamEntryId, interrupted.id, "INTERRUPTED", null)
        }
        processingJobDao.listByStatus(type, ProcessingJobStatus.QUEUED.name).map { it.toModel() }
    }

    override suspend fun claimQueued(jobId: String): ProcessingJobData? = database.withTransaction {
        val job = processingJobDao.transcriptionById(jobId)?.toModel() ?: return@withTransaction null
        if (job.status != ProcessingJobStatus.QUEUED || latest(job.dreamEntryId)?.id != jobId) {
            return@withTransaction null
        }
        val now = System.currentTimeMillis()
        processingJobDao.updateRunning(jobId, ProcessingJobStatus.RUNNING.name, now)
        dreamEntryDao.updateProcessingStatus(job.dreamEntryId, ProcessingStatus.TRANSCRIBING.name)
        job.copy(status = ProcessingJobStatus.RUNNING, startedAt = now)
    }

    override suspend fun cancelCurrent(dreamEntryId: String): String? = database.withTransaction {
        val job = latest(dreamEntryId) ?: return@withTransaction null
        if (job.status != ProcessingJobStatus.QUEUED && job.status != ProcessingJobStatus.RUNNING) {
            return@withTransaction null
        }
        finishFailed(dreamEntryId, job.id, "CANCELED", null)
        job.id
    }

    override suspend fun startTranscription(dreamEntryId: String): ProcessingJobData {
        return database.withTransaction {
            val queued = checkNotNull(enqueueTranscription(dreamEntryId, automatic = false))
            checkNotNull(claimQueued(queued.id))
        }
    }

    override suspend fun markTranscriptionSucceeded(
        jobId: String,
        transcriptData: TranscriptData,
    ): TranscriptData {
        return database.withTransaction {
            val current = latest(transcriptData.dreamEntryId)
            check(current?.id == jobId && current.status == ProcessingJobStatus.RUNNING) {
                "This transcription is no longer active."
            }
            check(database.dreamAudioAssetDao().getMainAudio(transcriptData.dreamEntryId)?.sourceAudioState ==
                SourceAudioState.Available.name) { "The recording is no longer available." }
            val version = dreamTranscriptDao.getMaxVersion(transcriptData.dreamEntryId) + 1
            val savedTranscript = transcriptData.copy(version = version)
            dreamTranscriptDao.insert(savedTranscript.toEntity())
            if (dreamEntryDao.getById(savedTranscript.dreamEntryId)?.userBody == null) {
                database.journalDao().deleteVectors(savedTranscript.dreamEntryId)
            }
            dreamEntryDao.updateTranscriptVersion(
                dreamEntryId = savedTranscript.dreamEntryId,
                version = version,
            )
            dreamEntryDao.updateProcessingStatus(
                dreamEntryId = savedTranscript.dreamEntryId,
                processingStatus = ProcessingStatus.COMPLETED.name,
            )
            processingJobDao.updateSuccess(
                jobId = jobId,
                status = ProcessingJobStatus.SUCCESS.name,
                finishedAt = System.currentTimeMillis(),
            )
            savedTranscript
        }
    }

    override suspend fun markTranscriptionFailed(
        dreamEntryId: String,
        jobId: String,
        errorCode: String?,
        errorMessage: String?,
    ) {
        database.withTransaction {
            finishFailed(dreamEntryId, jobId, errorCode, errorMessage)
        }
    }

    private suspend fun finishFailed(dreamEntryId: String, jobId: String, errorCode: String?, message: String?) {
        val current = processingJobDao.transcriptionById(jobId) ?: return
        if (current.dreamEntryId != dreamEntryId ||
            (current.status != ProcessingJobStatus.RUNNING.name && current.status != ProcessingJobStatus.QUEUED.name)
        ) return
        if (latest(dreamEntryId)?.id == jobId) {
            dreamEntryDao.updateProcessingStatus(dreamEntryId, ProcessingStatus.FAILED.name)
        }
        val status = if (errorCode == "CANCELED") ProcessingJobStatus.CANCELED else ProcessingJobStatus.FAILED
        processingJobDao.updateFailed(jobId, status.name, errorCode, message, System.currentTimeMillis())
    }
}
