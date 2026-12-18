package com.dreamquick.core.database.repository

import com.dreamquick.core.database.dao.DreamAudioAssetDao
import com.dreamquick.core.database.entity.DreamAudioAssetEntity
import com.dreamquick.core.model.audio.SourceAudioState
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomAudioRepositoryTest {
    @Test
    fun interruptedDeletionIsCompletedOnRefreshAndRemainsIdempotent() = runBlocking {
        val file = Files.createTempFile("pending-delete", ".wav").toFile()
        val dao = FakeDreamAudioAssetDao(DreamAudioAssetEntity(
            id = "pending", dreamEntryId = "dream", localUri = file.absolutePath,
            fileFormat = "wav", durationMs = 1L, fileSizeBytes = 0L, createdAt = 1L,
            sourceAudioState = SourceAudioState.DeletedByUser.name,
        ))
        try {
            val repository = RoomAudioRepository(dao)
            assertEquals(SourceAudioState.DeletedByUser, repository.refreshSourceAudioState("dream"))
            assertFalse(file.exists())
            assertEquals(SourceAudioState.DeletedByUser, repository.deleteSourceAudio("dream"))
            assertEquals(SourceAudioState.DeletedByUser, repository.refreshSourceAudioState("dream"))
            assertEquals(SourceAudioState.DeletedByUser.name, dao.asset?.sourceAudioState)
        } finally {
            file.delete()
        }
    }

    @Test
    fun pendingDeletionFailureIsReportedWithoutRemovingDirectoryOrClearingIntent() = runBlocking {
        val directory = Files.createTempDirectory("pending-delete").toFile()
        val dao = FakeDreamAudioAssetDao(DreamAudioAssetEntity(
            id = "pending", dreamEntryId = "dream", localUri = directory.absolutePath,
            fileFormat = "wav", durationMs = 1L, fileSizeBytes = 0L, createdAt = 1L,
            sourceAudioState = SourceAudioState.DeletedByUser.name,
        ))
        try {
            val repository = RoomAudioRepository(dao)
            for (refresh in listOf(true, false)) {
                val result = runCatching {
                    if (refresh) repository.refreshSourceAudioState("dream") else repository.deleteSourceAudio("dream")
                }
                assertTrue(result.exceptionOrNull() is com.dreamquick.core.domain.repository.SourceAudioDeletionIncompleteException)
                assertTrue(directory.isDirectory)
                assertEquals(SourceAudioState.DeletedByUser.name, dao.asset?.sourceAudioState)
            }
        } finally {
            directory.delete()
        }
    }

    @Test
    fun deleteSourceAudio_persistsUserIntentBeforeRemovingFile() = runBlocking {
        val audioFile = Files.createTempFile("dream-audio", ".wav").toFile()
        Files.write(audioFile.toPath(), byteArrayOf(1))
        val dao = FakeDreamAudioAssetDao(
            DreamAudioAssetEntity(
                id = "asset-1",
                dreamEntryId = "dream-1",
                localUri = audioFile.absolutePath,
                fileFormat = "wav",
                durationMs = 1_000L,
                fileSizeBytes = audioFile.length(),
                createdAt = 1L,
                sourceAudioState = SourceAudioState.Available.name,
            ),
        )

        try {
            val result = RoomAudioRepository(dao).deleteSourceAudio("dream-1")

            assertEquals(SourceAudioState.DeletedByUser, result)
            assertFalse(audioFile.exists())
            assertEquals(SourceAudioState.DeletedByUser.name, dao.asset?.sourceAudioState)
            assertTrue(dao.stateWasPersistedWhileFileExisted.get())
        } finally {
            audioFile.delete()
        }
    }

    @Test
    fun deleteSourceAudio_marksExistingRecordMissingWhenFileIsAbsent() = runBlocking {
        val dao = FakeDreamAudioAssetDao(
            DreamAudioAssetEntity(
                id = "asset-2",
                dreamEntryId = "dream-2",
                localUri = "${System.getProperty("java.io.tmpdir")}\\missing-dream-audio.wav",
                fileFormat = "wav",
                durationMs = 1_000L,
                fileSizeBytes = 1L,
                createdAt = 1L,
                sourceAudioState = SourceAudioState.Available.name,
            ),
        )

        val result = RoomAudioRepository(dao).deleteSourceAudio("dream-2")

        assertEquals(SourceAudioState.MissingUnexpectedly, result)
        assertEquals(SourceAudioState.MissingUnexpectedly.name, dao.asset?.sourceAudioState)
    }

    @Test
    fun deleteSourceAudio_doesNotRemoveFileWhenStateWriteFails() = runBlocking {
        val audioFile = Files.createTempFile("dream-audio", ".wav").toFile()
        Files.write(audioFile.toPath(), byteArrayOf(1))
        val dao = FakeDreamAudioAssetDao(
            asset = DreamAudioAssetEntity(
                id = "asset-3",
                dreamEntryId = "dream-3",
                localUri = audioFile.absolutePath,
                fileFormat = "wav",
                durationMs = 1_000L,
                fileSizeBytes = audioFile.length(),
                createdAt = 1L,
                sourceAudioState = SourceAudioState.Available.name,
            ),
            failOnStateUpdate = true,
        )

        try {
            var thrown = false
            try {
                RoomAudioRepository(dao).deleteSourceAudio("dream-3")
            } catch (_: IllegalStateException) {
                thrown = true
            }

            assertTrue(thrown)
            assertTrue(audioFile.exists())
        } finally {
            audioFile.delete()
        }
    }
}

private class FakeDreamAudioAssetDao(
    var asset: DreamAudioAssetEntity?,
    private val failOnStateUpdate: Boolean = false,
) : DreamAudioAssetDao {
    val stateWasPersistedWhileFileExisted = AtomicBoolean(false)

    override suspend fun insert(asset: DreamAudioAssetEntity) {
        this.asset = asset
    }

    override suspend fun getMainAudio(dreamEntryId: String): DreamAudioAssetEntity? {
        return asset?.takeIf { it.dreamEntryId == dreamEntryId }
    }

    override suspend fun getMainAudioLocalUri(dreamEntryId: String): String? {
        return getMainAudio(dreamEntryId)?.localUri
    }

    override suspend fun updateSourceAudioState(
        dreamEntryId: String,
        sourceAudioState: String,
    ) {
        if (failOnStateUpdate) {
            throw IllegalStateException("state update failed")
        }
        val current = getMainAudio(dreamEntryId) ?: return
        stateWasPersistedWhileFileExisted.set(java.io.File(current.localUri).exists())
        asset = current.copy(sourceAudioState = sourceAudioState)
    }
}
