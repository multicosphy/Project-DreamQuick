package com.dreamquick.core.domain.transcript

import com.dreamquick.core.domain.repository.TranscriptionQueueStore
import com.dreamquick.core.model.processing.ProcessingJobData
import com.dreamquick.core.model.processing.ProcessingJobStatus
import com.dreamquick.core.model.processing.ProcessingJobType
import com.dreamquick.core.model.transcript.TranscriptData
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptionDispatcherTest {
    @Test fun repeatedSaveAndDeliveryDoNotRepeatRecognition() = runTest {
        val store = Store()
        val submissions = mutableListOf<String>()
        var processed = 0
        val dispatcher = TranscriptionDispatcher(store, submissions::add, {}, { processed++ })
        dispatcher.afterSave("dream")
        dispatcher.afterSave("dream")
        dispatcher.submit("dream")
        val first = submissions.single()
        dispatcher.deliver(first)
        dispatcher.deliver(first)
        dispatcher.initialize()
        assertEquals(1, processed)
        assertEquals(1, store.reconciliations)
        assertEquals(1, submissions.size)
    }

    @Test fun schedulerRejectionIsVisibleAndOnlyManualRetryRestartsIt() = runTest {
        val store = Store()
        val dispatcher = TranscriptionDispatcher(store, { false }, {}, {})
        dispatcher.afterSave("dream")
        dispatcher.afterSave("dream")
        assertEquals(1, store.latest.value?.attemptCount)
        assertEquals("SCHEDULER", store.latest.value?.errorCode)
        dispatcher.submit("dream")
        assertEquals(2, store.latest.value?.attemptCount)
    }

    @Test fun processRestartRepostsQueuedWorkOnceAndWaitsForCapture() = runTest {
        val store = Store()
        val queued = store.enqueueTranscription("dream", true)!!
        val submissions = mutableListOf<String>()
        val wait = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var entered = false
        val dispatcher = TranscriptionDispatcher(store, submissions::add, {
            wait.complete(Unit)
            release.await()
        }, { entered = true })
        dispatcher.initialize()
        assertEquals(listOf(queued.id), submissions)
        val delivery = launch { dispatcher.deliver(queued.id) }
        wait.await()
        assertFalse(entered)
        assertEquals(ProcessingJobStatus.QUEUED, store.latest.value?.status)
        release.complete(Unit)
        delivery.join()
        assertTrue(entered)
    }

    @Test fun cancelStopsOnlyTheCurrentItemAndRetryIsIndependent() = runTest {
        val store = Store()
        val started = CompletableDeferred<Unit>()
        val dispatcher = TranscriptionDispatcher(store, { true }, {}) { job ->
            if (job.attemptCount == 1) {
                started.complete(Unit)
                awaitCancellation()
            }
        }
        dispatcher.afterSave("dream")
        val first = store.latest.value!!.id
        val delivery = launch { dispatcher.deliver(first) }
        started.await()
        dispatcher.cancel("dream")
        delivery.join()
        assertFalse(delivery.isCancelled)
        assertEquals(ProcessingJobStatus.CANCELED, store.latest.value?.status)
        dispatcher.submit("dream")
        dispatcher.deliver(first)
        assertEquals(ProcessingJobStatus.QUEUED, store.latest.value?.status)
        dispatcher.deliver(store.latest.value!!.id)
        assertEquals(ProcessingJobStatus.RUNNING, store.latest.value?.status)
    }

    @Test fun systemStopLeavesAnInterruptedJobForManualRetry() = runTest {
        val store = Store()
        val entered = CompletableDeferred<Unit>()
        val dispatcher = TranscriptionDispatcher(store, { true }, {}) {
            entered.complete(Unit)
            awaitCancellation()
        }
        dispatcher.afterSave("dream")
        val running = launch { dispatcher.deliver(store.latest.value!!.id) }
        entered.await()
        running.cancelAndJoin()
        assertEquals("INTERRUPTED", store.latest.value?.errorCode)
        dispatcher.submit("dream")
        assertEquals(2, store.latest.value?.attemptCount)
    }

    private class Store : TranscriptionQueueStore {
        val latest = MutableStateFlow<ProcessingJobData?>(null)
        var reconciliations = 0
        override fun observeTranscription(dreamEntryId: String) = latest
        override suspend fun resetInterruptedAndListQueued(): List<ProcessingJobData> {
            reconciliations++
            return listOfNotNull(latest.value?.takeIf { it.status == ProcessingJobStatus.QUEUED })
        }

        override suspend fun enqueueTranscription(dreamEntryId: String, automatic: Boolean): ProcessingJobData? {
            val old = latest.value
            if ((automatic && old != null) || old?.status == ProcessingJobStatus.QUEUED ||
                old?.status == ProcessingJobStatus.RUNNING) return null
            val n = (old?.attemptCount ?: 0) + 1
            return ProcessingJobData(
                n.toString(), dreamEntryId, ProcessingJobType.TRANSCRIBE, ProcessingJobStatus.QUEUED,
                n, null, null, 0L, null, null,
            ).also { latest.value = it }
        }

        override suspend fun claimQueued(jobId: String) =
            latest.value?.takeIf { it.id == jobId && it.status == ProcessingJobStatus.QUEUED }
                ?.copy(status = ProcessingJobStatus.RUNNING)?.also { latest.value = it }

        override suspend fun cancelCurrent(dreamEntryId: String): String? {
            val job = latest.value ?: return null
            latest.value = job.copy(status = ProcessingJobStatus.CANCELED)
            return job.id
        }

        override suspend fun markTranscriptionFailed(
            dreamEntryId: String, jobId: String, errorCode: String?, errorMessage: String?,
        ) {
            val job = latest.value ?: return
            if (job.id == jobId && job.status != ProcessingJobStatus.CANCELED) {
                latest.value = job.copy(status = ProcessingJobStatus.FAILED, errorCode = errorCode)
            }
        }

        override suspend fun startTranscription(dreamEntryId: String): ProcessingJobData = error("Unexpected start")
        override suspend fun markTranscriptionSucceeded(jobId: String, transcriptData: TranscriptData): TranscriptData =
            error("Unexpected commit")
    }
}
