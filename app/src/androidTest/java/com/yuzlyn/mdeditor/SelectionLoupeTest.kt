package com.yuzlyn.mdeditor

import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.espresso.Espresso
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.filters.SdkSuppress
import com.yuzlyn.mdeditor.data.book.Book
import com.yuzlyn.mdeditor.data.book.BookFormat
import com.yuzlyn.mdeditor.data.book.BookMetadata
import com.yuzlyn.mdeditor.data.book.ChapterContent
import com.yuzlyn.mdeditor.data.book.ReaderStyle
import com.yuzlyn.mdeditor.data.book.TocEntry
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.CatAccent
import com.yuzlyn.mdeditor.data.settings.ThemeMode
import com.yuzlyn.mdeditor.data.settings.WritingGuide
import com.yuzlyn.mdeditor.ui.component.HorizontalCellText
import com.yuzlyn.mdeditor.ui.component.VerticalBodyEditor
import com.yuzlyn.mdeditor.ui.component.buildHCellLayout
import com.yuzlyn.mdeditor.ui.reader.BookReaderView
import com.yuzlyn.mdeditor.ui.reader.ReaderSelection
import com.yuzlyn.mdeditor.ui.screen.ThemeSettingsScreen
import com.yuzlyn.mdeditor.ui.theme.MDEditorTheme
import com.yuzlyn.mdeditor.ui.theme.catPalettes
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@SdkSuppress(minSdkVersion = 28)
class SelectionLoupeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun verticalDrag() = drag(true)

    @Test fun horizontalDrag() = drag(false)

    private fun lens(): Offset {
        val node =
            compose
                .onNode(
                    SemanticsMatcher("text magnifier") { node ->
                        node.config.any { it.key.name == "MagnifierPositionInRoot" }
                    },
                    useUnmergedTree = true,
                )
                .fetchSemanticsNode()
        val property = node.config.first { it.key.name == "MagnifierPositionInRoot" }
        return (property.value as Function0<*>).invoke() as Offset
    }

    @Test
    fun plainHorizontalDrag() {
        val field = mutableStateOf(TextFieldValue("甲乙丙丁戊己庚辛壬癸"))
        compose.setContent {
            MDEditorTheme {
                BasicTextField(
                    field.value,
                    { field.value = it },
                    Modifier.size(300.dp).testTag("plain"),
                    textStyle = TextStyle(fontSize = 18.sp),
                )
            }
        }
        val paper = compose.onNodeWithTag("plain")
        val step = with(compose.density) { 18.sp.toPx() }
        paper.performTouchInput { down(Offset(step / 2, step / 2)) }
        compose.mainClock.advanceTimeBy(800)
        paper.performTouchInput { moveBy(Offset(step * 3, 0f)) }
        compose.waitForIdle()
        val first = lens()
        assertTrue(first.isSpecified)
        paper.performTouchInput { moveBy(Offset(step * 3, 0f)) }
        compose.waitForIdle()
        assertTrue(lens().x > first.x)
        paper.performTouchInput { up() }
        assertTrue(field.value.selection.length >= 5)
    }

    @Test fun horizontalReader() = reader(false)

    @Test fun verticalReader() = reader(true)

    @Test fun mixedSizeVerticalSelection() = reader(true, mixed = true)

    private fun evaluate(script: String): JSONArray {
        val result = AtomicReference<String>()
        Espresso.onView(isAssignableFrom(WebView::class.java)).check { view, _ ->
            (view as WebView).evaluateJavascript("(function() { $script })()") { result.set(it) }
        }
        compose.waitUntil(3000) { result.get() != null }
        return JSONArray(result.get())
    }

    private fun reader(vertical: Boolean, mixed: Boolean = false) {
        val loaded = AtomicBoolean()
        val selected = AtomicReference<ReaderSelection?>()
        val content =
            if (mixed) {
                """<p><span style="font-size:240%">序</span><span id="target">回，家</span></p>"""
            } else "<p>" + "春夏秋冬山水天地".repeat(80) + "</p>"
        val book =
            object : Book {
                override val metadata = BookMetadata("Reader", format = BookFormat.EPUB)
                override val chapterCount = 1
                override val toc = emptyList<TocEntry>()
                override val readingDirection = "ltr"

                override suspend fun readChapter(index: Int) = ChapterContent(content, "")

                override fun resolveHref(basePath: String, href: String) = null

                override fun chapterOfResource(key: String) = null

                override suspend fun readResource(key: String) = null

                override suspend fun cover() = null

                override fun close() = Unit
            }
        compose.setContent {
            MDEditorTheme {
                BookReaderView(
                    book,
                    0,
                    1,
                    null,
                    style = ReaderStyle(0xffffff, 0, 0, vertical = vertical),
                    onOpenChapter = { _, _ -> },
                    onProgress = { _, _, _ -> },
                    onLocation = { _, _ -> },
                    onCenterTap = {},
                    onLoaded = { loaded.set(true) },
                    onSelection = { selected.set(it) },
                    modifier = Modifier.size(300.dp, 420.dp).testTag("reader"),
                )
            }
        }
        compose.waitUntil(10000) { loaded.get() }
        val view = compose.onNodeWithTag("reader")
        if (mixed) {
            // Simulate an EPUB stylesheet that also applies to the reader's overlay divs.
            val target =
                evaluate(
                    """
                const style = document.createElement('style');
                style.textContent = 'div { margin: 16px; }';
                document.head.appendChild(style);
                const node = document.getElementById('target').firstChild;
                const range = document.createRange();
                range.setStart(node, 0); range.setEnd(node, 1);
                const r = range.getClientRects()[0];
                return [r.left, r.top, r.right, r.bottom].map(v => v * devicePixelRatio);
            """
                )
            fun px(i: Int) = target.getDouble(i).toFloat()
            // The last quarter of 回 produces a caret *after* the intended character.
            val touch = Offset((px(0) + px(2)) / 2, px(1) + (px(3) - px(1)) * 0.8f)
            view.performTouchInput { down(touch) }
            compose.waitUntil(3000) { lens().isSpecified }
            view.performTouchInput { up() }
            compose.waitUntil(3000) { selected.get() != null }
            val selection = requireNotNull(selected.get())
            assertEquals("回", selection.text)
            val b = selection.bounds
            val paint =
                evaluate(
                    """
                const native = CSS.highlights && CSS.highlights.get('docbox-selection');
                const range = native && [...native][0];
                const r = range ? range.getClientRects()[0] : document.querySelector('#__sel .__h').getBoundingClientRect();
                const edges = document.querySelectorAll('#__sel .__e');
                const start = edges[0].getBoundingClientRect(), end = edges[1].getBoundingClientRect();
                return [r.left, r.top, r.right, r.bottom, start.left, start.top, end.right, end.bottom]
                    .map(v => v * devicePixelRatio);
            """
                )
            listOf(b.left, b.top, b.right, b.bottom).forEachIndexed { i, bound ->
                assertEquals("selection $i", px(i), bound, 1f)
                assertEquals("highlight $i", px(i), paint.getDouble(i).toFloat(), 1f)
                assertEquals("handles $i", px(i), paint.getDouble(i + 4).toFloat(), 1f)
            }
            return
        }
        // A fixed screen centre can land between columns. Start on a visible glyph.
        val glyph =
            evaluate(
                """
            const node = document.querySelector('#__stage p').firstChild;
            const r = document.createRange();
            for (let i = 0; i < node.length; i++) {
                r.setStart(node, i); r.setEnd(node, i + 1);
                const b = r.getBoundingClientRect();
                if (b.left > 0 && b.top > 0 && b.bottom < innerHeight && b.right < innerWidth)
                    return [(b.left + b.right) * devicePixelRatio / 2, (b.top + b.bottom) * devicePixelRatio / 2];
            }
        """
            )
        val point = Offset(glyph.getDouble(0).toFloat(), glyph.getDouble(1).toFloat())
        view.performTouchInput { down(point) }
        compose.waitUntil(3000) { lens().isSpecified }
        val start = lens()
        val shift = if (vertical) Offset(0f, 140f) else Offset(140f, 0f)
        view.performTouchInput { moveBy(shift) }
        compose.waitForIdle()
        assertTrue((lens() - start - shift).getDistance() < 2f)
        view.performTouchInput { up() }
        compose.waitUntil(3000) { selected.get() != null }
    }

    @Test
    fun catppuccinThemesAndAccents() {
        val settings = mutableStateOf(AppSettings())
        compose.setContent {
            MDEditorTheme(settings.value) {
                ThemeSettingsScreen(settings.value, { settings.value = it(settings.value) }, {})
            }
        }
        for (mode in catPalettes.keys) {
            compose.onNodeWithText("Catppuccin ${mode.flavor}").performScrollTo().performClick()
            compose.waitForIdle()
            assertEquals(mode, settings.value.themeMode)
            val palette = catPalettes.getValue(mode)
            for (accent in CatAccent.entries) {
                val scheme = palette.scheme(accent)
                assertEquals(mode != ThemeMode.LATTE, scheme.isDark)
                assertEquals(palette.accent(accent), scheme.primary)
            }
        }
        compose.onNodeWithContentDescription("Teal").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(CatAccent.Teal, settings.value.catAccent)
        assertEquals(
            Color(0xff94e2d5),
            catPalettes.getValue(ThemeMode.MOCHA).accent(settings.value.catAccent),
        )
    }

    private fun drag(vertical: Boolean) {
        val text = "甲乙丙丁戊己庚辛壬癸".repeat(4)
        val field = mutableStateOf(TextFieldValue(text))
        val cell = with(compose.density) { 18.sp.toPx() * 1.3f }
        val style = TextStyle(fontSize = 18.sp, color = Color.Black)
        compose.setContent {
            MDEditorTheme {
                val modifier =
                    Modifier.size(300.dp, 360.dp).background(Color.White).testTag("paper")
                if (vertical) {
                    VerticalBodyEditor(
                        field.value,
                        { field.value = it },
                        style,
                        remember { FocusRequester() },
                        0.dp,
                        modifier,
                        writingGuide = WritingGuide.GRID,
                    )
                } else {
                    HorizontalCellText(
                        remember { buildHCellLayout(text, 12) },
                        cell,
                        cell / 1.3f,
                        style,
                        Color.Black,
                        Color.Blue,
                        Color.LightGray,
                        Color.Gray,
                        false,
                        field.value.selection,
                        false,
                        cell * 1.4f / 1.3f,
                        modifier,
                        onTap = {},
                        onSelect = { field.value = field.value.copy(selection = it) },
                    )
                }
            }
        }
        val paper = compose.onNodeWithTag("paper", useUnmergedTree = true)
        val start =
            with(compose.density) {
                if (vertical) Offset(284.dp.toPx() - 18.sp.toPx() * 0.86f, 22.dp.toPx() + cell / 2)
                else Offset(cell / 2, cell / 2)
            }
        paper.performTouchInput { down(start) }
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
        assertTrue("long press ${field.value.selection}", !field.value.selection.collapsed)
        val origin = lens()
        assertTrue(origin.isSpecified)
        for (index in 1..8) {
            val shift = if (vertical) Offset(0f, index * cell) else Offset(index * cell, 0f)
            paper.performTouchInput { moveTo(start + shift) }
            compose.waitForIdle()
            assertTrue("lens at $index", (lens() - origin - shift).getDistance() < 2f)
        }
        assertEquals(TextRange(0, 9), field.value.selection)
        paper.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
        assertTrue(!lens().isSpecified)
    }
}
