package com.dreamquick.core.audio

import com.dreamquick.core.model.asr.AsrFailureReason
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class AsrProcessingException(val reason: AsrFailureReason, val code: String) : IllegalStateException(code)

internal class DecodeBudget(
    private val totalMs: Long,
    private val stallMs: Long,
    private val clockMs: () -> Long,
) {
    private val started = clockMs()
    private var lastProgress = started

    init { require(totalMs > 0 && stallMs in 1..totalMs) }

    fun check() {
        val now = clockMs()
        if (now - started >= totalMs || now - lastProgress >= stallMs) {
            throw AsrProcessingException(AsrFailureReason.AudioDecodeTimedOut, "AUDIO_DECODE_TIMED_OUT")
        }
    }

    fun progress() {
        check()
        lastProgress = clockMs()
    }
}

/** A synchronous native call owns its resources until it returns; this is NOT a hard interrupt. */
internal suspend fun <T> checkedNativeCall(timeoutMs: Long, clockMs: () -> Long, call: (checkpoint: () -> Unit) -> T): T {
    require(timeoutMs > 0)
    val context = currentCoroutineContext()
    context.ensureActive()
    val started = clockMs()
    val checkpoint = {
        context.ensureActive()
        if (clockMs() - started >= timeoutMs) {
            throw AsrProcessingException(AsrFailureReason.RecognitionTimedOut, "RECOGNITION_TIMED_OUT")
        }
    }
    val result = try {
        call(checkpoint)
    } catch (failure: Throwable) {
        context.ensureActive()
        throw failure
    }
    checkpoint()
    return result
}
