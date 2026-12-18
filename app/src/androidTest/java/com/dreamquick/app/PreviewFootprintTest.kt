package com.dreamquick.app

import android.app.usage.StorageStatsManager
import android.net.Uri
import android.os.Bundle
import android.os.Debug
import android.os.Process
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dreamquick.app.models.ModelPack
import com.dreamquick.core.domain.inference.DreamConnections
import com.dreamquick.core.domain.inference.EmbeddingEngine
import com.dreamquick.core.domain.repository.RelationRepository
import com.dreamquick.core.embedding.MiniLmEngine
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamSourceType
import com.dreamquick.core.model.dream.JournalDocument
import com.dreamquick.core.model.dream.JournalFeedback
import com.dreamquick.core.model.dream.JournalVector
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import com.dreamquick.core.model.processing.ProcessingJobStatus
import com.dreamquick.core.model.transcript.TranscriptStatus
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Opt-in probes for the isolated preview. The caller owns the cache fixtures. */
@RunWith(AndroidJUnit4::class)
class PreviewFootprintTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var app: DreamQuickApp

    @Before
    fun requirePreview() {
        assumeTrue(instrumentation.targetContext.packageName == "com.dreamquick.app.preview")
        assumeTrue(InstrumentationRegistry.getArguments().getString("dqProbe") == "yes")
        app = instrumentation.targetContext.applicationContext as DreamQuickApp
    }

    private fun report(probe: String, vararg values: Pair<String, Any>) {
        val result = JSONObject().put("probe", probe)
        values.forEach { (key, value) -> result.put(key, value) }
        instrumentation.sendStatus(0, Bundle().apply { putString("dqProbeResult", result.toString()) })
    }

    private fun fixture(name: String): File = File(app.cacheDir, "dq-test-$name").also {
        check(it.canonicalFile == File(app.cacheDir.canonicalFile, it.name) && it.isFile && it.length() > 0L) {
            "Missing or unsafe fixture: $name"
        }
    }

    @Test
    fun measureStorage() = runBlocking(Dispatchers.IO) {
        val pssBefore = Debug.getPss()
        val stats = app.getSystemService(StorageStatsManager::class.java).queryStatsForPackage(
            app.applicationInfo.storageUuid, app.packageName, Process.myUserHandle(),
        )
        val files = listOf("speech.zip", "semantics.zip", "mixed.wav")
            .sumOf { File(app.cacheDir, "dq-test-$it").length() }
        val speech = app.container.models.status(ModelPack.SPEECH)
        val semantic = app.container.models.status(ModelPack.SEMANTICS)
        report(
            "measureStorage",
            "appBytes" to stats.appBytes, "dataBytes" to stats.dataBytes, "cacheBytes" to stats.cacheBytes,
            // Android already counts cache bytes in data bytes.
            "totalBytes" to stats.appBytes + stats.dataBytes,
            "nonCacheBytes" to stats.appBytes + stats.dataBytes - stats.cacheBytes,
            "fixtureBytes" to files, "speechBytes" to speech.bytes, "semanticsBytes" to semantic.bytes,
            "speechReady" to speech.installed, "semanticsReady" to semantic.installed,
            "pssBeforeKiB" to pssBefore, "pssAfterKiB" to Debug.getPss(),
        )
    }

    @Test
    fun importSpeech() = install(ModelPack.SPEECH, "speech.zip")

    @Test
    fun importSemantics() = install(ModelPack.SEMANTICS, "semantics.zip")

    @Test
    fun clearFixtures() = runBlocking(Dispatchers.IO) {
        val inputs = mapOf(
            "pairs.tsv" to "25a8f77fdf0d6135fa3bcd356c832f92d2fc71f572f43d3ef84f8d9d55aa8628",
            "speech.zip" to "9e106c1ce3e2e0680f02323c83f441db0c1bbead32d1aefb8304b5ccff23edeb",
            "semantics.zip" to "94af30e044bd0993196e1d09e0dc696428550bb8e4ceeaf158b1975592f6a67c",
            "mixed.wav" to "eddf384a906bd6d905c9d9d652d614def1857608b88c2eee663ceeccbb31f7a3",
        )
        for ((name, sha256) in inputs) {
            if (!File(app.cacheDir, "dq-test-$name").exists()) continue
            val file = fixture(name)
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val block = ByteArray(65536)
                while (true) {
                    val length = input.read(block)
                    if (length == -1) break
                    digest.update(block, 0, length)
                }
            }
            check(digest.digest().joinToString("") { "%02x".format(it) } == sha256)
            check(file.delete())
        }
        for (name in listOf("capture", "journal", "read")) {
            val file = File(app.cacheDir, "dq-proof-$name.png")
            if (file.isFile && file.canonicalFile == File(app.cacheDir.canonicalFile, file.name)) {
                check(file.delete())
            }
        }
    }

    private fun install(pack: ModelPack, fileName: String) = runBlocking(Dispatchers.IO) {
        val models = app.container.models
        val previous = models.status(pack)
        check(!previous.corrupt) { "Existing files require manual review" }
        val start = SystemClock.elapsedRealtime()
        if (!previous.installed) models.importPack(pack, Uri.fromFile(fixture(fileName)))
        val current = models.status(pack)
        report("import", "pack" to pack.name, "previouslyInstalled" to previous.installed,
            "elapsedMs" to SystemClock.elapsedRealtime() - start, "success" to current.installed,
            "bytes" to current.bytes)
        check(current.installed)
    }

    private fun publicSpeech(): File {
        val wav = fixture("mixed.wav")
        check(wav.length() == 259278L)
        val digest = MessageDigest.getInstance("SHA-256").digest(wav.readBytes()).joinToString("") { "%02x".format(it) }
        check(digest == "eddf384a906bd6d905c9d9d652d614def1857608b88c2eee663ceeccbb31f7a3")
        return wav
    }

    /** Exercise real Room + JobScheduler, with no microphone or open detail screen. */
    @Test
    fun scheduleSpeech() = runBlocking(Dispatchers.IO) {
        val container = app.container
        val wav = publicSpeech()
        check(container.models.availableOnDisk(ModelPack.SPEECH))
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val entry = DreamEntry(
            id, now, now, now, DreamSourceType.MANUAL, "DQ-Test-public-audio", null, null, null,
            ReviewStatus.UNREVIEWED, 0, emptyList(), ProcessingStatus.PENDING, 0, null,
        )
        val copy = File.createTempFile("dq-test-", ".wav", app.cacheDir)
        copy.writeBytes(wav.readBytes())
        val audio = DreamAudioAsset(UUID.randomUUID().toString(), id, copy.absolutePath, "wav", 8100, copy.length(), now)
        val repo = container.dreamRepository
        val queue = container.transcriptionQueue
        val start = SystemClock.elapsedRealtime()
        repo.saveRecordedDream(entry, audio)
        try {
            queue.afterSave(id)
            val submitted = SystemClock.elapsedRealtime()
            val result = withTimeoutOrNull(45_000L) {
                queue.observe(id).first {
                    it != null && it.status !in setOf(ProcessingJobStatus.QUEUED, ProcessingJobStatus.RUNNING)
                }
            }
            val transcript = container.transcriptRepository.getLatest(id)
            val formatted = transcript?.transcriptTextNormalized.orEmpty()
            val intact = copy.readBytes().contentEquals(wav.readBytes())
            val success = result?.status == ProcessingJobStatus.SUCCESS &&
                transcript?.status == TranscriptStatus.SUCCESS && transcript.transcriptText.isNotBlank() && intact
            report("scheduleSpeech", "success" to success, "status" to (result?.status?.name ?: "TIMEOUT"),
                "marks" to formatted.count { it in "，。！？,.!?" },
                "error" to (result?.errorCode ?: ""), "submitMs" to submitted - start,
                "totalMs" to SystemClock.elapsedRealtime() - start, "sourceIntact" to intact)
            check(success)
        } finally {
            val current = checkNotNull(repo.getById(id))
            check(current.titleFinal == entry.titleFinal && current.userBody == null &&
                current.summaryFinal == null && current.confirmedTags.isEmpty() && repo.loadDraft(id) == null)
            check(container.audioRepository.getMainAudio(id) == audio && copy.readBytes().contentEquals(wav.readBytes()))
            check(container.transcriptRepository.getLatest(id)?.transcriptTextEdited == null)
            queue.cancel(id)
            repo.deleteDream(id)
            check(repo.getById(id) == null && !copy.exists())
        }
    }

    @Test
    fun exerciseSpeech() = runBlocking(Dispatchers.IO) {
        val wav = publicSpeech()
        check(app.container.models.status(ModelPack.SPEECH).installed)
        val before = Debug.getPss()
        val start = SystemClock.elapsedRealtime()
        val result = app.container.asrEngine.transcribe(wav.absolutePath, "wav")
        val elapsed = SystemClock.elapsedRealtime() - start
        val reading = app.container.textPostProcessor.process(result.text, result.pauses)
        fun content(text: String) = text.filterNot { it.isWhitespace() || it in "，。！？,.!?" }
        check(content(result.text) == content(reading))
        val success = result.status == TranscriptStatus.SUCCESS && result.text.isNotBlank()
        report("exerciseSpeech", "success" to success, "language" to result.languageCode,
            "pauses" to result.pauses.size, "marks" to reading.count { it in "，。！？,.!?" },
            "internalMarks" to reading.dropLast(1).count { it in "，。！？,.!?" },
            "elapsedMs" to elapsed, "prepareMs" to (result.performanceMetrics?.modelPreparationMs ?: -1L),
            "inferenceMs" to (result.performanceMetrics?.inferenceMs ?: -1L),
            "audioMs" to (result.performanceMetrics?.audioDurationMs ?: -1L),
            "pssBeforeKiB" to before, "pssAfterKiB" to Debug.getPss())
        check(success) { "Public sample failed: ${result.failureReason}" }
    }

    @Test
    fun comparePlots() = runBlocking(Dispatchers.IO) {
        val data = fixture("pairs.tsv").readLines().drop(1).mapIndexedNotNull { i, line ->
            val row = line.split('\t')
            if (row.first() == "test") i + 2 to row else null
        }
        val dir = checkNotNull(app.container.models.directory(ModelPack.SEMANTICS))
        val start = SystemClock.elapsedRealtime()
        val vectors = MiniLmEngine(dir).use { encoder ->
            data.flatMap { it.second.drop(2) }.filter { it.isNotBlank() }.distinct().associateWith { text ->
                check(encoder.tokenCount(text) <= MiniLmEngine.MAX_TOKENS)
                encoder.embed(text)
            }
        }
        val elapsed = SystemClock.elapsedRealtime() - start
        fun score(query: String, candidate: String): Double {
            val a = vectors.getValue(query)
            val b = vectors.getValue(candidate)
            return a.indices.sumOf { a[it].toDouble() * b[it] }
        }
        var wins = 0
        var pairs = 0
        var falseMatches = 0
        val details = JSONObject()
        for ((line, row) in data) {
            val sameScene = score(row[2], row[4])
            if (row[3].isBlank()) {
                if (sameScene >= 0.58) falseMatches++
                continue
            }
            val similarPlot = score(row[2], row[3])
            pairs++
            if (similarPlot > sameScene) wins++
            details.put(line.toString(), JSONObject().put("plot", similarPlot).put("scene", sameScene))
        }
        check(pairs == 18 && data.size == 30)
        report("comparePlots", "wins" to wins, "pairs" to pairs, "falseMatches" to falseMatches,
            "texts" to vectors.size, "elapsedMs" to elapsed, "examples" to details)
    }

    @Test
    fun exerciseSemantic() = runBlocking(Dispatchers.IO) {
        val dir = checkNotNull(app.container.models.directory(ModelPack.SEMANTICS))
        var opens = 0
        val journal = SampleJournal()
        val connections = DreamConnections(journal, open = {
            opens++
            object : EmbeddingEngine {
                private val encoder = MiniLmEngine(dir)
                override fun embed(text: String) = encoder.embed(text)
                override fun tokenCount(text: String) = encoder.tokenCount(text)
                override fun close() = encoder.close()
            }
        }, recording = { false })
        val before = Debug.getPss()
        val start = SystemClock.elapsedRealtime()
        val first = connections.related("a").items.firstOrNull()?.other?.id
        val again = SystemClock.elapsedRealtime()
        val second = connections.related("a").items.firstOrNull()?.other?.id
        val end = SystemClock.elapsedRealtime()
        val success = first == "b" && second == first && opens == 1
        val clue = connections.byClue("a", "a dog chasing birds").items.firstOrNull()
        check(clue?.other?.id == "b" && clue.original == "小狗在湖边追逐飞鸟。")
        report("exerciseSemantic", "success" to success, "firstMs" to again - start, "repeatMs" to end - again,
            "clueMs" to SystemClock.elapsedRealtime() - end, "clueCorrect" to true,
            "opens" to opens, "pssBeforeKiB" to before, "pssAfterKiB" to Debug.getPss())
        check(success)
    }

    private class SampleJournal : RelationRepository {
        private val rows = mutableMapOf<String, List<JournalVector>>()
        override suspend fun documents() = listOf(
            JournalDocument("a", null, "小狗在湖边追逐飞鸟。", 3L),
            JournalDocument("b", null, "A puppy was chasing birds by the lake.", 2L),
            JournalDocument("c", null, "我在机场接朋友。", 1L),
        )
        override suspend fun vectors(model: String) = rows.values.flatten()
        override suspend fun replaceVectors(id: String, model: String, values: List<JournalVector>) {
            rows[id] = values
        }
        override suspend fun clearVectors() = rows.clear()
        override suspend fun feedback() = emptyList<JournalFeedback>()
        override suspend fun setFeedback(leftId: String, rightId: String, decision: String?) = error("Unexpected write")
    }
}
