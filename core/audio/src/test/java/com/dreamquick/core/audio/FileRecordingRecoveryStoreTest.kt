package com.dreamquick.core.audio

import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.audio.PendingRecordingRecovery
import com.dreamquick.core.model.dream.DreamSourceType
import java.nio.file.Files
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import java.io.DataOutputStream
import java.io.IOException
import org.junit.Test

class FileRecordingRecoveryStoreTest {
    @Test fun `a corrupt ticket is isolated without losing valid or damaged recordings`() {
        val directory = Files.createTempDirectory("recovery-scan-").toFile()
        try {
            val audio = File(directory, "valid.m4a").apply { writeText("audio") }
            val damaged = File(directory, "damaged.dqrec").apply { writeText("short") }
            val store = FileRecordingRecoveryStore(directory)
            val valid = pendingRecovery(audio)
            store.save(valid)
            val result = store.scan()
            assertEquals(1, result.unreadableCount)
            assertEquals(listOf(valid), result.recordings)
            assertEquals("short", damaged.readText())
            assertEquals("audio", audio.readText())
            assertTrue(runCatching { store.getAll() }.isFailure)
            assertEquals(valid, FileRecordingRecoveryStore(directory).get("dream-1"))
        } finally { directory.deleteRecursively() }
    }

    @Test fun `completion index failure is recoverable by a new store using prepared ticket`() {
        val directory = Files.createTempDirectory("prepared-recovery-").toFile()
        val audio = File(directory, "audio.m4a")
        val prepared = pendingRecovery(audio).copy(finalized = false)
        val store = FileRecordingRecoveryStore(directory) { 42000L }
        try {
            store.save(prepared)
            audio.writeText("sealed audio")
            val blocker = File(directory, "dream-1.dqrec.tmp").apply { mkdir() }
            File(blocker, "block").writeText("block")
            assertTrue(runCatching { store.save(pendingRecovery(audio)) }.isFailure)
            val restarted = FileRecordingRecoveryStore(directory) { 42000L }
            assertEquals(pendingRecovery(audio), restarted.getAll().single())
            assertTrue(audio.exists())
        } finally { directory.deleteRecursively() }
    }

    @Test fun `unsealed or missing audio stays interrupted and archiving keeps existing bytes`() {
        val directory = Files.createTempDirectory("interrupted-recovery-").toFile()
        val audio = File(directory, "audio.m4a")
        try {
            val store = FileRecordingRecoveryStore(directory) { null }
            store.save(pendingRecovery(audio).copy(finalized = false))
            assertFalse(store.getAll().single().finalized)
            audio.writeText("unsealed")
            assertFalse(store.getAll().single().finalized)
            store.archive("dream-1")
            assertTrue(FileRecordingRecoveryStore(directory).getAll().isEmpty())
            assertEquals("unsealed", audio.readText())
            assertTrue(File(directory, "dream-1.dqretained").isFile)
        } finally { directory.deleteRecursively() }
    }

    @Test fun `inspection IO failure is not mislabeled as an unrecoverable recording`() {
        val directory = Files.createTempDirectory("inspection-io-").toFile()
        val audio = File(directory, "audio.m4a").apply { writeText("audio") }
        try {
            val store = FileRecordingRecoveryStore(directory) { throw IOException("storage offline") }
            store.save(pendingRecovery(audio).copy(finalized = false))
            assertTrue(runCatching { store.getAll() }.exceptionOrNull() is IOException)
            assertEquals(1, store.scan().unreadableCount)
            assertTrue(store.scan().recordings.isEmpty())
            assertTrue(File(directory, "dream-1.dqrec").exists())
            assertTrue(audio.exists())
        } finally { directory.deleteRecursively() }
    }

    @Test fun `v1 recovery ticket remains readable after v2 upgrade`() {
        val directory = Files.createTempDirectory("legacy-recovery-").toFile()
        val audio = File(directory, "audio.m4a").apply { writeText("sealed audio") }
        val expected = pendingRecovery(audio)
        try {
            DataOutputStream(File(directory, "dream-1.dqrec").outputStream()).use { out ->
                out.writeUTF("DREAMQUICK_RECORDING_RECOVERY")
                out.writeInt(1)
                out.writeUTF(expected.dreamEntryId)
                out.writeLong(expected.recordedAt)
                out.writeLong(expected.createdAt)
                out.writeUTF(expected.sourceType.name)
                val asset = expected.audioAsset
                out.writeUTF(asset.id)
                out.writeUTF(asset.dreamEntryId)
                out.writeUTF(asset.localUri)
                out.writeUTF(asset.fileFormat)
                out.writeLong(asset.durationMs)
                out.writeLong(asset.fileSizeBytes)
                out.writeLong(asset.createdAt)
                out.writeUTF(asset.sourceAudioState.name)
            }
            assertEquals(expected, FileRecordingRecoveryStore(directory).get("dream-1"))
        } finally { directory.deleteRecursively() }
    }

    @Test
    fun `failed index write remains discoverable until explicit retry commits it`() =
        verifyFailedWrite("dream-1.dqrec.tmp")

    @Test
    fun `failed atomic replacement retains recovery metadata`() = verifyFailedWrite("dream-1.dqrec")

    private fun verifyFailedWrite(blockedName: String) {
        val directory = Files.createTempDirectory("recovery-write-failure").toFile()
        val audio = File(directory, "completed.m4a").apply { writeText("completed audio") }
        val blocker = File(directory, blockedName).apply { mkdir() }
        val child = File(blocker, "block").apply { writeText("block") }
        try {
            val expected = pendingRecovery(audio)
            val store = FileRecordingRecoveryStore(directory)
            repeat(2) {
                assertTrue(runCatching { store.save(expected) }.isFailure)
                assertEquals(expected, store.get(expected.dreamEntryId))
                assertEquals(listOf(expected), store.getAll())
                assertTrue(audio.exists())
            }
            child.delete()
            blocker.delete()
            store.save(expected)
            assertEquals(expected, FileRecordingRecoveryStore(directory).get(expected.dreamEntryId))
            store.remove(expected.dreamEntryId)
            assertTrue(store.getAll().isEmpty())
            assertTrue(audio.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `pending recording survives store recreation`() {
        val recoveryDirectory = Files.createTempDirectory("dreamquick-recovery-").toFile()
        val audioFile = Files.createTempFile("dreamquick-audio-", ".m4a").toFile().apply {
            writeText("completed audio")
        }
        try {
            val expected = pendingRecovery(audioFile)

            FileRecordingRecoveryStore(recoveryDirectory).save(expected)
            val restored = FileRecordingRecoveryStore(recoveryDirectory).get(expected.dreamEntryId)

            assertEquals(expected, restored)
            assertEquals(listOf(expected), FileRecordingRecoveryStore(recoveryDirectory).getAll())
            assertTrue(audioFile.exists())
        } finally {
            recoveryDirectory.deleteRecursively()
            audioFile.delete()
        }
    }
}

private fun pendingRecovery(audioFile: java.io.File): PendingRecordingRecovery {
    return PendingRecordingRecovery(
        dreamEntryId = "dream-1",
        recordedAt = 1_700_000_000_000L,
        createdAt = 1_700_000_001_000L,
        sourceType = DreamSourceType.MANUAL,
        audioAsset = DreamAudioAsset(
            id = "audio-1",
            dreamEntryId = "dream-1",
            localUri = audioFile.absolutePath,
            fileFormat = "m4a",
            durationMs = 42_000L,
            fileSizeBytes = audioFile.length(),
            createdAt = 1_700_000_001_000L,
        ),
    )
}
