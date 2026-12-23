package com.yuzlyn.mdeditor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.yuzlyn.mdeditor.data.book.ReaderMode
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.CaretShape
import com.yuzlyn.mdeditor.data.settings.CoverStyle
import com.yuzlyn.mdeditor.ui.i18n.ZhTwStrings
import com.yuzlyn.mdeditor.ui.screen.BookCoverSettingsScreen
import com.yuzlyn.mdeditor.ui.screen.CursorSettingsScreen
import com.yuzlyn.mdeditor.ui.screen.LayoutSettingsScreen
import com.yuzlyn.mdeditor.ui.screen.ReaderDefaultsScreen
import com.yuzlyn.mdeditor.ui.theme.MDEditorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ui.feice.mochi.anim.LocalMochiReduceMotion

class SettingsPagesTest {
    @get:Rule val compose = createComposeRule()
    private val settings = mutableStateOf(AppSettings(language = AppLanguage.ZH_TW))
    private val strings = ZhTwStrings
    private var changes = 0

    private fun update(transform: (AppSettings) -> AppSettings) {
        changes++
        settings.value = transform(settings.value)
    }

    @Test
    fun cursorOptionsStayOnPageAndReturnTogether() {
        var returned = false
        compose.setContent {
            MDEditorTheme(settings.value) {
                CursorSettingsScreen(settings.value, ::update) { returned = true }
            }
        }
        compose.onNodeWithText(strings.caretBlink).performTouchInput { click() }
        compose
            .onNodeWithText(strings.caretOutline)
            .performScrollTo()
            .performClick()
            .assertIsSelected()
        compose.onNodeWithText("150 ms").performScrollTo().performClick().assertIsSelected()
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNodeWithContentDescription(strings.back).performClick()
        compose.runOnIdle {
            assertTrue(returned)
            assertEquals(3, changes)
            assertEquals(false, settings.value.caret.blink)
            assertEquals(CaretShape.OUTLINE, settings.value.caret.shape)
            assertEquals(150, settings.value.caret.duration)
        }
    }

    @Test
    fun coverSwitchHandlesTapAndDragOnceAndKeepsSelectedStyle() {
        compose.setContent {
            MDEditorTheme(settings.value) { BookCoverSettingsScreen(settings.value, ::update) {} }
        }
        compose
            .onNodeWithText(strings.coverTrim)
            .performScrollTo()
            .performClick()
            .assertIsSelected()
        val toggle = compose.onNode(isToggleable(), useUnmergedTree = true)
        toggle.performTouchInput { swipeLeft() }
        compose.onNodeWithText(strings.coverTrim).assertDoesNotExist()
        toggle.performTouchInput { click() }
        compose.onNodeWithText(strings.coverTrim).assertIsSelected()
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(3, changes)
            assertTrue(settings.value.showBookCovers)
            assertEquals(CoverStyle.TRIM, settings.value.coverStyle)
        }
    }

    @Test
    fun selectingLayoutThroughSwitchDoesNotAlsoTriggerParentRow() {
        compose.setContent {
            MDEditorTheme(settings.value) { LayoutSettingsScreen(settings.value, ::update) {} }
        }
        compose.onNode(isOff(), useUnmergedTree = true).performTouchInput { click() }
        compose.onNode(isOn(), useUnmergedTree = true).performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(1, changes)
            assertTrue(settings.value.verticalLayout)
        }
    }

    @Test
    fun reducedMotionKeepsPressedRowStillAndSelectable() {
        compose.setContent {
            CompositionLocalProvider(LocalMochiReduceMotion provides true) {
                MDEditorTheme(settings.value) {
                    BookCoverSettingsScreen(settings.value, ::update) {}
                }
            }
        }
        val touched = compose.onNodeWithText(strings.coverTrim, useUnmergedTree = true)
        val before = touched.fetchSemanticsNode().boundsInRoot
        touched.performTouchInput {
            down(center)
            moveBy(Offset(1f, 0f), delayMillis = 150)
        }
        compose.mainClock.advanceTimeBy(400)
        assertEquals(before, touched.fetchSemanticsNode().boundsInRoot)
        touched.performTouchInput { up() }
        compose.onNodeWithText(strings.coverTrim).assertIsSelected()
        compose.runOnIdle { assertEquals(1, changes) }
    }

    @Test
    fun pressOnlyDeformsTouchedRowAndRestoresIt() {
        compose.setContent {
            MDEditorTheme(settings.value) { BookCoverSettingsScreen(settings.value, ::update) {} }
        }
        val touched = compose.onNodeWithText(strings.coverTrim, useUnmergedTree = true)
        val neighbor = compose.onNodeWithText(strings.coverLarge, useUnmergedTree = true)
        val before = touched.fetchSemanticsNode().boundsInRoot
        val adjacent = neighbor.fetchSemanticsNode().boundsInRoot
        compose.mainClock.autoAdvance = false
        touched.performTouchInput {
            down(center)
            moveBy(Offset(1f, 0f), delayMillis = 150)
        }
        compose.mainClock.advanceTimeBy(400)
        val pressed = touched.fetchSemanticsNode().boundsInRoot
        assertEquals(adjacent, neighbor.fetchSemanticsNode().boundsInRoot)
        touched.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1000)
        compose.mainClock.autoAdvance = true
        assertTrue("$before -> $pressed", pressed.width < before.width)
        assertEquals(before.width, touched.fetchSemanticsNode().boundsInRoot.width, 1f)
    }

    @Test
    fun pdfDefaultsKeepDirectionWhenSwitchingModesAndLeaveEbooksAlone() {
        compose.setContent {
            MDEditorTheme(settings.value) { ReaderDefaultsScreen(settings.value, ::update) {} }
        }
        compose.onNodeWithText(strings.pdfRightToLeft).performTouchInput { click() }
        compose.onAllNodesWithText(strings.readerModeScrollVertical).onFirst().performClick()
        compose.onNodeWithText(strings.pdfRightToLeft).assertDoesNotExist()
        compose.onAllNodesWithText(strings.readerModeScrollHorizontal).onFirst().performClick()
        compose.onNodeWithText(strings.pdfRightToLeft).assertExists()
        compose.runOnIdle {
            assertTrue(settings.value.pdfRightToLeft)
            assertEquals(ReaderMode.SCROLL_HORIZONTAL, settings.value.pdfMode)
            assertEquals(ReaderMode.PAGED, settings.value.readingMode)
        }
    }
}
