package com.dreamquick.core.embedding

import java.io.File
import java.util.Locale

/** Measures the encoder on fixed, synthetic, single-passage cases. Never reads user data. */
object MiniLmRetrievalProbe {
    private data class Example(val line: Int, val group: String, val query: String, val positive: String?, val hard: String)
    private data class Scores(
        val line: Int,
        val group: String,
        val positive: Double?,
        val hard: Double,
        val rank: Int?,
    )

    @JvmStatic
    fun main(args: Array<String>) {
        val (modelDir, path, split, cutoff) = args
        val threshold = cutoff.toDouble()
        require(threshold in 0.0..1.0)
        val rows = File(path).readLines(Charsets.UTF_8).drop(1).mapIndexedNotNull { i, line ->
            val row = line.split('\t')
            if (row.first() != split) return@mapIndexedNotNull null
            require(row.size == 5 && row[2].isNotBlank() && row[4].isNotBlank()) { "Invalid row " + (i + 2) }
            Example(i + 2, row[1], row[2], row[3].ifBlank { null }, row[4])
        }
        require(rows.isNotEmpty()) { "Unknown split: $split" }
        val pool = rows.flatMap { listOfNotNull(it.positive, it.hard) }.distinct()
        val texts = (pool + rows.map { it.query }).distinct()
        println("Split=$split queries=" + rows.size + " pool=" + pool.size + " threshold=" + threshold)

        val words = Regex("[\\p{IsHan}]|[a-z0-9]+")
        val bags = texts.associateWith { text ->
            words.findAll(text.lowercase(Locale.ROOT)).map { it.value }.toSet()
        }
        val baseline = scores(rows, pool) { a, b ->
            val left = bags.getValue(a)
            val right = bags.getValue(b)
            val common = left.count { it in right }
            common.toDouble() / (left.size + right.size - common).coerceAtLeast(1)
        }
        report("lexical", baseline, 0.0)

        val embeddings = MiniLmEngine(File(modelDir)).use { engine ->
            val longest = texts.maxOf(engine::tokenCount)
            check(longest <= MiniLmEngine.MAX_TOKENS) { "The benchmark must not silently truncate texts" }
            texts.associateWith(engine::embed)
        }
        val neural = scores(rows, pool) { a, b ->
            val left = embeddings.getValue(a)
            val right = embeddings.getValue(b)
            left.indices.sumOf { left[it].toDouble() * right[it] }
        }
        report("MiniLM", neural, threshold)
        if (split == "dev") {
            for (candidate in listOf(0.50, 0.55, 0.58, 0.60, 0.65, 0.70, 0.75)) {
                summarize("dev cutoff=$candidate", neural, candidate)
            }
        }
        println("line\tgroup\tpositive\thard\tpool_rank")
        neural.forEach { println(listOf(it.line, it.group, it.positive, it.hard, it.rank).joinToString("\t")) }
    }

    private fun scores(
        rows: List<Example>,
        pool: List<String>,
        score: (String, String) -> Double,
    ) = rows.map { row ->
        val pos = row.positive?.let { score(row.query, it) }
        val hard = score(row.query, row.hard)
        // Pessimistic handling of ties prevents a zero-overlap cross-language
        // query from receiving credit for the arbitrary order of the corpus.
        val rank = pos?.let { s -> 1 + pool.count { it != row.positive && score(row.query, it) >= s } }
        Scores(row.line, row.group, pos, hard, rank)
    }

    private fun report(label: String, rows: List<Scores>, cutoff: Double) {
        summarize(label, rows, cutoff)
        rows.groupBy { it.group }.forEach { (name, cases) -> summarize("$label/$name", cases, cutoff) }
    }

    private fun summarize(label: String, rows: List<Scores>, cutoff: Double) {
        val paired = rows.filter { it.positive != null }
        val nulls = rows.filter { it.positive == null }
        val wins = paired.count { it.positive!! > it.hard }
        val ties = paired.count { it.positive == it.hard }
        val top1 = paired.count { it.rank == 1 }
        val top3 = paired.count { it.rank!! <= 3 }
        val accepted = paired.count { it.positive!! >= cutoff }
        val shown = paired.count { it.positive!! >= cutoff && it.rank!! <= 3 }
        val falseMatches = rows.count { it.hard >= cutoff }
        val nullMatches = nulls.count { it.hard >= cutoff }
        val ranking = "$label wins=$wins ties=$ties poolTop1=$top1 poolTop3=$top3 n=" + paired.size
        val filtered = if (cutoff == 0.0) "" else
            " accepted=$accepted shownTop3=$shown negative=$falseMatches/" + rows.size + " unmatched=$nullMatches/" + nulls.size
        println(ranking + filtered)
    }
}
