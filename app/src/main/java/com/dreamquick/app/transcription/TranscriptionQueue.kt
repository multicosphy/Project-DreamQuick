package com.dreamquick.app.transcription

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.app.job.JobWorkItem
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import com.dreamquick.core.domain.recorder.RecordingController
import com.dreamquick.core.domain.repository.TranscriptionQueueStore
import com.dreamquick.core.domain.transcript.BackgroundTranscription
import com.dreamquick.core.domain.transcript.TranscriptionDispatcher
import com.dreamquick.core.domain.usecase.TranscribeDreamUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TranscriptionQueue(
    context: Context,
    store: TranscriptionQueueStore,
    transcribe: TranscribeDreamUseCase,
    recordingController: RecordingController,
) : BackgroundTranscription {
    private val app = context.applicationContext
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobInfo by lazy {
        JobInfo.Builder(JOB_ID, ComponentName(app, TranscriptionJobService::class.java))
            .setMinimumLatency(0L)
            .build()
    }
    private val dispatcher = TranscriptionDispatcher(
        store = store,
        schedule = { id ->
            val scheduler = app.getSystemService(JobScheduler::class.java)
            val work = JobWorkItem(Intent().putExtra(WORK_ID, id))
            scheduler.enqueue(jobInfo, work) == JobScheduler.RESULT_SUCCESS
        },
        awaitRecorderIdle = { recordingController.state.first { !it.hasRecordingWork } },
        process = transcribe::processClaimed,
    )

    fun start() {
        applicationScope.launch {
            try {
                dispatcher.initialize()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w("TranscriptionQueue", "Queue startup failed: ${failure.javaClass.simpleName}")
            }
        }
    }

    override fun observe(dreamEntryId: String) = dispatcher.observe(dreamEntryId)

    override suspend fun cancel(dreamEntryId: String) = withContext(Dispatchers.IO) {
        dispatcher.cancel(dreamEntryId)
    }

    override suspend fun submit(dreamEntryId: String) = withContext(Dispatchers.IO) {
        dispatcher.submit(dreamEntryId)
    }

    suspend fun afterSave(dreamEntryId: String) = withContext(Dispatchers.IO) {
        dispatcher.afterSave(dreamEntryId)
    }

    internal suspend fun deliver(jobId: String) = dispatcher.deliver(jobId)

    companion object {
        private const val JOB_ID = 2006
        internal const val WORK_ID = "transcriptionJobId"
    }
}
