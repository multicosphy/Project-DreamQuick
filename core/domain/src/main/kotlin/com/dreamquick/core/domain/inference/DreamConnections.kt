package com.dreamquick.core.domain.inference

import com.dreamquick.core.domain.repository.RelationRepository
import com.dreamquick.core.model.dream.JournalDocument
import com.dreamquick.core.model.dream.JournalVector
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class Connection(val other: JournalDocument, val original: String, val excerpt: String, val linked: Boolean)
data class Matches(val items: List<Connection>, val needsPack: Boolean = false)

private class Piece(val start: Int, val end: Int, val vector: FloatArray) {
    fun pack(id: String, digest: String): JournalVector {
        val buf = ByteBuffer.allocate(vector.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        buf.asFloatBuffer().put(vector)
        return JournalVector(id, digest, start, end, buf.array())
    }
}

private fun digest(body: String): String =
    MessageDigest.getInstance("SHA-256").digest(body.toByteArray()).joinToString("") {
        (it.toInt() and 255).toString(16).padStart(2, '0')
    }

private fun String.safeCut(end: Int): Int =
    if (end in 1 until length && this[end].isLowSurrogate() && this[end - 1].isHighSurrogate()) end - 1 else end

/** Keep UTF-16 offsets into the untouched original; never split a surrogate pair. */
internal fun passages(body: String, tokenCount: (String) -> Int): Sequence<IntRange> = sequence {
    var start = 0
    while (start < body.length) {
        if (body[start].isWhitespace()) {
            start++
            continue
        }
        // Bound both directions to this window, even in unpunctuated dictation with no spaces.
        val limit = start + minOf(260, body.length - start)
        var end = body.safeCut((start until limit).firstOrNull { body[it] == '\n' } ?: limit)
        while (tokenCount(body.substring(start, end)) > 128) {
            check(end > start + 1)
            end = body.safeCut(start + (end - start) * 3 / 4)
        }
        val stop = (end - 1 downTo start + (end - start) / 3).firstOrNull {
            body[it] in "。！？!?；;" || (body[it] == '.' && body.getOrNull(it + 1)?.isWhitespace() != false)
        }
        if (stop != null) end = stop + 1
        else if (end < body.length && body[end] != '\n') {
            val halfway = start + (end - start) / 2
            end = (end downTo halfway + 1).firstOrNull { body[it] == ' ' } ?: end
        }
        check(end > start)
        yield(start until end)
        start = end
    }
}

// Dot products below are cosine scores only for unit vectors. Reject invalid engine or cache data.
private fun FloatArray.isValidEmbedding(): Boolean =
    size == 384 && sumOf { it.toDouble() * it } in 0.999..1.001

private fun List<JournalVector>.decodeFor(body: String, hash: String): List<Piece>? {
    if (isEmpty()) return null
    val decoded = ArrayList<Piece>(size)
    var previous = 0
    for (row in this) {
        if (row.fingerprint != hash || row.bytes.size != 384 * 4 ||
            row.start < previous || row.end <= row.start || row.end > body.length ||
            body.safeCut(row.start) != row.start || body.safeCut(row.end) != row.end ||
            (previous until row.start).any { !body[it].isWhitespace() }
        ) return null
        val vector = FloatArray(384)
        ByteBuffer.wrap(row.bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(vector)
        if (!vector.isValidEmbedding()) return null
        decoded += Piece(row.start, row.end, vector)
        previous = row.end
    }
    if ((previous until body.length).any { !body[it].isWhitespace() }) return null
    return decoded
}

private fun cosine(a: FloatArray, b: FloatArray): Float {
    var score = 0f
    for (i in a.indices) score += a[i] * b[i]
    return score
}

class DreamConnections(
    private val repository: RelationRepository,
    private val open: () -> EmbeddingEngine?,
    private val recording: () -> Boolean,
) {
    suspend fun related(id: String, progress: (Int, Int) -> Unit = { _, _ -> }) =
        match(id, null, progress)

    suspend fun search(query: String, progress: (Int, Int) -> Unit = { _, _ -> }) =
        match(null, query.trim(), progress)

    /** A temporary search clue, never persisted or presented as part of the original dream. */
    suspend fun byClue(id: String, clue: String, progress: (Int, Int) -> Unit = { _, _ -> }) =
        match(id, clue.trim(), progress)

    private suspend fun match(
        id: String?, query: String?, progress: (Int, Int) -> Unit,
    ): Matches = withContext(Dispatchers.Default) {
        if (query != null && query.isBlank()) return@withContext Matches(emptyList())
        val documents = repository.documents()
        val source = documents.firstOrNull { it.id == id }
        if (id != null && source == null) return@withContext Matches(emptyList())
        val decisions = if (id == null) emptyMap() else repository.feedback().mapNotNull {
            when (id) {
                it.leftId -> it.rightId to it.decision
                it.rightId -> it.leftId to it.decision
                else -> null
            }
        }.toMap()
        val candidates = documents.filter {
            it.id != id && decisions[it.id] != "hide" && !(query != null && decisions[it.id] == "link")
        }
        if (candidates.isEmpty()) return@withContext Matches(emptyList())
        val docs = listOfNotNull(source) + candidates
        val cached = repository.vectors(MODEL).groupBy { it.id }
        val index = mutableMapOf<String, List<Piece>>()
        val missing = mutableListOf<Pair<JournalDocument, String>>()
        for (doc in docs) {
            currentCoroutineContext().ensureActive()
            val hash = digest(doc.body)
            val decoded = cached[doc.id].orEmpty().decodeFor(doc.body, hash)
            if (decoded != null) index[doc.id] = decoded
            else missing += doc to hash
        }

        var queryVectors = emptyList<Piece>()
        var needsPack = false
        if (query != null || missing.isNotEmpty()) {
            // Release the lock between batches so a newly stopped recording gets priority.
            val chunks = missing.chunked(24).ifEmpty { listOf(emptyList()) }
            var done = 0
            for ((batch, rows) in chunks.withIndex()) {
                currentCoroutineContext().ensureActive()
                if (recording()) throw RecordingInProgress()
                InferenceGate.mutex.withLock {
                    currentCoroutineContext().ensureActive()
                    if (recording()) throw RecordingInProgress()
                    val engine = open()
                    if (engine == null) {
                        needsPack = true
                        return@withLock
                    }
                    engine.use {
                        suspend fun encode(body: String): List<Piece> {
                            val output = mutableListOf<Piece>()
                            for (range in passages(body, engine::tokenCount)) {
                                currentCoroutineContext().ensureActive()
                                if (recording()) throw RecordingInProgress()
                                val vector = engine.embed(body.substring(range))
                                check(vector.isValidEmbedding())
                                output += Piece(range.first, range.last + 1, vector)
                            }
                            return output
                        }
                        if (batch == 0 && query != null) queryVectors = encode(query)
                        for ((doc, hash) in rows) {
                            val encoded = encode(doc.body)
                            currentCoroutineContext().ensureActive()
                            repository.replaceVectors(doc.id, MODEL, encoded.map { it.pack(doc.id, hash) })
                            index[doc.id] = encoded
                            progress(++done, missing.size)
                        }
                    }
                }
                if (needsPack) break
            }
        }
        val from = if (query != null) queryVectors else index[id].orEmpty()
        // For each query chunk find the most relevant real source passage once.
        // This also keeps offsets in the clue separate from offsets in the two journal entries.
        val originals = from.map { piece ->
            currentCoroutineContext().ensureActive()
            when {
                source == null -> query.orEmpty().substring(piece.start, piece.end)
                query == null -> source.body.substring(piece.start, piece.end)
                else -> index[id].orEmpty().maxByOrNull { cosine(piece.vector, it.vector) }
                    ?.let { source.body.substring(it.start, it.end) }.orEmpty()
            }
        }
        val ranked = candidates.mapNotNull { doc ->
            currentCoroutineContext().ensureActive()
            var best = -1f
            var left = ""
            var right = ""
            val context = currentCoroutineContext()
            val target = index[doc.id].orEmpty()
            for ((chunk, a) in from.withIndex()) {
                context.ensureActive()
                for ((position, b) in target.withIndex()) {
                    if (position % 64 == 0) context.ensureActive()
                    val score = cosine(a.vector, b.vector)
                    if (score > best) {
                        best = score
                        left = originals[chunk]
                        right = doc.body.substring(b.start, b.end)
                    }
                }
            }
            val pinned = decisions[doc.id] == "link"
            if (!pinned && best < (if (query == null) RELATED_THRESHOLD else SEARCH_THRESHOLD)) return@mapNotNull null
            val excerpt = right.ifBlank { doc.body.substring(0, doc.body.safeCut(minOf(150, doc.body.length))) }
            best to Connection(doc, left, excerpt, pinned)
        }.sortedWith(compareByDescending<Pair<Float, Connection>> { it.second.linked }.thenByDescending { it.first })
        val current = repository.documents().associateBy { it.id }
        if (source != null && current[source.id] != source) return@withContext Matches(emptyList())
        val items = ranked.map { it.second }.filter { current[it.other.id] == it.other }
        // Pinned dreams already have their own section. They must not consume suggestion slots.
        Matches(if (id != null) items.takeWhile { it.linked } + items.filterNot { it.linked }.take(3) else items, needsPack)
    }

    class RecordingInProgress : IllegalStateException()

    companion object {
        const val MODEL = "minilm-l12-v2-e8f8c211-arm64-int8/1"
        const val RELATED_THRESHOLD = 0.58f
        const val SEARCH_THRESHOLD = 0.32f
    }
}
