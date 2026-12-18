package com.dreamquick.core.embedding

import com.google.gson.stream.JsonReader
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.BreakIterator
import java.util.Base64
import java.util.Locale

/**
 * The exact XLM-R Unigram layout of paraphrase-multilingual-MiniLM-L12-v2.
 * Only load tokenizer.json from a pack verified by the model installer.
 */
internal class MiniLmTokenizer private constructor(
    private val vocab: UnigramVocabulary,
    private val normalizer: SentencePieceMap,
) {
    fun encode(text: String, truncate: Boolean = true): LongArray {
        val limit = if (truncate) MiniLmEngine.MAX_TOKENS - 2 else Int.MAX_VALUE
        val ids = ArrayList<Int>()
        var pos = 0
        fun words(end: Int) {
            if (end <= pos) return
            val normalized = normalizer.normalize(text.substring(pos, end))
            var start = 0
            for (i in 0..normalized.length) {
                if (i < normalized.length && !normalized[i].isWhitespace() && normalized[i] != '\u0085') continue
                if (i > start) {
                    val word = normalized.substring(start, i)
                    vocab.segment(if (word.startsWith('▁')) word else "▁$word", ids)
                    if (ids.size >= limit) return
                }
                start = i + 1
            }
        }
        for (match in SPECIAL.findAll(text)) {
            words(match.range.first)
            if (ids.size >= limit) break
            ids.add(SPECIAL_IDS.getValue(match.value))
            pos = match.range.last + 1
        }
        if (ids.size < limit) words(text.length)
        val count = minOf(ids.size, limit)
        return LongArray(count + 2).also { output ->
            for (i in 0 until count) output[i + 1] = ids[i].toLong()
            output[output.lastIndex] = 2L
        }
    }

    companion object {
        private const val SIZE = 250002
        private val SPECIAL_IDS = mapOf("<s>" to 0, "<pad>" to 1, "</s>" to 2, "<unk>" to 3, "<mask>" to 250001)
        private val SPECIAL = Regex("</?s>|<pad>|<unk>|<mask>")

        fun load(file: File): MiniLmTokenizer {
            val vocabulary = UnigramVocabulary(SIZE, 1_387_609)
            var map: SentencePieceMap? = null
            JsonReader(file.bufferedReader(Charsets.UTF_8)).use { json ->
                json.beginObject()
                while (json.hasNext()) {
                    when (json.nextName()) {
                        "normalizer" -> {
                            json.beginObject()
                            while (json.hasNext()) {
                                when (json.nextName()) {
                                    "type" -> require(json.nextString() == "Precompiled")
                                    "precompiled_charsmap" -> map = SentencePieceMap(Base64.getDecoder().decode(json.nextString()))
                                    else -> json.skipValue()
                                }
                            }
                            json.endObject()
                        }
                        "model" -> {
                            json.beginObject()
                            while (json.hasNext()) {
                                when (json.nextName()) {
                                    "type" -> require(json.nextString() == "Unigram")
                                    "unk_id" -> require(json.nextInt() == 3)
                                    "vocab" -> {
                                        json.beginArray()
                                        repeat(SIZE) { id ->
                                            json.beginArray()
                                            val token = json.nextString()
                                            if (id < 4 || id == SIZE - 1) require(SPECIAL_IDS[token] == id)
                                            vocabulary.add(token, json.nextDouble())
                                            json.endArray()
                                        }
                                        json.endArray()
                                    }
                                    else -> json.skipValue()
                                }
                            }
                            json.endObject()
                        }
                        else -> json.skipValue()
                    }
                }
                json.endObject()
            }
            require(vocabulary.size == SIZE)
            return MiniLmTokenizer(vocabulary, requireNotNull(map))
        }
    }
}

/**
 * Store the 250k entries compactly. A flat UTF-16 buffer and an open-addressed
 * index avoid retaining hundreds of thousands of String, Pair and Map.Entry objects.
 */
internal class UnigramVocabulary(sizeLimit: Int, characterCount: Int) {
    private val chars = CharArray(characterCount)
    private val offsets = IntArray(sizeLimit + 1)
    private val scores = FloatArray(sizeLimit)
    private val slots = IntArray(Integer.highestOneBit(sizeLimit) * 4) { -1 }
    private var maxLength = 0
    private var minScore = 0.0
    var size = 0
        private set

    fun add(token: String, score: Double) {
        require(token.isNotEmpty() && score.isFinite())
        val start = offsets[size]
        token.toCharArray(chars, start)
        offsets[size + 1] = start + token.length
        scores[size] = score.toFloat()
        minScore = minOf(minScore, score)
        maxLength = maxOf(maxLength, token.length)
        var slot = slotFor(token.hashCode())
        while (slots[slot] >= 0) slot = (slot + 1) and slots.lastIndex
        slots[slot] = size++
    }

    private fun slotFor(hash: Int) = (hash xor (hash ushr 16)) and slots.lastIndex

    private fun lookup(word: String, start: Int, length: Int, hash: Int): Int {
        var slot = slotFor(hash)
        while (true) {
            val id = slots[slot]
            if (id < 0) return -1
            val first = offsets[id]
            if (offsets[id + 1] - first == length) {
                var j = 0
                while (j < length && word[start + j] == chars[first + j]) j++
                if (j == length) return id
            }
            slot = (slot + 1) and slots.lastIndex
        }
    }

    /** Viterbi segmentation, including fused unknown code points within a word. */
    fun segment(word: String, output: MutableList<Int>) {
        val best = DoubleArray(word.length + 1) { Double.NEGATIVE_INFINITY }
        val previous = IntArray(best.size)
        val ids = IntArray(best.size)
        best[0] = 0.0
        var start = 0
        while (start < word.length) {
            val length = Character.charCount(word.codePointAt(start))
            var hash = 0
            var hasSingle = false
            for (end in start + 1..minOf(word.length, start + maxLength)) {
                hash = 31 * hash + word[end - 1].code
                val id = lookup(word, start, end - start, hash)
                if (id < 0) continue
                if (end - start == length) hasSingle = true
                val score = best[start] + scores[id]
                if (score > best[end]) {
                    best[end] = score
                    previous[end] = start
                    ids[end] = id
                }
            }
            val next = start + length
            if (!hasSingle && best[start] + minScore - 10 > best[next]) {
                best[next] = best[start] + minScore - 10
                previous[next] = start
                ids[next] = UNKNOWN
            }
            start = next
        }
        val from = output.size
        var end = word.length
        while (end > 0) {
            val id = ids[end]
            if (id != UNKNOWN || output.size == from || output.last() != UNKNOWN) output.add(id)
            end = previous[end]
        }
        output.subList(from, output.size).reverse()
    }

    private companion object {
        const val UNKNOWN = 3
    }
}

/**
 * SentencePiece's precompiled normalizer packs a Darts double-array trie and
 * a table of zero-terminated UTF-8 strings. Interpret the supplied map so fullwidth
 * text, accents, control characters, etc. use the same rules as the model.
 * Format: https://github.com/huggingface/spm_precompiled
 */
internal class SentencePieceMap(private val bytes: ByteArray) {
    private val nodes: IntArray
    private val stringsStart: Int

    init {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val trieBytes = buffer.int
        require(trieBytes in 4 until buffer.remaining() && trieBytes % 4 == 0)
        nodes = IntArray(trieBytes / 4)
        buffer.asIntBuffer().get(nodes)
        stringsStart = 4 + trieBytes
    }

    fun normalize(text: String): String = buildString(text.length) {
        val boundaries = BreakIterator.getCharacterInstance(Locale.ROOT)
        boundaries.setText(text)
        var start = boundaries.first()
        while (start < text.length) {
            val end = boundaries.next()
            val cluster = text.substring(start, end)
            val encoded = cluster.toByteArray()
            val replacement = if (encoded.size < 6) lookup(encoded) else null
            if (replacement != null) {
                append(replacement)
            } else if (cluster.codePointCount(0, cluster.length) == 1) {
                append(cluster)
            } else {
                var i = start
                while (i < end) {
                    val next = i + Character.charCount(text.codePointAt(i))
                    val char = text.substring(i, next)
                    append(lookup(char.toByteArray()) ?: char)
                    i = next
                }
            }
            start = end
        }
    }

    private fun lookup(input: ByteArray): String? {
        var cursor = offset(nodes[0])
        for (byte in input) {
            val c = byte.toInt() and 255
            if (c == 0) return null
            val node = nodes[cursor xor c]
            if (node < 0 || node and 255 != c) return null
            cursor = cursor xor c xor offset(node)
            if (node and 256 != 0) {
                val start = stringsStart + (nodes[cursor] and Int.MAX_VALUE)
                var end = start
                while (bytes[end].toInt() != 0) end++
                return String(bytes, start, end - start, Charsets.UTF_8)
            }
        }
        return null
    }

    private fun offset(node: Int) = (node ushr 10) shl ((node and 512) ushr 6)
}
