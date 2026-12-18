package com.dreamquick.core.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import com.dreamquick.core.domain.recorder.AudioRecorder
import com.dreamquick.core.domain.recorder.RecordingRecoveryStore
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.audio.PendingRecordingRecovery
import com.dreamquick.core.model.dream.DreamSourceType
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PlatformAudioRecorder internal constructor(
    private val recordingsDirectory: File,
    private val recorderFactory: RecorderBackendFactory,
    private val elapsedRealtime: () -> Long,
    private val currentTimeMillis: () -> Long,
    private val idFactory: () -> String,
    private val recoveryStore: RecordingRecoveryStore,
) : AudioRecorder {
    constructor(context: Context, recoveryStore: RecordingRecoveryStore) : this(
        recordingsDirectory = File(context.filesDir, "recordings"),
        recorderFactory = AndroidRecorderBackendFactory(context),
        elapsedRealtime = SystemClock::elapsedRealtime,
        currentTimeMillis = System::currentTimeMillis,
        idFactory = { UUID.randomUUID().toString() },
        recoveryStore = recoveryStore,
    )

    private val lock = Any()
    private var activeSession: ActiveSession? = null

    override suspend fun start(): Long = withContext(Dispatchers.IO) {
        synchronized(lock) {
            check(activeSession == null) { "A recording session is already active." }
            check(recordingsDirectory.isDirectory || recordingsDirectory.mkdirs()) {
                "Failed to create recordings directory."
            }

            val entryId = idFactory()
            val audioId = idFactory()
            require(listOf(entryId, audioId).all { it.matches(Regex("[A-Za-z0-9_-]+")) })
            val targetFile = File(recordingsDirectory, "$audioId.m4a")
            check(!targetFile.exists()) { "Recording target already exists." }
            val recordedAt = currentTimeMillis()
            val recovery = PendingRecordingRecovery(
                entryId, recordedAt, recordedAt, DreamSourceType.MANUAL,
                DreamAudioAsset(audioId, entryId, targetFile.absolutePath, "m4a", 0L, 0L, recordedAt),
                finalized = false,
            )
            // No microphone or output file is opened before this write succeeds.
            recoveryStore.save(recovery)
            var backend: RecorderBackend? = null
            try {
                backend = recorderFactory.create()
                backend.configure(targetFile)
                backend.prepare()
                backend.start()
                activeSession = ActiveSession(
                    backend = backend,
                    outputFile = targetFile,
                    startedAtElapsedMs = elapsedRealtime(),
                    recovery = recovery,
                )
                recordedAt
            } catch (throwable: Throwable) {
                backend?.let { runCatching(it::release).onFailure(throwable::addSuppressed) }
                deleteIncompleteTarget(targetFile, throwable)
                if (!targetFile.exists()) {
                    runCatching { recoveryStore.remove(entryId) }.onFailure(throwable::addSuppressed)
                }
                throw throwable
            }
        }
    }

    override suspend fun readPeakAmplitude(): Int? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val session = activeSession ?: return@synchronized null
            try {
                session.backend.peakAmplitude()?.coerceIn(0, 32767)
            } catch (_: RuntimeException) {
                // Some devices do not expose a meter. Never invent samples or interrupt the take.
                null
            }
        }
    }

    override suspend fun stop(): DreamAudioAsset = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val session = activeSession ?: error("No active recording session.")
            try {
                session.backend.stop()
            } finally {
                activeSession = null
                runCatching(session.backend::release)
            }

            check(session.outputFile.isFile && session.outputFile.length() > 0L) {
                "未录到可保存的音频，请检查待恢复录音后重试。"
            }
            session.recovery.audioAsset.copy(
                durationMs = (elapsedRealtime() - session.startedAtElapsedMs).coerceAtLeast(0L),
                fileSizeBytes = session.outputFile.length(),
            )
        }
    }

    override fun cancel() {
        synchronized(lock) {
            val session = activeSession ?: return
            activeSession = null
            runCatching(session.backend::reset)
            runCatching(session.backend::release)
            recoveryStore.archive(session.recovery.dreamEntryId)
            if (session.outputFile.exists()) {
                check(session.outputFile.delete()) { "录音已停止，但文件未能删除，仍保留在手机中。" }
            }
        }
    }

    override fun interrupt() {
        synchronized(lock) {
            val session = activeSession ?: return
            activeSession = null
            // Orderly destruction can still seal the file; an abrupt process kill may skip this.
            runCatching(session.backend::stop)
            runCatching(session.backend::release)
        }
    }

    private fun deleteIncompleteTarget(targetFile: File, cause: Throwable) {
        if (targetFile.exists() && !targetFile.delete()) {
            cause.addSuppressed(
                IllegalStateException("Failed to delete incomplete recording ${targetFile.absolutePath}."),
            )
        }
    }
}

internal fun interface RecorderBackendFactory {
    fun create(): RecorderBackend
}

internal interface RecorderBackend {
    fun configure(targetFile: File)

    fun prepare()

    fun start()

    fun peakAmplitude(): Int? = null

    fun stop()

    fun reset()

    fun release()
}

private data class ActiveSession(
    val backend: RecorderBackend,
    val outputFile: File,
    val startedAtElapsedMs: Long,
    val recovery: PendingRecordingRecovery,
)

private class AndroidRecorderBackendFactory(
    private val context: Context,
) : RecorderBackendFactory {
    override fun create(): RecorderBackend {
        return AndroidRecorderBackend(context)
    }
}

private class AndroidRecorderBackend(
    context: Context,
) : RecorderBackend {
    @Suppress("DEPRECATION")
    private val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(context)
    } else {
        MediaRecorder()
    }

    override fun configure(targetFile: File) {
        mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        mediaRecorder.setOutputFile(targetFile.absolutePath)
    }

    override fun prepare() = mediaRecorder.prepare()

    override fun start() = mediaRecorder.start()

    override fun peakAmplitude(): Int = mediaRecorder.maxAmplitude

    override fun stop() = mediaRecorder.stop()

    override fun reset() = mediaRecorder.reset()

    override fun release() = mediaRecorder.release()
}
