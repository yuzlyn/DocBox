package com.yuzlyn.mdeditor

import android.graphics.Bitmap
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import com.yuzlyn.mdeditor.ui.component.GridInk
import com.yuzlyn.mdeditor.ui.component.HomeGrid
import com.yuzlyn.mdeditor.ui.component.RuledBackground
import com.yuzlyn.mdeditor.ui.component.rememberGridInk
import com.yuzlyn.mdeditor.ui.component.rememberSmoothCaret
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.screen.EditorScreen
import com.yuzlyn.mdeditor.ui.theme.MDEditorTheme
import com.yuzlyn.mdeditor.ui.viewmodel.FileViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class EditorInputTest {
    @get:Rule val compose = createComposeRule()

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
                HomeGrid(StaggeredGridCells.Fixed(2), rememberLazyStaggeredGridState(), PaddingValues(48.dp)) {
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
