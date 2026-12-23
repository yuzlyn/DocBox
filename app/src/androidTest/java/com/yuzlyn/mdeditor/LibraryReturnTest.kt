package com.yuzlyn.mdeditor

import android.webkit.WebView
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.espresso.action.ViewActions
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.platform.app.InstrumentationRegistry
import com.yuzlyn.mdeditor.data.book.BookLibrary
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences
import com.yuzlyn.mdeditor.data.settings.CoverStyle
import com.yuzlyn.mdeditor.data.settings.HomeTarget
import com.yuzlyn.mdeditor.data.settings.NoteLayout
import com.yuzlyn.mdeditor.ui.i18n.ZhTwStrings
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class LibraryReturnTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun listReturnsToScrolledBook() = checkReturn(NoteLayout.LIST)

    @Test fun masonryReturnsToScrolledBook() = checkReturn(NoteLayout.MASONRY)

    @Test
    fun coverStaysInPlaceAfterOpeningFontSettings() =
        checkReturn(NoteLayout.MASONRY, visitFonts = true)

    @Test fun swipeDuringReturnKeepsToolbarAboveBook() = checkReturn(NoteLayout.LIST, swipe = true)

    @Test
    fun swipeDuringCoverReturnKeepsToolbarAboveBook() =
        checkReturn(NoteLayout.MASONRY, swipe = true)

    private fun checkReturn(
        layout: NoteLayout,
        visitFonts: Boolean = false,
        swipe: Boolean = false,
    ) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        if (swipe)
            assumeTrue("寬窗使用側推，沒有來源卡片轉場", context.resources.configuration.screenWidthDp < 600)
        val covers = visitFonts || (swipe && layout == NoteLayout.MASONRY)
        val preferences = AppSettingsPreferences(context)
        val original = runBlocking { preferences.settings.first() }
        val library = BookLibrary(context)
        val sample = instrumentation.context.assets.open("books/sample.epub").use { it.readBytes() }
        // 書卡縮放時，過長的書名會移過頂欄圖示的取樣區。滑動測試用短且不衝突的書名。
        val prefix =
            if (swipe) {
                val existing =
                    library.directory().list().orEmpty().toList() +
                        library.books().map { it.fileName }
                generateSequence(0) { it + 1 }
                    .map { "T$it-" }
                    .first { candidate ->
                        existing.none { it.startsWith(candidate, ignoreCase = true) }
                    }
            } else {
                "return-${System.nanoTime()}-"
            }
        try {
            repeat(50) { File(library.directory(), "$prefix$it.epub").writeBytes(sample) }
            runBlocking {
                library.refreshLocal()
                preferences.update {
                    it.copy(
                        homeTarget = HomeTarget.LIBRARY,
                        libraryLayout = layout,
                        language = AppLanguage.ZH_TW,
                        showBookCovers = covers,
                        coverStyle = CoverStyle.FIT,
                        statsEnabled = false,
                    )
                }
            }
            val books = library.books().filter { it.fileName.startsWith(prefix) }
            // 資料夾卡片排在單本書之前，保留測試書相對於可視區的位置。
            val folderCount = library.folders().size
            val target = books[35]
            fun bookCard(title: String) =
                if (covers) hasContentDescription(title) else hasText(title)
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                if (folderCount > 0) {
                    compose.waitUntil(15_000) {
                        compose
                            .onAllNodes(hasScrollToIndexAction())
                            .fetchSemanticsNodes()
                            .isNotEmpty()
                    }
                    compose.onNode(hasScrollToIndexAction()).performScrollToIndex(folderCount)
                }
                compose.waitUntil(15_000) {
                    compose
                        .onAllNodes(bookCard(books.first().title))
                        .fetchSemanticsNodes()
                        .isNotEmpty()
                }
                val grid = compose.onNode(hasScrollToIndexAction())
                if (folderCount > 0) grid.performScrollToIndex(0)
                val menu =
                    compose.onNodeWithContentDescription(ZhTwStrings.menu, useUnmergedTree = true)
                val buttons =
                    if (swipe) {
                        val all =
                            listOf(ZhTwStrings.toggleLayout, ZhTwStrings.menu, ZhTwStrings.sort)
                                .map {
                                    compose
                                        .onNodeWithContentDescription(it, useUnmergedTree = true)
                                        .fetchSemanticsNode()
                                        .boundsInRoot
                                }
                        val start = menu.fetchSemanticsNode().positionInRoot.y
                        val distance = with(compose.density) { 16.dp.toPx() }
                        grid.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, distance) }
                        assertEquals(
                            start - distance,
                            menu.fetchSemanticsNode().positionInRoot.y,
                            1f,
                        )
                        all
                    } else emptyList()
                grid.performScrollToIndex(folderCount + 33)
                compose.waitUntil(10_000) {
                    compose.onAllNodes(bookCard(target.title)).fetchSemanticsNodes().isNotEmpty()
                }
                val card = compose.onNode(bookCard(target.title)).assertIsDisplayed()
                if (swipe) {
                    menu.assertIsNotDisplayed()
                    card.performTouchInput { longClick() }
                    val cancel = compose.onNodeWithContentDescription(ZhTwStrings.cancel)
                    val pinned = cancel.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                    grid.performScrollToIndex(folderCount + 30)
                    assertEquals(
                        pinned,
                        cancel.assertIsDisplayed().fetchSemanticsNode().boundsInRoot,
                    )
                    cancel.performTouchInput { click() }
                    grid.performScrollToIndex(folderCount + 33)
                    menu.assertIsNotDisplayed()
                }
                val before = card.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                card.performTouchInput { click() }
                compose.waitUntil(15_000) {
                    compose
                        .onAllNodes(bookCard(target.title) or hasText(ZhTwStrings.readerOpening))
                        .fetchSemanticsNodes()
                        .isEmpty()
                }
                Espresso.onView(isAssignableFrom(WebView::class.java)).check(matches(isDisplayed()))
                // 最新時間已寫入，但可見網格的原卡必須仍在原處。
                assertEquals(target.id, library.books().first().id)
                if (swipe) {
                    val button = buttons.first { it.center.x in before.left..before.right }
                    swipeOnReturn(scenario, card, before, button)
                    grid.performScrollToIndex(0)
                    menu.assertIsDisplayed()
                    return@use
                }
                if (visitFonts) {
                    Espresso.onView(isAssignableFrom(WebView::class.java))
                        .perform(ViewActions.click())
                    compose.waitUntil(5_000) {
                        compose
                            .onAllNodesWithText(ZhTwStrings.font)
                            .fetchSemanticsNodes()
                            .isNotEmpty()
                    }
                    compose.onNodeWithContentDescription(ZhTwStrings.font).performTouchInput {
                        click()
                    }
                    compose.onNodeWithText(ZhTwStrings.fontImport).performTouchInput { click() }
                    compose.waitUntil(5_000) {
                        compose
                            .onAllNodesWithText(ZhTwStrings.fontLibrary)
                            .fetchSemanticsNodes()
                            .isNotEmpty()
                    }
                    Espresso.pressBack()
                    compose.waitForIdle()
                    Espresso.onView(isAssignableFrom(WebView::class.java))
                        .check(matches(isDisplayed()))
                }
                Espresso.pressBack()
                compose.waitForIdle()
                compose.waitUntil(5_000) {
                    compose.onAllNodes(bookCard(target.title)).fetchSemanticsNodes().isNotEmpty()
                }
                assertEquals(before, card.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
            }
        } finally {
            library.books().filter { it.fileName.startsWith(prefix) }.forEach(library::remove)
            runBlocking { preferences.update { original } }
        }
    }

    // 取頂欄原位置的合成像素，連同轉場額外繪製的圖層一起檢查。
    private fun iconPixels(button: Rect) =
        compose
            .onRoot()
            .captureToImage()
            .toPixelMap(
                button.left.toInt(),
                button.top.toInt(),
                button.width.toInt(),
                button.height.toInt(),
            )

    private fun swipeOnReturn(
        scenario: ActivityScenario<MainActivity>,
        card: SemanticsNodeInteraction,
        before: Rect,
        button: Rect,
    ) {
        val root = compose.onRoot()
        val clock = compose.mainClock
        clock.autoAdvance = false
        try {
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            clock.advanceTimeBy(112)
            val delta = before.center.y - button.center.y
            // 在縮回中的閱讀器下方起滑，書卡進入頂欄原位置時仍須維持收合。
            root.performTouchInput { down(percentOffset(.45f, .86f)) }
            try {
                repeat(4) {
                    root.performTouchInput { moveBy(Offset(0f, -delta / 4), 16) }
                    clock.advanceTimeByFrame()
                }
                clock.advanceTimeBy(112)
                val during = card.fetchSemanticsNode().boundsInRoot
                assertTrue("卡片未滑到頂欄 $button, $during", during.contains(button.center))
                compose
                    .onNodeWithContentDescription(ZhTwStrings.menu, useUnmergedTree = true)
                    .assertIsNotDisplayed()
                val frame = iconPixels(button)
                // 手指不動，和動畫結束後的同一張書卡比對，避免頂欄副本短暫重現。
                clock.advanceTimeBy(1000)
                val icon = iconPixels(button)
                var changed = 0
                for (y in 0 until icon.height) for (x in 0 until icon.width) {
                    if (abs(icon[x, y].luminance() - frame[x, y].luminance()) > .08f) changed++
                }
                val fraction = changed.toFloat() / (icon.width * icon.height)
                assertTrue("收合後出現頂欄殘影，像素變化比例 $fraction", fraction < .1f)
            } finally {
                root.performTouchInput { up() }
            }
        } finally {
            clock.autoAdvance = true
        }
        compose.waitForIdle()
    }
}
