package com.dreamquick.core.domain.inference

import com.dreamquick.core.domain.repository.RelationRepository
import com.dreamquick.core.model.dream.JournalDocument
import com.dreamquick.core.model.dream.JournalFeedback
import com.dreamquick.core.model.dream.JournalVector
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

/** Fixed unit vectors exercise retrieval, not the quality of the multilingual model. */
class DreamConnectionsTest {
    private val journal = TestJournal()
    private val encoded = mutableListOf<String>()
    private var opens = 0
    private var closes = 0
    private var embedding: (String) -> FloatArray = { direction(1f) }

    private fun connections(recording: () -> Boolean = { false }) = DreamConnections(
        repository = journal,
        open = {
            opens++
            object : EmbeddingEngine {
                override fun tokenCount(text: String) = text.codePointCount(0, text.length) + 2
                override fun embed(text: String): FloatArray {
                    encoded += text
                    return embedding(text)
                }
                override fun close() { closes++ }
            }
        },
        recording = recording,
    )

    @Test fun reopensWithCachedPassagesAndReindexesOnlyChangedBodies() = runTest {
        journal.add("source", "月台")
        journal.add("other", "车站")
        embedding = { if (it == "花园") direction(0f) else direction(1f) }
        assertEquals("车站", connections().related("source").items.single().excerpt)
        assertEquals(2, journal.rows.size)
        val firstHash = journal.rows.getValue("other").single().fingerprint

        journal.docs["source"] = journal.docs.getValue("source").copy(title = "新标题")
        val fresh = DreamConnections(journal, open = { error("No model required for valid cached rows") }, recording = { false })
        assertEquals("车站", fresh.related("source").items.single().excerpt)

        encoded.clear()
        journal.add("other", "花园")
        assertTrue(connections().related("source").items.isEmpty())
        assertEquals(listOf("花园"), encoded)
        assertNotEquals(firstHash, journal.rows.getValue("other").single().fingerprint)
        assertEquals(2, closes)
    }

    @Test fun staleModelNamespaceRequiresNewPassagesEvenIfTheBodiesHaveNotChanged() = runTest {
        journal.add("a", "钟声")
        journal.add("b", "bells")
        connections().related("a")
        journal.storedModel = "previous-model"
        encoded.clear()
        val result = connections().related("a")
        assertEquals(listOf("钟声", "bells"), encoded)
        assertEquals(DreamConnections.MODEL, journal.storedModel)
        assertEquals("b", result.items.single().other.id)
    }

    @Test fun corruptOffsetsNonFiniteOrIncompleteCacheNeverContributeToRanking() = runTest {
        journal.add("a", "灯塔")
        journal.add("b", "🌙灯塔\n蓝海")
        connections().related("a")
        val rows = journal.rows.getValue("b")
        val first = rows.first()
        val nan = ByteBuffer.allocate(384 * 4).order(ByteOrder.LITTLE_ENDIAN).putFloat(Float.NaN).array()
        for (invalid in listOf(
            rows.dropLast(1),
            listOf(first.copy(bytes = nan), rows.last()),
            listOf(first.copy(bytes = ByteArray(384 * 4)), rows.last()),
            listOf(first.copy(bytes = ByteArray(4)), rows.last()),
            listOf(first.copy(end = 1), first.copy(start = 1), rows.last()),
            listOf(first.copy(start = -1), rows.last()),
            listOf(first, rows.last().copy(end = 1024)),
            listOf(first, rows.last().copy(fingerprint = "wrong")),
        )) {
            journal.rows["b"] = invalid
            encoded.clear()
            assertEquals("🌙灯塔", connections().related("a").items.single().excerpt)
            assertEquals(listOf("🌙灯塔", "蓝海"), encoded)
        }
    }

    @Test fun matchingRetainsOriginalSpellingPunctuationAndBothLanguages() = runTest {
        journal.add("en", "A flower bloomed.\n  I missed the train!")
        journal.add("zh", "窗外有人。\n\t我没赶上末班车。")
        embedding = {
            when (it) {
                "I missed the train!", "我没赶上末班车。", "missed a train", "错过火车" -> direction(1f)
                "A flower bloomed." -> direction(0f)
                else -> direction(0f, axis = 2)
            }
        }
        val related = connections().related("zh").items.single()
        assertEquals("我没赶上末班车。", related.original)
        assertEquals("I missed the train!", related.excerpt)
        assertFalse(related.linked)
        encoded.clear()
        val query = connections().search("  missed a train  ")
        assertEquals("我没赶上末班车。", query.items.single { it.other.id == "zh" }.excerpt)
        assertEquals("I missed the train!", connections().search("错过火车").items.single { it.other.id == "en" }.excerpt)
        assertEquals(listOf("missed a train", "错过火车"), encoded)
    }

    @Test fun longUnicodeBodyStaysWithinTokenBudgetAndPreservesAllText() {
        val text = "a".repeat(259) + "🌙\n" + "梦🌙𠀀".repeat(4096) + "！\n\tNext station."
        val ranges = passages(text) { part -> part.codePointCount(0, part.length) + 2 }.toList()
        assertTrue(ranges.size > 50)
        val parts = ranges.map(text::substring)
        for (part in parts) {
            assertFalse(part.first().isLowSurrogate())
            assertFalse(part.last().isHighSurrogate())
            assertTrue(part.codePointCount(0, part.length) <= 126)
            assertFalse('\n' in part)
        }
        assertEquals(text.filterNot(Char::isWhitespace), parts.joinToString("").filterNot(Char::isWhitespace))
    }

    @Test fun hiddenPairsAreSymmetricAndManualLinksOutrankStrongerScores() = runTest {
        journal.add("source", "车站")
        journal.add("hidden", "同一个车站")
        journal.add("other", "火车")
        journal.add("pinned", "一封信")
        journal.setFeedback("hidden", "source", "hide")
        journal.setFeedback("source", "pinned", "link")
        embedding = { if (it == "一封信") direction(0f) else direction(1f) }

        val result = connections().related("source").items
        assertEquals(listOf("pinned", "other"), result.map { it.other.id })
        assertTrue(result.first().linked)
        assertFalse(result.last().linked)
        assertFalse("同一个车站" in encoded)
        assertTrue(connections().related("hidden").items.none { it.other.id == "source" })
        assertTrue(connections().related("pinned").items.single { it.other.id == "source" }.linked)
        journal.setFeedback("hidden", "source", null)
        assertTrue(connections().related("source").items.any { it.other.id == "hidden" })
    }

    @Test fun missingModelStillShowsPinnedDreamWithAnIntactPreview() = runTest {
        journal.add("source", "火车")
        val prefix = "雾".repeat(149)
        journal.add("manual", prefix + "🌙湖")
        journal.add("other", "another")
        journal.setFeedback("manual", "source", "link")
        val offline = DreamConnections(journal, { null }, { false })
        val result = offline.related("source")
        assertTrue(result.needsPack)
        assertEquals(prefix, result.items.single().excerpt)
        assertTrue(result.items.single().linked)
        assertEquals(Matches(emptyList(), needsPack = true), offline.search("train"))
        assertTrue(journal.rows.isEmpty())
    }

    @Test fun onlyThreeDistinctDreamsAreSuggestedButSearchCanReturnMore() = runTest {
        journal.add("a", "source")
        journal.add("b", "second")
        journal.add("c", "third")
        journal.add("d", "fourth")
        journal.add("e", "fifth")
        journal.add("f", "first\nfirst")
        val scores = mapOf("first" to 1f, "second" to .95f, "third" to .9f, "fourth" to .8f, "fifth" to .7f)
        embedding = { direction(scores[it] ?: 1f) }
        assertEquals(listOf("f", "b", "c"), connections().related("a").items.map { it.other.id })
        assertEquals(6, connections().search("all").items.size)
    }

    @Test fun clueSearchRanksByTheRequestedExperienceAndQuotesOnlyOriginalText() = runTest {
        journal.add("source", "塔顶。\n怎么都停不下。")
        journal.add("scene", "塔里有人。")
        journal.add("event", "I pulled the brake.\nNothing stopped.")
        journal.add("hidden", "hidden")
        journal.add("linked", "linked")
        journal.setFeedback("hidden", "source", "hide")
        journal.setFeedback("source", "linked", "link")
        val clue = "lost control of a moving vehicle"
        embedding = { when (it) {
            clue, "怎么都停不下。" -> direction(1f)
            "Nothing stopped." -> direction(.49f)
            else -> direction(0f, 2)
        } }
        val engine = connections()
        assertTrue(engine.byClue("source", " ").items.isEmpty())
        assertTrue(engine.byClue("missing", clue).items.isEmpty())
        assertEquals(0, opens)
        val result = engine.byClue("source", " $clue ").items.single()
        assertEquals("event", result.other.id)
        assertEquals("怎么都停不下。", result.original)
        assertEquals("Nothing stopped.", result.excerpt)
        assertEquals(setOf("source", "event", "scene"), journal.rows.keys)
        assertFalse("hidden" in encoded || "linked" in encoded)
        encoded.clear()
        assertEquals(result, engine.byClue("source", clue).items.single())
        assertEquals(listOf(clue), encoded)
    }

    @Test fun aFullSetOfPinnedDreamsDoesNotHideAllFurtherSuggestions() = runTest {
        journal.add("source", "lake")
        repeat(7) {
            journal.add("$it", "lake $it")
            if (it < 3) journal.setFeedback("source", "$it", "link")
        }
        assertEquals(3, connections().related("source").items.count { !it.linked })
        assertEquals(3, connections().byClue("source", "sailing").items.size)
    }

    @Test fun missingSourceBlankSearchAndNoOtherDreamAvoidOpeningAnEngine() = runTest {
        journal.add("a", "start")
        assertTrue(connections().related("missing").items.isEmpty())
        assertTrue(connections().related("a").items.isEmpty())
        assertTrue(connections().search(" \n ").items.isEmpty())
        assertEquals(0, opens)
    }

    @Test fun cancelledPassageNeverCommitsPartialVectorsAndReleasesEngine() = runTest {
        journal.add("a", "first\nsecond")
        journal.add("b", "third")
        val task = launch {
            val request = coroutineContext.job
            embedding = {
                request.cancel()
                direction(1f)
            }
            connections().related("a")
        }
        task.join()
        assertTrue(task.isCancelled)
        assertEquals(listOf("first"), encoded)
        assertTrue(journal.rows.isEmpty())
        assertEquals(1, closes)
        assertFalse(InferenceGate.mutex.isLocked)
    }

    @Test fun engineErrorsAndInvalidOutputsReleaseResourcesWithoutWritingBadRows() = runTest {
        journal.add("a", "moon")
        journal.add("b", "月亮")
        val invalid = listOf<(String) -> FloatArray>(
            { error("engine stopped") },
            { floatArrayOf(1f) },
            { direction(1f).apply { this[2] = Float.POSITIVE_INFINITY } },
        )
        for (failure in invalid) {
            embedding = failure
            assertFailsWith<IllegalStateException> { connections().related("a") }
            assertEquals(opens, closes)
            assertTrue(journal.rows.isEmpty())
            assertFalse(InferenceGate.mutex.isLocked)
        }
        embedding = { direction(1f) }
        assertEquals("月亮", connections().related("a").items.single().excerpt)
    }

    @Test fun recordingCanStartWhileWaitingForSpeechAndPreventsOpeningTheModel() = runTest {
        journal.add("a", "train")
        journal.add("b", "车站")
        val beforeLock = CompletableDeferred<Unit>()
        val subject = connections { !beforeLock.complete(Unit) }
        InferenceGate.mutex.lock()
        val request = async { runCatching { subject.related("a") } }
        try {
            beforeLock.await()
        } finally {
            InferenceGate.mutex.unlock()
        }
        assertTrue(request.await().exceptionOrNull() is DreamConnections.RecordingInProgress)
        assertEquals(0, opens)
        assertTrue(journal.rows.isEmpty())
    }

    @Test fun startingRecordingDuringIndexingClosesEngineAndDiscardsPartialDocument() = runTest {
        journal.add("a", "one\ntwo")
        journal.add("b", "three")
        assertFailsWith<DreamConnections.RecordingInProgress> {
            connections { encoded.isNotEmpty() }.related("a")
        }
        assertEquals(1, opens)
        assertEquals(1, closes)
        assertTrue(journal.rows.isEmpty())
        assertFalse(InferenceGate.mutex.isLocked)
    }

    @Test fun batchesReleaseEngineAndLateEditsCannotSurfaceStaleMatches() = runTest {
        repeat(26) { journal.add(it.toString(), "moon $it") }
        val calls = mutableListOf<Pair<Int, Int>>()
        val result = connections().related("0") { done, total ->
            calls += done to total
            if (done == total) {
                journal.add("1", "changed")
                journal.docs.remove("2")
            }
        }
        assertEquals((1..26).map { it to 26 }, calls)
        assertEquals(2, opens)
        assertEquals(2, closes)
        assertEquals(listOf("3", "4", "5"), result.items.map { it.other.id })
        val changed = connections().related("0") { _, _ -> journal.add("0", "new source text") }
        assertTrue(changed.items.isEmpty())
    }

    private fun direction(score: Float, axis: Int = 1) = FloatArray(384).apply {
        this[0] = score
        this[axis] = sqrt(1f - score * score)
    }
}

private class TestJournal : RelationRepository {
    val docs = linkedMapOf<String, JournalDocument>()
    val rows = mutableMapOf<String, List<JournalVector>>()
    var storedModel = DreamConnections.MODEL
    private val pairs = mutableListOf<JournalFeedback>()

    fun add(id: String, body: String) {
        docs[id] = JournalDocument(id, title = null, body = body, recordedAt = 1L)
    }

    override suspend fun documents() = docs.values.toList()

    override suspend fun vectors(model: String) = if (storedModel == model) rows.values.flatten() else emptyList()

    override suspend fun replaceVectors(id: String, model: String, values: List<JournalVector>) {
        storedModel = model
        rows[id] = values
    }

    override suspend fun clearVectors() = rows.clear()

    override suspend fun feedback() = pairs.toList()

    override suspend fun setFeedback(leftId: String, rightId: String, decision: String?) {
        pairs.removeAll { it.leftId == leftId && it.rightId == rightId }
        if (decision != null) pairs += JournalFeedback(leftId, rightId, decision)
    }
}
