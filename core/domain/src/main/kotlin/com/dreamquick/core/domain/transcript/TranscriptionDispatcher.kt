package com.dreamquick.core.domain.transcript

import com.dreamquick.core.domain.repository.TranscriptionQueueStore
import com.dreamquick.core.model.processing.ProcessingJobData
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Room owns task state. The scheduler carries only an opaque task ID; delivery can be repeated. */
class TranscriptionDispatcher(
    private val store: TranscriptionQueueStore,
    private val schedule: (jobId: String) -> Boolean,
    private val awaitRecorderIdle: suspend () -> Unit,
    private val process: suspend (ProcessingJobData) -> Unit,
) : BackgroundTranscription {
    private val startup = Mutex()
    private var initialized = false
    private val worker = Mutex()
    private data class Active(val id: String, val job: Job)
    private val active = AtomicReference<Active?>()

    suspend fun initialize() = startup.withLock {
        if (!initialized) {
            val queued = store.resetInterruptedAndListQueued()
            queued.forEach { dispatch(it) }
            initialized = true
        }
    }

    override fun observe(dreamEntryId: String) = store.observeTranscription(dreamEntryId)

    suspend fun afterSave(dreamEntryId: String) = enqueue(dreamEntryId, automatic = true)

    override suspend fun submit(dreamEntryId: String) = enqueue(dreamEntryId, automatic = false)

    private suspend fun enqueue(dreamEntryId: String, automatic: Boolean) {
        initialize()
        // Once persisted, hand off even if the initiating screen goes away.
        withContext(NonCancellable) {
            store.enqueueTranscription(dreamEntryId, automatic)?.let { dispatch(it) }
        }
    }

    private suspend fun dispatch(job: ProcessingJobData) {
        val accepted = try {
            schedule(job.id)
        } catch (failure: RuntimeException) {
            System.err.println("Transcription scheduler unavailable: ${failure.javaClass.simpleName}")
            false
        }
        if (!accepted) store.markTranscriptionFailed(job.dreamEntryId, job.id, "SCHEDULER", null)
    }

    override suspend fun cancel(dreamEntryId: String) {
        initialize()
        // First invalidate the database claim so a non-interruptible JNI return cannot be published.
        val id = store.cancelCurrent(dreamEntryId) ?: return
        active.get()?.takeIf { it.id == id }?.job?.cancel()
    }

    suspend fun deliver(jobId: String) {
        initialize()
        worker.withLock {
            coroutineScope {
                val task = launch(start = CoroutineStart.LAZY) {
                    awaitRecorderIdle()
                    currentCoroutineContext().ensureActive()
                    val job = withContext(NonCancellable) { store.claimQueued(jobId) } ?: return@launch
                    try {
                        currentCoroutineContext().ensureActive()
                        process(job)
                    } catch (cancelled: CancellationException) {
                        withContext(NonCancellable) {
                            store.markTranscriptionFailed(job.dreamEntryId, job.id, "INTERRUPTED", null)
                        }
                        throw cancelled
                    } catch (_: Exception) {
                        store.markTranscriptionFailed(job.dreamEntryId, job.id, "FAILED", null)
                    }
                }
                val entry = Active(jobId, task)
                active.set(entry)
                try {
                    task.join()
                } finally {
                    active.compareAndSet(entry, null)
                }
            }
        }
    }
}
