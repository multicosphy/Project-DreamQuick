package com.dreamquick.core.database.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dreamquick.core.database.db.DreamDatabase
import com.dreamquick.core.database.entity.DreamEntryEntity
import com.dreamquick.core.database.entity.DreamTranscriptEntity
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.dream.JournalDraft
import com.dreamquick.core.model.dream.JournalVector
import com.dreamquick.core.model.dream.ReviewStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomJournalTest {
    @Test
    fun allPagesRemainReachableWithIdenticalTimesAndNoAudio() = withJournal { database, dreams, _ ->
        val ids = (0..102).map { "entry-" + it.toString().padStart(3, '0') }
        for (id in ids) {
            database.dreamEntryDao().insert(entry(id).copy(isTextOnly = true, userBody = "night $id"))
        }
        val pages = (0..5).flatMap { dreams.searchJournal("NIGHT", 20, 20 * it) }
        assertEquals(ids.reversed(), pages.map { it.id })
        assertTrue(pages.all { it.isTextOnly && it.durationMs == 0L })
        assertEquals(pages.take(20), dreams.getRecent(20))
        assertTrue(dreams.searchJournal("", 20, ids.size).isEmpty())
    }

    @Test
    fun writingDoesNotExposeOrDestroyOtherDraftsAndSearchMatchesOnlyVisibleFields() =
        withJournal { _, dreams, relations ->
            val first = JournalDraft(null, "未公开", "试写", "one")
            val second = JournalDraft(null, "Another", "Unfinished", "two")
            dreams.saveDraft(first)
            dreams.saveDraft(second)
            assertTrue(dreams.searchJournal("", 20, 0).isEmpty())
            assertTrue(runCatching { dreams.createTextDream(null, "   ", "one") }.isFailure)
            assertEquals(first, dreams.loadDraft(null, "one"))
            val id = dreams.createTextDream("  月光 ", "The rain\n" + "水".repeat(200) + "100%_paid", "one")
            assertTrue(dreams.getById(id)!!.isTextOnly)
            assertEquals(listOf(second), dreams.listNewDrafts())
            assertNull(dreams.loadDraft(null, "one"))
            assertEquals("月光", dreams.searchJournal("RAIN", 20, 0).single().title)
            assertEquals(id, dreams.searchJournal("月光", 20, 0).single().id)
            assertEquals(id, dreams.searchJournal("%_", 20, 0).single().id)
            assertTrue(dreams.searchJournal("%_", 20, 0).single().bodyPreview.endsWith("100%_paid"))
            assertTrue(dreams.searchJournal("%p", 20, 0).isEmpty())
            assertTrue(dreams.searchJournal("Unfinished", 20, 0).isEmpty())
            assertTrue(relations.documents().single().body.endsWith("100%_paid"))
            val tag = AiCandidateTag("车站", "scene", 0f, null, null, confirmed = true)
            dreams.updateFinalReview(id, "月光", null, listOf(tag), ReviewStatus.CONFIRMED)
            assertEquals(id, dreams.searchJournal("车站", 20, 0).single().id)
            assertTrue(dreams.searchJournal("scene", 20, 0).isEmpty())
        }

    @Test
    fun editedTextSurvivesNewTranscriptAndTitleOnlyChange() = withJournal { database, dreams, relations ->
        database.dreamEntryDao().insert(entry("recording"))
        val transcript = DreamTranscriptEntity(
            id = "first", dreamEntryId = "recording", version = 1,
            transcriptText = "raw", transcriptTextNormalized = "normalized", transcriptTextEdited = null,
            languageCode = "en", engineType = "local", engineName = "test", confidenceAvg = null,
            status = "SUCCESS", errorCode = null, createdAt = 11,
        )
        database.dreamTranscriptDao().insert(transcript)
        assertEquals("normalized", relations.documents().single().body)
        dreams.saveDraft(JournalDraft("recording", "draft", "temporary"))
        dreams.saveJournalEdits("recording", "title", "my words")
        assertNull(dreams.loadDraft("recording"))
        val revised = database.dreamTranscriptDao().getLatest("recording")
        assertEquals(transcript.copy(transcriptTextEdited = "my words"), revised)
        database.dreamTranscriptDao().insert(transcript.copy(id = "two", version = 2))
        dreams.saveJournalEdits("recording", "new title", null)
        assertEquals("my words", dreams.getById("recording")?.userBody)
        assertEquals("my words", relations.documents().single().body)
        assertEquals("new title", dreams.searchJournal("my words", 10, 0).single().title)
        assertTrue(dreams.searchJournal("normalized", 10, 0).isEmpty())
        assertNull(database.dreamTranscriptDao().getLatest("recording")?.transcriptTextEdited)
    }

    @Test
    fun titleUpdatesRespectAnIndependentUnsavedDraftTitle() = withJournal { _, dreams, _ ->
        val id = dreams.createTextDream("original", "water")
        dreams.saveDraft(JournalDraft(id, "original", "in progress"))
        dreams.updateTitleFinal(id, "new")
        assertEquals(JournalDraft(id, "new", "in progress"), dreams.loadDraft(id))
        val independent = JournalDraft(id, "work in progress", "my own words")
        dreams.saveDraft(independent)
        dreams.updateFinalReview(id, "review title", null, emptyList(), ReviewStatus.CONFIRMED)
        assertEquals(independent, dreams.loadDraft(id))
    }

    @Test
    fun failedCommitRollsBackTitleBodyAndDraftTogether() = withJournal { database, dreams, _ ->
        val id = dreams.createTextDream("old", "old body")
        val draft = JournalDraft(id, "new", "new body")
        dreams.saveDraft(draft)
        database.openHelper.writableDatabase.execSQL(
            """
            CREATE TRIGGER reject_commit BEFORE DELETE ON journal_draft
            BEGIN SELECT RAISE(ABORT, 'test write failure'); END
            """.trimIndent(),
        )
        assertTrue(runCatching { dreams.saveJournalEdits(id, draft.title, draft.body) }.isFailure)
        assertEquals("old", dreams.getById(id)?.titleFinal)
        assertEquals("old body", dreams.getById(id)?.userBody)
        assertEquals(draft, dreams.loadDraft(id))
    }

    @Test
    fun vectorReplacementIsAtomicAndDeletionRemovesFeedbackAndDrafts() =
        withJournal { _, dreams, relations ->
            val a = dreams.createTextDream(null, "water")
            val b = dreams.createTextDream(null, "the lake")
            val v = JournalVector(a, "hash", 0, 5, byteArrayOf(1, 2))
            relations.replaceVectors(a, "v1", listOf(v))
            assertTrue(runCatching { relations.replaceVectors(a, "v2", listOf(v, v)) }.isFailure)
            assertArrayEquals(v.bytes, relations.vectors("v1").single().bytes)
            relations.replaceVectors(a, "v2", listOf(v))
            assertTrue(relations.vectors("v1").isEmpty())
            assertEquals(a, relations.vectors("v2").single().id)
            relations.setFeedback(a, b, "link")
            relations.setFeedback(b, a, "hide")
            assertEquals("hide", relations.feedback().single().decision)
            relations.setFeedback(a, b, null)
            assertTrue(relations.feedback().isEmpty())
            relations.setFeedback(a, b, "link")
            dreams.saveJournalEdits(a, null, "river")
            assertTrue(relations.vectors("v2").isEmpty())
            relations.replaceVectors(a, "v2", listOf(v.copy(fingerprint = "revision")))
            dreams.saveDraft(JournalDraft(a, "", "new words"))
            dreams.deleteDream(a)
            assertTrue(relations.vectors("v2").isEmpty())
            assertTrue(relations.feedback().isEmpty())
            assertNull(dreams.loadDraft(a))
            assertEquals(b, relations.documents().single().id)
        }

    private fun entry(id: String) = DreamEntryEntity(
        id = id, createdAt = 1, recordedAt = 2, updatedAt = 3,
        sourceType = "MANUAL", titleFinal = null, titleAi = "unconfirmed",
        summaryFinal = null, summaryAi = null, reviewStatus = "UNREVIEWED",
        aiResultVersion = 0, confirmedTagsJson = "[]", processingStatus = "COMPLETED",
        transcriptVersion = 0, deletedAt = null,
    )

    private fun withJournal(
        block: suspend (DreamDatabase, RoomDreamRepository, RoomRelationRepository) -> Unit,
    ) = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            DreamDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            block(
                database,
                RoomDreamRepository(database, database.dreamEntryDao(), database.dreamAudioAssetDao()),
                RoomRelationRepository(database),
            )
        } finally {
            database.close()
        }
    }
}
