package com.yuzlyn.mdeditor

import android.graphics.Bitmap
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences
import com.yuzlyn.mdeditor.data.settings.CaretSettings
import com.yuzlyn.mdeditor.data.settings.CaretShape
import com.yuzlyn.mdeditor.data.settings.WritingGuide
import com.yuzlyn.mdeditor.ui.component.GridInk
import com.yuzlyn.mdeditor.ui.component.HomeGrid
import com.yuzlyn.mdeditor.ui.component.RuledBackground
import com.yuzlyn.mdeditor.ui.component.drawEditorCaret
import com.yuzlyn.mdeditor.ui.component.rememberGridInk
import com.yuzlyn.mdeditor.ui.component.rememberSmoothCaret
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.screen.EditorScreen
import com.yuzlyn.mdeditor.ui.theme.MDEditorTheme
import com.yuzlyn.mdeditor.ui.viewmodel.FileViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class EditorInputTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun caretPreferencesPersistAndDisableBlinking() {
        val preferences = AppSettingsPreferences(ApplicationProvider.getApplicationContext())
        val original = runBlocking { preferences.settings.first().caret }
        val custom = CaretSettings(CaretShape.OUTLINE, false, 0)
        try {
            runBlocking { preferences.update { it.copy(caret = custom) } }
            val loaded = runBlocking { preferences.settings.first().caret }
            assertEquals(custom, loaded)
            lateinit var cursor: State<Offset?>
            compose.setContent {
                MDEditorTheme(AppSettings(caret = loaded)) {
                    cursor = rememberSmoothCaret(Offset.Zero, true, false)
                }
            }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(720)
            assertEquals(Offset.Zero, cursor.value)
        } finally {
            runBlocking { preferences.update { it.copy(caret = original) } }
        }
    }

    @Test
    fun caretShapesFollowWritingDirection() {
        val shape = mutableStateOf(CaretShape.BAR)
        val vertical = mutableStateOf(false)
        compose.setContent {
            Box(
                Modifier.size(24.dp).testTag("caret").background(Color.White).drawBehind {
                    drawEditorCaret(Offset.Zero, size, Color.Blue, shape.value, vertical.value)
                }
            )
        }
        for (direction in listOf(false, true)) {
            for (style in CaretShape.entries) {
                compose.runOnIdle {
                    vertical.value = direction
                    shape.value = style
                }
                val pixels = compose.onNodeWithTag("caret").captureToImage().toPixelMap()
                val middle = pixels.width / 2
                val edge = pixels.width - 1
                val leading = if (direction) pixels[middle, 0] else pixels[0, middle]
                val trailing = if (direction) pixels[edge, middle] else pixels[middle, edge]
                assertEquals(style != CaretShape.UNDERLINE, leading.red < 0.9f)
                assertEquals(style != CaretShape.BAR, trailing.red < 0.9f)
                assertEquals(style == CaretShape.FILLED, pixels[middle, middle].red < 0.9f)
            }
        }
    }

    @Test
    fun smoothCaretRetargetsAndHidesDuringSelection() {
        val target = mutableStateOf(Offset.Zero)
        val visible = mutableStateOf(true)
        lateinit var cursor: State<Offset?>
        compose.setContent { cursor = rememberSmoothCaret(target.value, visible.value, false) }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        target.value = Offset(120f, 0f)
        compose.mainClock.advanceTimeBy(64)
        val midway = requireNotNull(cursor.value)
        assertTrue(midway.x > 0f && midway.x < 120f)
        target.value = Offset(10f, 80f)
        compose.mainClock.advanceTimeBy(180)
        assertEquals(target.value, cursor.value)
        visible.value = false
        compose.mainClock.advanceTimeByFrame()
        assertEquals(null, cursor.value)
    }

    @Test
    fun separatorsAreHalfwayBetweenLineCenters() {
        var boundary = 0f
        compose.setContent {
            val style = TextStyle(fontSize = 18.sp, lineHeight = 30.sp)
            val layout = rememberTextMeasurer().measure("國\n國", style)
            val shift = rememberGridInk(style).centerFromBaseline
            val pitch = layout.getLineBaseline(1) - layout.getLineBaseline(0)
            boundary = layout.getLineBaseline(0) + shift + pitch / 2f
            Box(Modifier.size(100.dp).testTag("guide").background(Color.White)) {
                RuledBackground(layout, shift, pitch, Color.Black, Modifier.matchParentSize())
            }
        }
        val pixels = compose.onNodeWithTag("guide").captureToImage().toPixelMap()
        val first = (0 until pixels.height).first { pixels[5, it].red < 0.95f }
        val last = (first until pixels.height).first { pixels[5, it].red >= 0.95f }
        assertEquals(boundary, (first + last) / 2f, 1f)
    }

    @Test
    fun shortMasonryMovesAndSpringsBack() {
        compose.setContent {
            MDEditorTheme {
                HomeGrid(
                    StaggeredGridCells.Fixed(2),
                    rememberLazyStaggeredGridState(),
                    PaddingValues(48.dp),
                ) {
                    item { Box(Modifier.fillMaxWidth().height(120.dp).testTag("card")) }
                }
            }
        }
        val card = compose.onNodeWithTag("card")
        val initial = card.getUnclippedBoundsInRoot().top
        card.performTouchInput {
            down(center)
            moveBy(Offset(0f, -80f))
            moveBy(Offset(0f, -80f))
        }
        compose.waitForIdle()
        val dragged = card.getUnclippedBoundsInRoot().top
        card.performTouchInput { up() }
        compose.waitForIdle()
        assertTrue("$initial -> $dragged", dragged < initial)
        assertEquals(initial.value, card.getUnclippedBoundsInRoot().top.value, 1f)
    }

    @Test
    fun ruledLinesReturnWithoutTyping() {
        val preferences = AppSettingsPreferences(ApplicationProvider.getApplicationContext())
        val original = runBlocking { preferences.settings.first() }
        val model = FileViewModel(ApplicationProvider.getApplicationContext())
        fun setGuide(guide: WritingGuide) {
            runBlocking {
                preferences.update { it.copy(writingGuide = guide.id, verticalLayout = false) }
            }
            compose.waitUntil(5000) { model.appSettings.value.writingGuide == guide.id }
            compose.waitForIdle()
        }
        try {
            compose.setContent {
                MDEditorTheme { EditorScreen("guide-test", model, {}, false, {}) }
            }
            setGuide(WritingGuide.NONE)
            val body = compose.onAllNodes(hasSetTextAction()).onLast()
            body.performTextInput("甲\n乙\n丙")
            body.assertTextEquals("甲\n乙\n丙")
            // Sample only the blank area alongside the three lines of text. The keyboard
            // can overlap the bottom of the field while its window insets animate.
            fun linePixels(): Int {
                val layouts = mutableListOf<TextLayoutResult>()
                body.performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
                    assertTrue(it(layouts))
                }
                val layout = layouts.single()
                assertEquals(3, layout.lineCount)
                val top = layout.getLineBaseline(0).toInt()
                val bottom = layout.getLineBaseline(2).toInt()
                val image = body.captureToImage().toPixelMap()
                assertTrue("Text lines must be visible", bottom < image.height)
                val x = image.width * 3 / 4
                val background = image[x, top]
                return (top + 1..bottom).count { y ->
                    image[x, y] != background && image[x, y - 1] == background
                }
            }
            assertEquals(0, linePixels())
            repeat(3) {
                setGuide(WritingGuide.RULED)
                assertTrue("Missing lines after toggle $it", linePixels() >= 2)
                setGuide(WritingGuide.NONE)
                assertEquals(0, linePixels())
            }
        } finally {
            runBlocking {
                preferences.update {
                    it.copy(
                        writingGuide = original.writingGuide,
                        verticalLayout = original.verticalLayout,
                    )
                }
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Test
    fun moreOpensAtHalfHeightAndExpandsWithASwipe() {
        val model = FileViewModel(ApplicationProvider.getApplicationContext())
        var more = ""
        lateinit var keyboardSettled: () -> Boolean
        compose.setContent {
            val ime = WindowInsets.ime
            val target = WindowInsets.imeAnimationTarget
            val density = LocalDensity.current
            keyboardSettled = { ime.getBottom(density) == target.getBottom(density) }
            MDEditorTheme {
                more = LocalAppStrings.current.more
                EditorScreen("input-test", model, {}, false, {})
            }
        }
        compose.onAllNodes(hasSetTextAction()).onLast().performTextInput("Hello")
        // Android 的鍵盤動畫獨立於 Compose 測試時鐘，等底欄停好再取得實際觸控座標。
        compose.waitUntil(6000) { keyboardSettled() }
        compose.onNodeWithContentDescription(more).performTouchInput { click() }
        compose.assertHalfSheetExpands(compose.onNodeWithText(more))
    }

    @Test
    fun oneTapOnFormatEdgeUsesCurrentSelection() {
        val model = FileViewModel(ApplicationProvider.getApplicationContext())
        var format = ""
        var bold = ""
        compose.setContent {
            MDEditorTheme {
                format = LocalAppStrings.current.format
                bold = LocalAppStrings.current.editorFormatBold
                EditorScreen("input-test", model, {}, false, {})
            }
        }
        val body = compose.onAllNodes(hasSetTextAction()).onLast()
        body.performTextInput("字體")
        body.performTextInputSelection(TextRange(0, 2))
        compose.onNodeWithContentDescription(format).performTouchInput {
            click(Offset(1f, center.y))
        }
        compose.onNodeWithText(bold).assertIsDisplayed().performClick()
        body.assertTextEquals("**字體**")
    }

    @Test
    fun keyboardAndSecondaryClickUseEditorSelection() {
        val model = FileViewModel(ApplicationProvider.getApplicationContext())
        var link = ""
        compose.setContent {
            MDEditorTheme {
                link = LocalAppStrings.current.link
                EditorScreen("input-test", model, {}, false, {})
            }
        }
        val body = compose.onAllNodes(hasSetTextAction()).onLast()
        body.performTextInput("字體")
        body.performTextInputSelection(TextRange(0, 2))
        body.performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.B) } }
        body.assertTextEquals("**字體**")
        body.performMouseInput { rightClick(Offset(60f, 60f)) }
        compose.waitForIdle()
        compose.onNodeWithText(link).performClick()
        body.assertTextEquals("**[字體](https://)**")
    }

    @Test
    fun glyphInkIsCenteredOnBothAxes() {
        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap.asImageBitmap())
        val ink = GridInk(Typeface.DEFAULT, 48f, null)
        for (glyph in listOf("田", "文", "a", "W", "0", "。")) {
            bitmap.eraseColor(0)
            ink.draw(canvas, glyph, 50f, 50f, Color.Black)
            val pixels = IntArray(10000)
            bitmap.getPixels(pixels, 0, 100, 0, 0, 100, 100)
            val visible = pixels.indices.filter { pixels[it] ushr 24 > 48 }
            assertTrue(glyph, visible.isNotEmpty())
            for (axis in listOf(visible.map { it / 100 }, visible.map { it % 100 })) {
                assertEquals(glyph, 49.5f, (axis.max() + axis.min()) / 2f, 1.5f)
            }
        }
    }
}
