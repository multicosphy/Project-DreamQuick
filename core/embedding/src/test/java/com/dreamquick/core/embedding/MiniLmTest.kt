package com.dreamquick.core.embedding

import java.io.File
import java.nio.FloatBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MiniLmTest {
    @Test
    fun meanPoolingUsesAllTokensAndNormalizes() {
        val input = FloatArray(2 * MiniLmEngine.DIMENSIONS)
        input[0] = 3f
        input[1 + MiniLmEngine.DIMENSIONS] = 4f
        val expected = FloatArray(MiniLmEngine.DIMENSIONS)
        expected[0] = 0.6f
        expected[1] = 0.8f
        assertArrayEquals(expected, poolAndNormalize(FloatBuffer.wrap(input), 2), 0.00001f)
    }

    @Test
    fun invalidVectorsCannotEnterTheIndex() {
        val values = FloatArray(MiniLmEngine.DIMENSIONS)
        assertThrows(IllegalArgumentException::class.java) { poolAndNormalize(FloatBuffer.wrap(values), 2) }
        assertThrows(IllegalStateException::class.java) { poolAndNormalize(FloatBuffer.wrap(values), 1) }
        values[2] = Float.NaN
        assertThrows(IllegalStateException::class.java) { poolAndNormalize(FloatBuffer.wrap(values), 1) }
    }

    @Test
    fun viterbiChoosesBestPathInsteadOfLongestToken() {
        val dictionary = UnigramVocabulary(7, 16)
        listOf("a", "ab", "bc", "?", "c", "b", "abc").forEachIndexed { i, token ->
            dictionary.add(token, listOf(-1.0, -1.0, -2.0, -5.0, -3.0, -5.0, -5.0)[i])
        }
        val result = mutableListOf<Int>()
        dictionary.segment("abc", result)
        assertEquals(listOf(0, 2), result)
    }

    @Test
    fun handlesHashCollisionAndFusesUnknownSurrogatePairs() {
        val dictionary = UnigramVocabulary(4, 16)
        listOf("Aa", "BB", "湖", "<unk>").forEach { dictionary.add(it, -1.0) }
        val result = mutableListOf<Int>()
        dictionary.segment("BBAa🚲💧湖", result)
        assertEquals(listOf(1, 0, 3, 2), result)
    }

    @Test
    fun rejectsBrokenNormalizationMap() {
        assertThrows(IllegalArgumentException::class.java) { SentencePieceMap(ByteArray(40)) }
    }
}

/**
 * Optional offline smoke test. Run with the host JVM runtime, not Android's JNI
 * library. No user's recordings, text, or device are required.
 */
object MiniLmOfflineProbe {
    @JvmStatic
    fun main(args: Array<String>) {
        val folder = File(args.single())
        checkTokenization(folder)
        val elapsed = System.nanoTime()
        val engine = MiniLmEngine(folder)
        engine.use {
            println("Session + tokenizer load: " + (System.nanoTime() - elapsed) / 1_000_000 + " ms")
            val phrases = listOf(
                "我又迷路了，飞机马上要起飞了。",
                "I got lost trying to catch my flight.",
                "A puppy was chasing birds by the lake.",
                "小狗在湖边追逐飞鸟。",
                "我在机场接朋友。",
            )
            val vectors = phrases.map(engine::embed)
            fun score(a: Int, b: Int) = vectors[a].indices.sumOf { i ->
                vectors[a][i].toDouble() * vectors[b][i]
            }
            for (i in vectors.indices) {
                check(vectors[i].size == 384 && kotlin.math.abs(score(i, i) - 1.0) < 0.00001)
                println("sample $i: " + vectors.indices.map { j -> score(i, j) })
            }
            check(score(0, 1) > score(0, 2) && score(0, 1) > score(0, 4))
            check(score(2, 3) > score(2, 0) && score(2, 3) > score(2, 4))
            assertThrows(IllegalArgumentException::class.java) { engine.embed("  ") }
        }
        assertThrows(IllegalStateException::class.java) { engine.embed("after close") }
        println("PASS: host only, no device or retrieval quality claim")
    }

    private fun checkTokenization(folder: File) {
        val tokenizer = MiniLmTokenizer.load(File(folder, "tokenizer.json"))
        // Generated independently using @huggingface/tokenizers 0.2.0 with the
        // pinned tokenizer_config.json and tokenizer.json, no forced lowercase.
        val reference = mapOf(
            "你好，世界！" to longArrayOf(0, 6, 124084, 4, 3221, 38, 2),
            "I could not find my exam room." to longArrayOf(0, 87, 5809, 959, 7413, 759, 42276, 17155, 5, 2),
            "梦里的 Station 7 又下雨了。" to longArrayOf(0, 6, 29500, 40698, 38488, 361, 6, 2100, 186442, 274, 30, 2),
            "我又迷路了，飞机马上要起飞了。" to longArrayOf(0, 6, 168137, 14820, 3136, 274, 4, 59656, 83855, 1050, 2797, 17477, 274, 30, 2),
            "I got lost trying to catch my flight." to longArrayOf(0, 87, 4163, 72856, 31577, 47, 105556, 759, 113014, 5, 2),
            "Café  ＡＢＣ １２３" to longArrayOf(0, 61427, 47457, 37638, 2),
            "e\u0301lan, résumé" to longArrayOf(0, 393, 1414, 4, 233482, 2),
            "  她\n转过身\t笑了。" to longArrayOf(0, 115316, 6, 11359, 3074, 2969, 6, 6129, 274, 30, 2),
            "This is a test 👋" to longArrayOf(0, 3293, 83, 10, 3034, 6, 246511, 2),
            "<mask> 空白 <s>" to longArrayOf(0, 250001, 6, 186844, 0, 2),
            "Green lights glowed above the lake." to longArrayOf(0, 15497, 22729, 7, 16712, 24243, 36917, 70, 85437, 5, 2),
            "小狗在湖边追逐飞鸟。" to longArrayOf(0, 57960, 27306, 213, 19664, 14591, 226615, 17477, 92204, 30, 2),
        )
        for ((text, expected) in reference) assertArrayEquals(text, expected, tokenizer.encode(text))
        val longText = "Rain. ".repeat(200)
        check(tokenizer.encode(longText).let { it.size == 128 && it.last() == 2L })
        check(tokenizer.encode(longText, truncate = false).size > 128)
        println("Tokenizer: " + reference.size + " references matched. Length boundaries OK.")
    }
}
