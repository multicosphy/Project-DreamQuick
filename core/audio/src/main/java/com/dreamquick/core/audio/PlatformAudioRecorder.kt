package com.dreamquick.core.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import com.dreamquick.core.domain.recorder.AudioRecorder
import com.dreamquick.core.model.audio.DreamAudioAsset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class PlatformAudioRecorder(
    private val context: Context,
) : AudioRecorder {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtElapsedMs: Long = 0L

    override suspend fun start() = withContext(Dispatchers.IO) {
        val recordingsDir = File(context.filesDir, "recordings").apply { mkdirs() }
        val targetFile = File(recordingsDir, "${UUID.randomUUID()}.m4a")
        val mediaRecorder = buildRecorder(targetFile)

        mediaRecorder.prepare()
        mediaRecorder.start()

        recorder = mediaRecorder
        outputFile = targetFile
        startedAtElapsedMs = SystemClock.elapsedRealtime()
    }

    override suspend fun stop(dreamEntryId: String): DreamAudioAsset = withContext(Dispatchers.IO) {
        val activeRecorder = recorder ?: error("No active recording session.")
        val activeFile = outputFile ?: error("No output file for active recording.")

        try {
            activeRecorder.stop()
        } catch (runtimeException: RuntimeException) {
            activeFile.delete()
            throw runtimeException
        } finally {
            activeRecorder.release()
            recorder = null
            outputFile = null
        }

        val durationMs = (SystemClock.elapsedRealtime() - startedAtElapsedMs).coerceAtLeast(0L)

        DreamAudioAsset(
            id = UUID.randomUUID().toString(),
            dreamEntryId = dreamEntryId,
            localUri = activeFile.absolutePath,
            fileFormat = "m4a",
            durationMs = durationMs,
            fileSizeBytes = activeFile.length(),
            createdAt = System.currentTimeMillis(),
        )
    }

    @Suppress("DEPRECATION")
    private fun buildRecorder(targetFile: File): MediaRecorder {
        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            MediaRecorder()
        }

        return mediaRecorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setOutputFile(targetFile.absolutePath)
        }
    }
}
