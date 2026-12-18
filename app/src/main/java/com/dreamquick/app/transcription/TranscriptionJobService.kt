package com.dreamquick.app.transcription

import android.app.job.JobParameters
import android.app.job.JobService
import android.util.Log
import com.dreamquick.app.DreamQuickApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** A single JobInfo uses enqueue/dequeueWork. Returning null from dequeueWork finishes it;
 * calling jobFinished here would race with fresh work and lose recordings. */
class TranscriptionJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var processing: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val queue = (application as DreamQuickApp).container.transcriptionQueue
        processing = scope.launch {
            try {
                while (true) {
                    ensureActive()
                    val item = params.dequeueWork() ?: break
                    try {
                        item.intent?.getStringExtra(TranscriptionQueue.WORK_ID)?.let { queue.deliver(it) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        // A failed Room transaction stays queued until the next process reconciliation.
                        Log.w("TranscriptionJob", "Could not deliver job: ${failure.javaClass.simpleName}")
                    }
                    ensureActive()
                    params.completeWork(item)
                }
            } catch (stopped: IllegalStateException) {
                // The system may revoke ownership during a binder call.
                Log.w("TranscriptionJob", "Job no longer active: ${stopped.javaClass.simpleName}")
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        processing?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
