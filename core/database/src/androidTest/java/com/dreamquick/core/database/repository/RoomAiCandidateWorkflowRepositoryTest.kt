package com.dreamquick.core.database.repository

import com.dreamquick.core.database.mapper.toModel
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dreamquick.core.database.db.DreamDatabase
import com.dreamquick.core.database.entity.DreamEntryEntity
import com.dreamquick.core.model.ai.AiResultData
import com.dreamquick.core.model.ai.AiResultStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomAiCandidateWorkflowRepositoryTest {
    @Test
    fun candidateRoundTripRetainsProvenanceAndReflection() = verifyWorkflow(failUpdate = false)

    @Test
    fun failedReviewUpdateRollsBackCandidateAndSnapshot() = verifyWorkflow(failUpdate = true)

    private fun verifyWorkflow(failUpdate: Boolean) = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            DreamDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            database.dreamEntryDao().insert(
                DreamEntryEntity(
                    id = "dream-1",
                    createdAt = 1L,
                    recordedAt = 2L,
                    updatedAt = 3L,
                    sourceType = "MANUAL",
                    titleFinal = "user title",
                    titleAi = null,
                    summaryFinal = null,
                    summaryAi = null,
                    reviewStatus = "CONFIRMED",
                    aiResultVersion = 0,
                    confirmedTagsJson = "[]",
                    processingStatus = "COMPLETED",
                    transcriptVersion = 1,
                    deletedAt = null,
                ),
            )
            val repository = RoomAiCandidateWorkflowRepository(
                database = database,
                aiResultDao = database.aiResultDao(),
                dreamEntryDao = database.dreamEntryDao(),
            )

            if (failUpdate) database.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER reject_review BEFORE UPDATE OF review_status ON dream_entry " +
                    "BEGIN SELECT RAISE(ABORT, 'test rejection'); END",
            )
            val outcome = runCatching { repository.saveCandidatesAndMarkUnreviewed(
                aiResultData = AiResultData(
                    id = "ai-1",
                    dreamEntryId = "dream-1",
                    version = 0,
                    titleCandidate = null,
                    summaryCandidate = null,
                    emotionCandidates = emptyList(),
                    characterCandidates = emptyList(),
                    sceneCandidates = emptyList(),
                    motifCandidates = emptyList(),
                    modelType = "rule",
                    modelName = "test",
                    status = AiResultStatus.PARTIAL,
                    errorCode = null,
                    createdAt = 4L,
                    sourceTranscriptVersion = 1,
                    sourceTranscriptHash = "hash",
                    reflection = com.dreamquick.core.model.ai.AiReflection(
                        listOf(com.dreamquick.core.model.ai.AiReflectionSection("r1", "title", "body", listOf("ref"))),
                        "not a diagnosis",
                    ),
                ),
            ) }

            val entry = database.dreamEntryDao().getById("dream-1")
            if (failUpdate) {
                org.junit.Assert.assertTrue(outcome.isFailure)
                org.junit.Assert.assertNull(database.aiResultDao().getLatest("dream-1"))
                assertEquals(0, entry?.aiResultVersion)
                assertEquals("CONFIRMED", entry?.reviewStatus)
                assertEquals("user title", entry?.titleFinal)
                org.junit.Assert.assertNull(entry?.titleAi)
                return@runBlocking
            }
            val saved = outcome.getOrThrow()
            val loaded = database.aiResultDao().getLatest("dream-1")!!.toModel()
            assertEquals(saved, loaded)
            assertEquals("user title", entry?.titleFinal)
            assertEquals(1, saved.version)
            assertEquals(1, entry?.aiResultVersion)
            assertEquals("UNREVIEWED", entry?.reviewStatus)
            assertEquals(1, database.aiResultDao().getLatest("dream-1")?.version)
        } finally {
            database.close()
        }
    }
}
