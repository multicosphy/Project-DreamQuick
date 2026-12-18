import com.dreamquick.core.domain.inference.DreamConnections
import com.dreamquick.core.domain.inference.EmbeddingEngine
import com.dreamquick.core.domain.repository.RelationRepository
import com.dreamquick.core.embedding.MiniLmEngine
import com.dreamquick.core.model.dream.JournalDocument
import com.dreamquick.core.model.dream.JournalFeedback
import com.dreamquick.core.model.dream.JournalVector
import java.io.File
import kotlinx.coroutines.runBlocking

/** Exercises the production tokenizer, native runtime, journal splitter, cache and ranker on a PC.
 * Only the storage implementation is a fixture. No phone, microphone or private text is accessed. */
private class Journal : RelationRepository {
    val docs = mutableListOf(
        JournalDocument("a", null, "小狗在湖边追逐飞鸟。", 3L),
        JournalDocument("b", null, "A puppy was chasing birds by the lake.", 2L),
        JournalDocument("c", null, "我在机场接朋友。", 1L),
    )
    val rows = mutableMapOf<String, List<JournalVector>>()
    private val decisions = mutableListOf<JournalFeedback>()
    override suspend fun documents() = docs.toList()
    override suspend fun vectors(model: String) = rows.values.flatten()
    override suspend fun replaceVectors(id: String, model: String, values: List<JournalVector>) { rows[id] = values }
    override suspend fun clearVectors() = rows.clear()
    override suspend fun feedback() = decisions.toList()
    override suspend fun setFeedback(leftId: String, rightId: String, decision: String?) {
        decisions.removeAll { setOf(it.leftId, it.rightId) == setOf(leftId, rightId) }
        if (decision != null) decisions += JournalFeedback(leftId, rightId, decision)
    }
}

fun main(args: Array<String>) = runBlocking {
    val journal = Journal()
    var opens = 0
    var runs = 0
    val engine = DreamConnections(journal, {
        opens++
        object : EmbeddingEngine {
            private val session = MiniLmEngine(File(args.single()))
            override fun tokenCount(text: String) = session.tokenCount(text)
            override fun embed(text: String): FloatArray { runs++; return session.embed(text) }
            override fun close() = session.close()
        }
    }, { false })
    val first = engine.related("a").items.first()
    check(first.other.id == "b" && first.excerpt == journal.docs[1].body)
    check(runs == 3 && opens == 1)
    check(engine.related("b").items.first().other.id == "a")
    check(runs == 3 && opens == 1)
    val byClue = engine.byClue("a", "a dog chasing birds").items.first()
    check(byClue.other.id == "b" && byClue.original == journal.docs[0].body)
    check(byClue.excerpt == journal.docs[1].body && runs == 4 && opens == 2)
    journal.setFeedback("b", "a", "hide")
    check(engine.byClue("a", "a dog chasing birds").items.none { it.other.id == "b" })
    check(engine.related("a").items.none { it.other.id == "b" })
    journal.setFeedback("a", "c", "link")
    check(engine.related("a").items.first().let { it.linked && it.other.id == "c" })
    check(engine.search("birds by the lake").items.any { it.other.id == "a" })
    val before = runs
    journal.docs[2] = journal.docs[2].copy(body = "湖面很静。\n" + "晴天的风从窗吹进来。".repeat(30))
    engine.related("a")
    check(journal.rows.getValue("c").size > 2 && runs - before == journal.rows.getValue("c").size)
    println("PASS bilingual retrieval, clues with original excerpts, cache hit, hide and link, English search, incremental multi-passage edit")
    println("Native sessions: $opens, encoded passages incl. query: $runs")
}
