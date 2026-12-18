package com.dreamquick.core.database.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dreamquick.core.database.db.DreamDatabase
import com.dreamquick.core.database.entity.DreamAudioAssetEntity
import com.dreamquick.core.database.entity.DreamEntryEntity
import com.dreamquick.core.database.mapper.toEntity
import com.dreamquick.core.model.transcript.TranscriptData
import com.dreamquick.core.model.transcript.TranscriptStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomTranscriptionWorkflowRepositoryTest {
    @Test
    fun queuedWorkCanBeRedeliveredButCancelledAndLateResultsCannotPublish() = runBlocking {
        withDatabase { database, repository ->
            assertNull(repository.enqueueTranscription("dream-1", automatic = true))
            val job = checkNotNull(repository.enqueueTranscription("dream-1", automatic = false))
            assertNull(repository.enqueueTranscription("dream-1", automatic = false))
            assertEquals(listOf(job), repository.resetInterruptedAndListQueued())
            assertEquals(job.id, repository.claimQueued(job.id)?.id)
            assertNull(repository.claimQueued(job.id))
            assertEquals(job.id, repository.cancelCurrent("dream-1"))
            val next = checkNotNull(repository.enqueueTranscription("dream-1", automatic = false))
            assertEquals(2, next.attemptCount)
            assertTrue(runCatching { repository.markTranscriptionSucceeded(job.id, transcript("late", 0, null)) }.isFailure)
            repository.markTranscriptionFailed("dream-1", job.id, "INTERRUPTED", null)
            assertEquals("CANCELED", database.processingJobDao().transcriptionById(job.id)?.status)
            assertEquals("PENDING", database.dreamEntryDao().getById("dream-1")?.processingStatus)
            assertEquals(1, database.dreamTranscriptDao().listVersions("dream-1").size)
            repository.claimQueued(next.id)
            assertTrue(repository.resetInterruptedAndListQueued().isEmpty())
            assertEquals("INTERRUPTED", database.processingJobDao().transcriptionById(next.id)?.errorCode)
            assertNull(repository.enqueueTranscription("dream-1", automatic = true))
        }
    }

    @Test
    fun deletedAudioCannotAcceptLateAsr() = runBlocking {
        withDatabase { database, repository ->
            val job = repository.startTranscription("dream-1")
            database.dreamAudioAssetDao().updateSourceAudioState("dream-1", "DeletedByUser")
            assertTrue(runCatching { repository.markTranscriptionSucceeded(job.id, transcript("late", 0, null)) }.isFailure)
            assertEquals("edited-old", database.dreamTranscriptDao().getLatest("dream-1")?.transcriptTextEdited)
        }
    }

    @Test
    fun successPersistsNewVersionWithoutOverwritingPreviouslyEditedText() = runBlocking {
        withDatabase { database, repository ->
            val job = repository.startTranscription("dream-1")
            val saved = repository.markTranscriptionSucceeded(job.id, transcript("new", 0, null))

            assertEquals(2, saved.version)
            assertEquals("raw-new", database.dreamTranscriptDao().getLatest("dream-1")?.transcriptText)
            assertEquals("normalized-new", database.dreamTranscriptDao().getLatest("dream-1")?.transcriptTextNormalized)
            assertNull(database.dreamTranscriptDao().getLatest("dream-1")?.transcriptTextEdited)
            assertEquals("edited-old", database.dreamTranscriptDao().getVersion("dream-1", 1)?.transcriptTextEdited)
            assertEquals(2, database.dreamEntryDao().getById("dream-1")?.transcriptVersion)
            assertEquals("kept title", database.dreamEntryDao().getById("dream-1")?.titleFinal)
            assertEquals("COMPLETED", database.dreamEntryDao().getById("dream-1")?.processingStatus)
            assertEquals("SUCCESS", database.processingJobDao().getLatestJob("dream-1", "TRANSCRIBE")?.status)
        }
    }

    @Test
    fun failedDreamUpdateRollsBackTranscriptInsertAndJobCompletion() = runBlocking {
        withDatabase { database, repository ->
            val job = repository.startTranscription("dream-1")
            database.openHelper.writableDatabase.execSQL(
                """
                CREATE TRIGGER reject_transcript_version BEFORE UPDATE OF transcript_version ON dream_entry
                BEGIN SELECT RAISE(ABORT, 'test write failure'); END
                """.trimIndent(),
            )

            val failure = runCatching {
                repository.markTranscriptionSucceeded(job.id, transcript("new", 0, null))
            }.exceptionOrNull()

            assertTrue(failure != null)
            assertEquals(1, database.dreamTranscriptDao().listVersions("dream-1").size)
            assertEquals("edited-old", database.dreamTranscriptDao().getLatest("dream-1")?.transcriptTextEdited)
            assertEquals(1, database.dreamEntryDao().getById("dream-1")?.transcriptVersion)
            assertEquals("TRANSCRIBING", database.dreamEntryDao().getById("dream-1")?.processingStatus)
            assertEquals("RUNNING", database.processingJobDao().getLatestJob("dream-1", "TRANSCRIBE")?.status)
        }
    }

    private suspend fun withDatabase(
        block: suspend (DreamDatabase, RoomTranscriptionWorkflowRepository) -> Unit,
    ) {
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            DreamDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            database.dreamEntryDao().insert(
                DreamEntryEntity(
                    id = "dream-1", createdAt = 1L, recordedAt = 1L, updatedAt = 1L,
                    sourceType = "MANUAL", titleFinal = "kept title", titleAi = null,
                    summaryFinal = null, summaryAi = null, reviewStatus = "UNREVIEWED",
                    aiResultVersion = 0, confirmedTagsJson = "[]", processingStatus = "COMPLETED",
                    transcriptVersion = 1, deletedAt = null,
                ),
            )
            database.dreamAudioAssetDao().insert(
                DreamAudioAssetEntity("audio-1", "dream-1", "test.m4a", "m4a", 1000, 512, 1, "Available"),
            )
            database.dreamTranscriptDao().insert(transcript("old", 1, "edited-old").toEntity())
            block(
                database,
                RoomTranscriptionWorkflowRepository(
                    database, database.dreamEntryDao(), database.dreamTranscriptDao(), database.processingJobDao(),
                ),
            )
        } finally {
            database.close()
        }
    }

    private fun transcript(id: String, version: Int, edited: String?) = TranscriptData(
        id = id, dreamEntryId = "dream-1", version = version,
        transcriptText = "raw-$id", transcriptTextNormalized = "normalized-$id", transcriptTextEdited = edited,
        languageCode = "zh-CN", engineType = "local", engineName = "test", confidenceAvg = null,
        status = TranscriptStatus.SUCCESS, errorCode = null, createdAt = 1L,
    )
}
