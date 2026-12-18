package com.dreamquick.core.audio

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformAudioRecorderTest {
    @Test fun `meter reports live peaks only and survives an unsupported backend`() = runTest {
        val directory = Files.createTempDirectory("recording-meter-").toFile()
        val backend = FakeRecorderBackend()
        val recorder = recorder(directory, backend)
        try {
            assertEquals(null, recorder.readPeakAmplitude())
            recorder.start()
            backend.sample = 1537
            assertEquals(1537, recorder.readPeakAmplitude())
            backend.sample = 80000
            assertEquals(32767, recorder.readPeakAmplitude())
            backend.sample = null
            assertEquals(null, recorder.readPeakAmplitude())
            assertTrue(recorder.stop().fileSizeBytes > 0)
            assertEquals(null, recorder.readPeakAmplitude())
            assertEquals(1, backend.stopCount)
        } finally { recorder.close(); directory.deleteRecursively() }
    }

    @Test fun `empty output is not reported as a completed recording`() = runTest {
        val directory = Files.createTempDirectory("recording-empty-").toFile()
        val backend = FakeRecorderBackend(FailurePoint.EMPTY_OUTPUT)
        val recorder = recorder(directory, backend)
        try {
            recorder.start()
            assertTrue(runCatching { recorder.stop() }.isFailure)
            assertFalse(recoveryStore(directory).getAll().single().finalized)
            assertEquals(1, backend.releaseCount)
        } finally { recorder.close(); directory.deleteRecursively() }
    }

    @Test fun `durable ticket precedes microphone creation and survives interruption`() = runTest {
        val directory = Files.createTempDirectory("recording-ticket-").toFile()
        val store = recoveryStore(directory)
        val backend = FakeRecorderBackend()
        val recorder = PlatformAudioRecorder(directory, RecorderBackendFactory {
            val ticket = store.getAll().single()
            assertFalse(ticket.finalized)
            assertFalse(File(ticket.audioAsset.localUri).exists())
            backend
        }, { 100L }, { 1234L }, { "recording-1" }, store)
        try {
            assertEquals(1234L, recorder.start())
            recorder.interrupt()
            recorder.interrupt()
            val restartedStore = recoveryStore(directory)
            assertTrue(restartedStore.getAll().single().finalized)
            assertTrue(backend.targetFile!!.exists())
            assertEquals(1, backend.releaseCount)
            assertEquals(1, backend.stopCount)
            restartedStore.archive("recording-1")
            assertTrue(recoveryStore(directory).getAll().isEmpty())
            assertTrue(backend.targetFile!!.exists())
        } finally { recorder.interrupt(); directory.deleteRecursively() }
    }

    @Test fun `interruption that cannot seal the file still retains the ticket and audio`() = runTest {
        val directory = Files.createTempDirectory("interrupt-unsealed-").toFile()
        val backend = FakeRecorderBackend(FailurePoint.STOP)
        val recorder = recorder(directory, backend)
        try {
            recorder.start()
            recorder.interrupt()
            assertFalse(recoveryStore(directory).getAll().single().finalized)
            assertTrue(backend.targetFile!!.exists())
            assertEquals(1, backend.stopCount)
            assertEquals(1, backend.releaseCount)
        } finally { recorder.close(); directory.deleteRecursively() }
    }

    @Test fun `ticket write failure never opens the microphone`() = runTest {
        val directory = Files.createTempDirectory("recording-ticket-failure-").toFile()
        val invalidDirectory = File(directory, "index").apply { writeText("not a directory") }
        var opened = false
        val recorder = PlatformAudioRecorder(directory, RecorderBackendFactory {
            opened = true
            FakeRecorderBackend()
        }, { 0L }, { 1234L }, { "recording-1" }, FileRecordingRecoveryStore(invalidDirectory))
        try {
            val failure = runCatching { recorder.start() }.exceptionOrNull()
            assertTrue(failure!!.message!!.contains("尚未开始录音"))
            assertFalse(opened)
            assertFalse(File(directory, "recording-1.m4a").exists())
        } finally { directory.deleteRecursively() }
    }

    @Test fun `stop failure retains ticket and interrupted audio instead of deleting it`() = runTest {
        val directory = Files.createTempDirectory("recording-stop-failure-").toFile()
        val backend = FakeRecorderBackend(FailurePoint.STOP)
        val recorder = recorder(directory, backend)
        try {
            recorder.start()
            assertTrue(runCatching { recorder.stop() }.isFailure)
            recorder.close()
            assertTrue(backend.targetFile!!.exists())
            assertFalse(recoveryStore(directory).getAll().single().finalized)
            assertEquals(1, backend.releaseCount)
        } finally { directory.deleteRecursively() }
    }

    @Test
    fun `cancel releases active recorder and discards target exactly once`() = runTest {
        val directory = Files.createTempDirectory("dreamquick-recorder-").toFile()
        val backend = FakeRecorderBackend()
        val recorder = recorder(directory, backend)
        try {
            recorder.start()
            val target = backend.targetFile!!
            assertTrue(target.exists())

            recorder.cancel()
            recorder.cancel()
            recorder.close()

            assertEquals(1, backend.resetCount)
            assertEquals(1, backend.releaseCount)
            assertFalse(target.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `start rejects an existing recording session without creating another recorder`() = runTest {
        val directory = Files.createTempDirectory("dreamquick-recorder-").toFile()
        val backend = FakeRecorderBackend()
        var factoryCalls = 0
        val recorder = recorder(
            directory = directory,
            backendFactory = {
                factoryCalls += 1
                backend
            },
        )
        try {
            recorder.start()

            val failure = runCatching { recorder.start() }.exceptionOrNull()

            assertTrue(failure is IllegalStateException)
            assertEquals(1, factoryCalls)
        } finally {
            recorder.cancel()
            directory.deleteRecursively()
        }
    }

    @Test
    fun `prepare failure releases recorder and removes only its incomplete target`() = runTest {
        assertStartFailureCleansTarget(FailurePoint.PREPARE)
    }

    @Test
    fun `start failure releases recorder and removes only its incomplete target`() = runTest {
        assertStartFailureCleansTarget(FailurePoint.START)
    }

    @Test
    fun `successful stop keeps completed target when cancel is called later`() = runTest {
        val directory = Files.createTempDirectory("dreamquick-recorder-").toFile()
        val backend = FakeRecorderBackend()
        var elapsed = 100L
        val ids = ArrayDeque(listOf("recording-1", "audio-1"))
        val recorder = PlatformAudioRecorder(
            recordingsDirectory = directory,
            recorderFactory = RecorderBackendFactory { backend },
            elapsedRealtime = { elapsed },
            currentTimeMillis = { 1_700_000_000_000L },
            idFactory = { ids.removeFirst() },
            recoveryStore = recoveryStore(directory),
        )
        try {
            recorder.start()
            elapsed = 1_100L

            val asset = recorder.stop()
            recorder.cancel()

            assertEquals(1_000L, asset.durationMs)
            assertEquals(1, backend.stopCount)
            assertEquals(1, backend.releaseCount)
            assertTrue(File(asset.localUri).exists())
            assertEquals("recording-1", asset.dreamEntryId)
            assertEquals("audio-1", asset.id)
            // Simulate losing process memory before StopRecordingUseCase writes final metadata.
            val restored = recoveryStore(directory).getAll().single()
            assertTrue(restored.finalized)
            assertEquals(asset, restored.audioAsset)
        } finally {
            directory.deleteRecursively()
        }
    }

    private suspend fun assertStartFailureCleansTarget(failurePoint: FailurePoint) {
        val directory = Files.createTempDirectory("dreamquick-recorder-").toFile()
        val unrelated = File(directory, "existing.m4a").apply { writeText("keep") }
        val backend = FakeRecorderBackend(failurePoint)
        val recorder = recorder(directory, backend)
        try {
            val failure = runCatching { recorder.start() }.exceptionOrNull()

            assertTrue(failure is IllegalStateException)
            assertEquals(1, backend.releaseCount)
            assertFalse(backend.targetFile!!.exists())
            assertTrue(unrelated.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun recorder(
        directory: File,
        backend: FakeRecorderBackend,
    ): PlatformAudioRecorder {
        return recorder(directory, backendFactory = { backend })
    }

    private fun recorder(
        directory: File,
        backendFactory: () -> RecorderBackend,
    ): PlatformAudioRecorder {
        return PlatformAudioRecorder(
            recordingsDirectory = directory,
            recorderFactory = RecorderBackendFactory { backendFactory() },
            elapsedRealtime = { 100L },
            currentTimeMillis = { 1_700_000_000_000L },
            idFactory = { "recording-1" },
            recoveryStore = recoveryStore(directory),
        )
    }

    private fun recoveryStore(directory: File) = FileRecordingRecoveryStore(File(directory, "index")) {
        if (it.readText() == "completed audio") 1_000L else null
    }
}

private enum class FailurePoint {
    PREPARE,
    START,
    STOP,
    EMPTY_OUTPUT,
}

private class FakeRecorderBackend(
    private val failurePoint: FailurePoint? = null,
) : RecorderBackend {
    var targetFile: File? = null
    var resetCount = 0
    var stopCount = 0
    var releaseCount = 0
    var sample: Int? = 0

    override fun peakAmplitude(): Int = checkNotNull(sample)

    override fun configure(targetFile: File) {
        this.targetFile = targetFile
        targetFile.writeText("incomplete audio")
    }

    override fun prepare() {
        check(failurePoint != FailurePoint.PREPARE) { "prepare failed" }
    }

    override fun start() {
        check(failurePoint != FailurePoint.START) { "start failed" }
    }

    override fun stop() {
        stopCount += 1
        check(failurePoint != FailurePoint.STOP) { "stop failed" }
        targetFile!!.writeText(if (failurePoint == FailurePoint.EMPTY_OUTPUT) "" else "completed audio")
    }

    override fun reset() {
        resetCount += 1
    }

    override fun release() {
        releaseCount += 1
    }
}
