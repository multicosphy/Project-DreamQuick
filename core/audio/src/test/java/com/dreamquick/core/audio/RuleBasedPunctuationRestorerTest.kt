package com.dreamquick.core.audio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RuleBasedPunctuationRestorerTest {
    private val restorer = RuleBasedPunctuationRestorer()

    @Test fun `fixed twenty text safety cases pass and emit local report`() {
        val rows = javaClass.getResourceAsStream("/punctuation-safety-v1.tsv")!!.bufferedReader(Charsets.UTF_8).use { it.readLines() }
        assertEquals(20, rows.size)
        val report = java.io.File("build/reports/punctuation-safety-v1.tsv")
        checkNotNull(report.parentFile).mkdirs()
        report.printWriter(Charsets.UTF_8).use { output ->
            output.println("id\tstatus")
            rows.forEach { row ->
                val fields = row.split('\t')
                assertEquals(3, fields.size)
                val actual = restorer.restore(fields[1])
                output.println("${fields[0]}\t${if (actual == fields[2]) "PASS" else "FAIL"}")
                assertEquals(fields[2], actual, fields[0])
                assertEquals(actual, restorer.restore(actual), "idempotence: ${fields[0]}")
            }
        }
    }

    @Test
    fun `does not invent sentence boundaries by character count`() {
        val text = "一".repeat(25)

        assertEquals("$text。", restorer.restore(text))
    }

    @Test
    fun `does not guess question intent from suffix`() {
        assertEquals("你还记得吗", restorer.restore("你还记得吗"))
        assertEquals("我回到了房间。", restorer.restore("我回到了房间"))
    }

    @Test
    fun `does not mistake a question hint in the middle of a sentence`() {
        assertEquals("我吗看到了房间。", restorer.restore("我吗看到了房间"))
    }

    @Test
    fun `preserves existing punctuation even if incomplete`() {
        assertEquals("我走进了房间，", restorer.restore("我走进了房间，"))
        assertEquals("我醒了！", restorer.restore("我醒了！"))
    }

    @Test fun `preserves decimal names negation and quoted endings`() {
        for (text in listOf("我没有走进房间，而是等王小明带来3.14米的绳子。", "他说：\"不要走！\"", "Wait...", "我想起了A-12号房间；")) {
            assertEquals(text, restorer.restore(text))
        }
    }

    @Test fun `paragraph boundaries survive post processing`() {
        assertEquals("我没走。\n\n后来醒了。", DefaultTextPostProcessor(restorer).process(" 我没走。\r\n\r\n 后来醒了。 "))
    }

    @Test fun `spoken transitions split a legacy transcript even with a final period`() {
        val raw = "我在车站等了很久然后看见一列空车后来车站就不见了。"
        assertStable(raw, "我在车站等了很久，然后看见一列空车。后来车站就不见了。")
    }

    @Test fun `conjunctions preserve the original words of an English dream`() {
        assertStable(
            "i was alone at the station but the lights were on suddenly the last train disappeared",
            "i was alone at the station, but the lights were on. suddenly the last train disappeared.",
        )
    }

    @Test fun `a mixed utterance preserves times names addresses and decimal points`() {
        assertStable(
            "我在07:30遇到了Mary Ann然后她让我打开https://example.org/later?a=3.14",
            "我在07:30遇到了Mary Ann，然后她让我打开https://example.org/later?a=3.14",
        )
        assertStable("他在门上写了“后来我醒了”然后走了", "他在门上写了“后来我醒了”，然后走了。")
        assertStable("她告诉我后来发生的事", "她告诉我后来发生的事。")
        assertStable("I was waiting for Mr. Smith to arrive", "I was waiting for Mr. Smith to arrive.")
        assertStable("we hoped to be finally free", "we hoped to be finally free.")
        assertStable("i saw the key and    then the door opened", "i saw the key, and then the door opened.")
        assertStable("我在车站等小周The last train had already left我手里还攥着两张票",
            "我在车站等小周。The last train had already left. 我手里还攥着两张票。")
        assertStable("那个人还在追我但是我怎么也跑不快", "那个人还在追我，但是我怎么也跑不快。")
    }

    @Test fun `long narratives acquire paragraphs and remain stable`() {
        val raw = "我在车站等了很久然后看见一列空车后来车站就不见了" +
            "我在那条路上走了很久可是怎么也找不到车站再后来我发现自己已经回到了家"
        val processed = restorer.restore(raw)
        assertTrue("\n\n" in processed, processed)
        assertStable(raw, processed)
        assertEquals(raw, processed.filterNot { it in "，。\n" })
    }

    @Test fun `without any cues long runs wrap without inserting invented sentence endings`() {
        val raw = "月光透过窗户照进屋子里".repeat(50)
        val processed = restorer.restore(raw)
        assertTrue(processed.lines().all { it.length <= 112 })
        assertEquals("$raw。", processed.replace("\n", ""))
        assertStable(raw, processed)
    }

    private fun assertStable(raw: String, expected: String) {
        val processor = DefaultTextPostProcessor(restorer)
        assertEquals(expected, processor.process(raw))
        assertEquals(expected, processor.process(expected))
    }
}
