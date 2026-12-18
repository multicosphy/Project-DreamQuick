package com.dreamquick.app

import android.graphics.Bitmap
import android.os.Bundle
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Explicit two-stage verification on a new preview installation. Never run on the owner's app. */
@RunWith(AndroidJUnit4::class)
class PreviewJournalRoundTripTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val repo get() = (compose.activity.application as DreamQuickApp).container.dreamRepository
    private val title = "DQ-Test-1218-Blue-Ferry"
    private val story = "一只小狗沿着湖边追鸟，远处的渡船没有靠岸。"

    private fun waitFor(label: SemanticsMatcher) {
        compose.waitUntil(12_000) {
            compose.onAllNodes(label, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }
    private fun text(zh: String, en: String) = hasText(zh) or hasText(en)
    private fun guard() {
        assumeTrue(compose.activity.packageName == "com.dreamquick.app.preview")
        assumeTrue(InstrumentationRegistry.getArguments().getString("dqJournal") == "fresh")
        waitFor(text("点按录音","Tap to record"))
    }
    private fun screenshot(name: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val file = File(compose.activity.cacheDir, "dq-proof-$name.png")
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
    @Test
    fun newEntry() {
        guard()
        val repository = repo
        // An interrupted test may already have saved this exact fixture.
        val existing = runBlocking { repository.searchJournal(title, 2, 0).singleOrNull() }
        if (existing != null) {
            check(existing.title == title && existing.bodyPreview == story && existing.isTextOnly)
            instrumentation.sendStatus(0, Bundle().apply { putString("dqFixture", existing.id) })
            openAndRead(existing.id)
            return
        }
        screenshot("capture")
        compose.onNode(text("写下来","Write")).performClick()
        waitFor(text("还记得什么？","What do you remember?"))
        val fields = compose.onAllNodes(hasSetTextAction())
        fields.assertCountEquals(2)
        fields[0].performTextInput(title)
        fields[1].performTextInput(story)
        compose.onNode(text("保存","Save")).performClick()
        waitFor(text("点按录音","Tap to record"))
        val entry = runBlocking { repository.searchJournal(title, 2, 0).single() }
        check(entry.title == title && entry.bodyPreview == story && entry.isTextOnly)
        instrumentation.sendStatus(0, Bundle().apply { putString("dqFixture", entry.id) })
        openAndRead(entry.id)
    }
    private fun openAndRead(id: String) {
        val repository = repo
        val isolated = runBlocking {
            val doc = checkNotNull(repository.getById(id))
            check(doc.titleFinal == title && doc.userBody == story && doc.isTextOnly)
            check(repository.searchJournal("渡船", 20, 0).any { it.id == id })
            repository.getRecent(2).singleOrNull()?.id == id && repository.listNewDrafts().isEmpty()
        }
        // No screenshots or navigation when the owner's entries could be visible.
        if (!isolated) return
        compose.onNode(text("梦记","Journal")).performClick()
        waitFor(hasText(title))
        screenshot("journal")
        compose.onNode(hasText(title)).performClick()
        waitFor(text("编辑","Edit"))
        compose.onNode(hasText(story)).assertIsDisplayed()
        screenshot("read")
    }
    @Test
    fun readAfterUpgrade() {
        guard()
        openAndRead(checkNotNull(InstrumentationRegistry.getArguments().getString("fixtureId")))
    }
    @Test
    fun removeOwnFixture() {
        guard()
        val id = checkNotNull(InstrumentationRegistry.getArguments().getString("fixtureId"))
        val repository = repo
        runBlocking {
            val entry = checkNotNull(repository.getById(id))
            check(entry.userBody == story && entry.titleFinal == title && entry.isTextOnly)
            check(entry.summaryFinal == null && entry.confirmedTags.isEmpty() && repository.loadDraft(id) == null)
            repository.deleteDream(id)
            check(repository.getById(id) == null)
        }
    }
}
