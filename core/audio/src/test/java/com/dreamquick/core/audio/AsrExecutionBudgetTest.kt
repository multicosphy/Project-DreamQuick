package com.dreamquick.core.audio

import com.dreamquick.core.model.asr.AsrFailureReason
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.*

class AsrExecutionBudgetTest {
    @Test fun decoderHasIndependentTotalAndStallDeadlines() {
        var clock = 0L
        val budget = DecodeBudget(100L, 20L) { clock }
        clock = 19L
        budget.progress()
        clock = 38L
        budget.check()
        clock = 39L
        assertEquals(AsrFailureReason.AudioDecodeTimedOut, assertFailsWith<AsrProcessingException> { budget.check() }.reason)
        clock = 0L
        val total = DecodeBudget(100L, 20L) { clock }
        for (time in 10L..90L step 10) { clock = time; total.progress() }
        clock = 100L
        assertFailsWith<AsrProcessingException> { total.progress() }
    }

    @Test fun lateNativeResultIsRejectedByMonotonicDeadline() = runTest {
        var clock = 0L
        val failure = assertFailsWith<AsrProcessingException> {
            checkedNativeCall<String>(10L, { clock }) { clock = 10L; "late" }
        }
        assertEquals(AsrFailureReason.RecognitionTimedOut, failure.reason)
        assertEquals("ok", checkedNativeCall(10L, { clock }) { clock += 9; "ok" })
    }

    @Test fun cancellationDoesNotReleaseResourcesWhileNativeCallIsStillRunning() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val exit = CountDownLatch(1)
        val released = AtomicBoolean(false)
        val published = AtomicBoolean(false)
        val job = launch(Dispatchers.Default) {
            try {
                checkedNativeCall(10_000L, { System.nanoTime() / 1_000_000L }) {
                    entered.complete(Unit)
                    check(exit.await(5, TimeUnit.SECONDS))
                    "result"
                }
                published.set(true)
            } finally { released.set(true) }
        }
        try {
            withTimeout(5_000L) { entered.await() }
            job.cancel()
            assertFalse(released.get())
            exit.countDown()
            job.join()
            assertTrue(released.get())
            assertFalse(published.get())
        } finally {
            exit.countDown()
            job.cancelAndJoin()
        }
    }

    @Test fun cancellationWinsOverANativeFailureReturnedAfterCancel() = runTest {
        var classified = false
        val job = launch {
            val context = currentCoroutineContext()
            assertFailsWith<CancellationException> {
                checkedNativeCall(100L, { 0L }) {
                    context.cancel()
                    error("native failed after cancel")
                }
            }
            classified = true
        }
        job.join()
        assertTrue(classified)
    }

    @Test fun expiredPreparationDoesNotEnterNextNativeStage() = runTest {
        var clock = 0L
        var enteredDecode = false
        assertFailsWith<AsrProcessingException> {
            checkedNativeCall(10L, { clock }) { checkpoint ->
                clock = 11L
                checkpoint()
                enteredDecode = true
            }
        }
        assertFalse(enteredDecode)
    }
}
