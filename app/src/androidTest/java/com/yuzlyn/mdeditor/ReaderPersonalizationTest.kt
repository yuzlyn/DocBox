package com.yuzlyn.mdeditor

import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.espresso.action.ViewActions
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.platform.app.InstrumentationRegistry
import com.yuzlyn.mdeditor.ui.i18n.ZhTwStrings
import java.io.File
import org.junit.Rule
import org.junit.Test

class ReaderPersonalizationTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val strings = ZhTwStrings

    @Test
    fun steppersRestoreEachDirectionsValues() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File.createTempFile("reader-layout-", ".epub", context.cacheDir)
        try {
            instrumentation.context.assets.open("books/sample.epub").use { input ->
                file.outputStream().use { input.copyTo(it) }
            }
            val intent =
                Intent(context, ReaderPreviewActivity::class.java)
                    .putExtra("uri", Uri.fromFile(file).toString())
            ActivityScenario.launch<ReaderPreviewActivity>(intent).use {
                compose.waitUntil(15_000) {
                    compose
                        .onAllNodesWithText(strings.readerOpening)
                        .fetchSemanticsNodes()
                        .isEmpty()
                }
                Espresso.onView(isAssignableFrom(WebView::class.java)).perform(ViewActions.click())
                compose.waitUntil(5_000) {
                    compose
                        .onAllNodesWithText(strings.readerLayout)
                        .fetchSemanticsNodes()
                        .isNotEmpty()
                }
                layout("1.7", "20") { increment(strings.readerLineHeight, "1.8") }
                tap(strings.verticalLayoutLabel)
                layout("1.7", "20") { increment(strings.readerMargin, "24") }
                tap(strings.horizontalLayout)
                layout("1.8", "20")
                tap(strings.verticalLayoutLabel)
                layout("1.7", "24")
            }
        } finally {
            file.delete()
        }
    }

    private fun tap(label: String) {
        compose.onNodeWithContentDescription(label).performTouchInput { click() }
    }

    private fun increment(label: String, expected: String) {
        // MochiListRow 會合併語義。以步進器本身定位加號，避免寬窗中點到整列的空白處。
        compose.onNodeWithContentDescription(label, useUnmergedTree = true).performTouchInput {
            click(percentOffset(.85f, .5f))
        }
        compose.onNodeWithText(expected).assertIsDisplayed()
    }

    private fun layout(lineHeight: String, margin: String, action: () -> Unit = {}) {
        tap(strings.readerLayout)
        compose.onNodeWithText(lineHeight).assertIsDisplayed()
        compose.onNodeWithText(margin).assertIsDisplayed()
        action()
        Espresso.pressBack()
        compose.waitForIdle()
    }
}
