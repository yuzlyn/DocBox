package com.yuzlyn.mdeditor

import android.app.Application
import android.content.res.Configuration
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import com.yuzlyn.mdeditor.data.local.AppDatabase
import com.yuzlyn.mdeditor.data.local.NoteEntity
import com.yuzlyn.mdeditor.data.settings.WritingGuide
import com.yuzlyn.mdeditor.ui.component.CELL_PITCH_EM
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.screen.EditorScreen
import com.yuzlyn.mdeditor.ui.theme.MDEditorTheme
import com.yuzlyn.mdeditor.ui.viewmodel.FileViewModel
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import ui.feice.mochi.theme.MochiTheme

@OptIn(ExperimentalLayoutApi::class)
class EditorDirectionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun plain() = switchToHorizontal(WritingGuide.NONE)

    @Test fun ruled() = switchToHorizontal(WritingGuide.RULED)

    @Test fun grid() = switchToHorizontal(WritingGuide.GRID)

    private fun switchToHorizontal(guide: WritingGuide) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dao = AppDatabase.getInstance(app).noteDao()
        val id = UUID.randomUUID().toString()
        val text = "甲乙丙\n丁戊己"
        val model = FileViewModel(app)
        runBlocking { dao.insert(NoteEntity(id, "測試", "", text, "", 1, 1, true, guide.id)) }
        try {
            var more = ""
            var horizontal = ""
            lateinit var keyboardShown: () -> Boolean
            lateinit var keyboardHidden: () -> Boolean
            var advance = 0f
            compose.setContent {
                val ime = WindowInsets.ime
                val target = WindowInsets.imeAnimationTarget
                val density = LocalDensity.current
                keyboardShown = {
                    ime.getBottom(density) > 0 &&
                        ime.getBottom(density) == target.getBottom(density)
                }
                keyboardHidden = { ime.getBottom(density) == 0 && target.getBottom(density) == 0 }
                // 模擬器可能接著實體鍵盤，測試手機未接鍵盤時的首次點擊。
                val config = LocalConfiguration.current
                val phone =
                    remember(config) {
                        Configuration(config).apply { keyboard = Configuration.KEYBOARD_NOKEYS }
                    }
                CompositionLocalProvider(LocalConfiguration provides phone) {
                    MDEditorTheme {
                        advance =
                            with(density) { MochiTheme.textStyles.bodyLarge.fontSize.toPx() } *
                                if (guide == WritingGuide.GRID) CELL_PITCH_EM else 1f
                        more = LocalAppStrings.current.more
                        horizontal = LocalAppStrings.current.horizontalLayout
                        EditorScreen(id, model, {}, false, {})
                    }
                }
            }
            compose.waitUntil(5000) {
                model.notes.value.any { it.id == id && it.verticalLayout == true }
            }
            val body = compose.onAllNodes(hasSetTextAction()).onLast()
            body.assertTextEquals(text)
            compose.onNodeWithContentDescription(more).performTouchInput { click() }
            compose.onNodeWithText(horizontal).performTouchInput { click() }
            compose.waitUntil(5000) {
                model.notes.value.any { it.id == id && it.verticalLayout == false }
            }
            compose.waitForIdle()
            Espresso.pressBack()
            compose.waitForIdle()
            compose.onNodeWithText(horizontal).assertDoesNotExist()
            // 第一次點在第二、三字之間，留白層搶到事件時只會聚焦，游標仍在開頭。
            body.performTouchInput { click(Offset(advance * 2, advance / 2)) }
            body.assertIsFocused()
            assertEquals(
                TextRange(2),
                body.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange],
            )
            compose.waitUntil(5000) { keyboardShown() }
            Espresso.pressBack()
            compose.waitUntil(5000) { keyboardHidden() }
            body.performTouchInput { click(Offset(2f, advance / 2)) }
            assertEquals(
                TextRange.Zero,
                body.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange],
            )
            compose.waitUntil(5000) { keyboardShown() }
            body.assertTextEquals(text)
        } finally {
            runBlocking { dao.delete(id) }
        }
    }
}
