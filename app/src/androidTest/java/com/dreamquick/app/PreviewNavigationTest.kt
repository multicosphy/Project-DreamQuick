package com.dreamquick.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Run only on an empty preview installation. Never records audio or modifies a journal. */
@RunWith(AndroidJUnit4::class)
class PreviewNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun entry(zh: String, en: String) = hasText(zh) or hasText(en)

    private fun awaitText(zh: String, en: String) {
        val label = entry(zh, en)
        compose.waitUntil(10_000) { compose.onAllNodes(label, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(label, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun captureAndEmptyWriterStayAccessibleWithoutMicrophone() {
        check(compose.activity.packageName == "com.dreamquick.app.preview")
        awaitText("点按录音", "Tap to record")
        compose.onNode(entry("写下来", "Write")).performScrollTo().performClick()
        awaitText("还记得什么？", "What do you remember?")
        compose.onNode(hasContentDescription("返回") or hasContentDescription("Back")).performClick()
        awaitText("点按录音", "Tap to record")
    }

    @Test
    fun journalAndStorageCanOpenOnFreshInstallWithoutWeights() {
        check(compose.activity.packageName == "com.dreamquick.app.preview")
        awaitText("点按录音", "Tap to record")
        compose.onNode(entry("梦记", "Journal")).performScrollTo().performClick()
        awaitText("搜一段梦", "Search dreams")
        compose.onNode(hasContentDescription("返回") or hasContentDescription("Back")).performClick()
        compose.onNode(hasContentDescription("设置") or hasContentDescription("Settings")).performClick()
        awaitText("梦记锁", "Journal lock")
        compose.onNode(entry("离线模型和存储", "Offline models and storage")).performScrollTo().performClick()
        awaitText("离线模型", "Offline models")
    }
}
