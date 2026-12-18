package com.dreamquick.core.database.repository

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
class RoomAiResultRepositoryTest {
    @Test
    fun saveAiResultAndUpdateDream_isAtomicAtRepositoryBoundary() = runBlocking {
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
                    titleFinal = null,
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
            val repository = RoomAiResultRepository(
                database = database,
                aiResultDao = database.aiResultDao(),
                dreamEntryDao = database.dreamEntryDao(),
            )

            val saved = repository.saveAiResultAndUpdateDream(
                dreamEntryId = "dream-1",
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
                ),
            )

            val entry = database.dreamEntryDao().getById("dream-1")
            assertEquals(1, saved.version)
            assertEquals(1, entry?.aiResultVersion)
            assertEquals("UNREVIEWED", entry?.reviewStatus)
            assertEquals(1, database.aiResultDao().getLatest("dream-1")?.version)
        } finally {
            database.close()
        }
    }
}
