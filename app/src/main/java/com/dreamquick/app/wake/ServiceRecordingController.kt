package com.dreamquick.app.wake

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.dreamquick.core.domain.recorder.RecordingController
import com.dreamquick.core.domain.recorder.RecordingPhase
import com.dreamquick.core.domain.recorder.RecordingSession

class ServiceRecordingController(
    private val context: Context,
    private val session: RecordingSession,
) : RecordingController {
    override val state = session.state

    override fun start() {
        val id = session.requestStart() ?: return
        try {
            checkNotNull(ContextCompat.startForegroundService(context, command(RecordingForegroundService.ACTION_START, id)))
        } catch (_: Exception) {
            session.rejectStart(id, "无法启动录音服务，请确认麦克风权限后重试。")
        }
    }

    override fun stop() { sendRecordingCommand(RecordingForegroundService.ACTION_STOP) }
    override fun discard(): Boolean = sendRecordingCommand(RecordingForegroundService.ACTION_DISCARD)

    private fun sendRecordingCommand(action: String): Boolean {
        val current = state.value
        if (current.phase != RecordingPhase.RECORDING) return false
        session.reportCommandFailure(null)
        return try {
            checkNotNull(context.startService(command(action, current.sessionId)))
            true
        } catch (_: Exception) {
            session.reportCommandFailure("未能联系录音服务，请重试停止并保存。")
            false
        }
    }

    private fun command(action: String, sessionId: Long) = Intent(context, RecordingForegroundService::class.java)
        .setAction(action)
        .putExtra(RecordingForegroundService.EXTRA_SESSION_ID, sessionId)

    override suspend fun refreshPendingRecordings() = session.refreshPendingRecordings()
    override suspend fun retryPendingRecording() = session.retryPendingRecording()
    override suspend fun retainInterruptedRecording() = session.retainInterruptedRecording()
    override fun consumeSavedEvent(eventId: Int): Boolean = session.consumeSavedEvent(eventId)
    override fun elapsedDurationMs(): Long = session.elapsedDurationMs()
    override suspend fun readPeakAmplitude(): Int? = session.readPeakAmplitude()
}
