package com.yuzlyn.mdeditor

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.NoteModel
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.NoteLayout
import com.yuzlyn.mdeditor.data.stats.StatsSnapshot
import com.yuzlyn.mdeditor.ui.i18n.ZhTwStrings
import com.yuzlyn.mdeditor.ui.screen.HomeSection
import com.yuzlyn.mdeditor.ui.screen.MainScreen
import com.yuzlyn.mdeditor.ui.screen.SearchScreen
import com.yuzlyn.mdeditor.ui.screen.SettingsDetailScaffold
import com.yuzlyn.mdeditor.ui.stats.StatsScreen
import com.yuzlyn.mdeditor.ui.theme.MDEditorTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TopBarScrollTest {
    @get:Rule val compose = createComposeRule()
    private val settings =
        AppSettings(language = AppLanguage.ZH_TW, statsEnabled = true, noteLayout = NoteLayout.LIST)
    private val notes = List(50) { NoteModel("$it", "Note $it", "", "", "", 0, 0) }

    @Test
    fun notesFollowGrid() {
        compose.setContent {
            MDEditorTheme(settings) {
                MainScreen(
                    notes,
                    emptyList(),
                    true,
                    false,
                    settings,
                    {},
                    "",
                    section = HomeSection.NOTES,
                    onSectionChange = {},
                    selectedTag = null,
                    onSelectTag = {},
                    onNoteClick = {},
                    onCreateNewNote = { _, _ -> },
                    onFolderSelected = {},
                )
            }
        }
        checkBar(ZhTwStrings.menu)
    }

    @Test
    fun notebookBarFollowsTheActiveLayoutOnly() {
        val layout = mutableStateOf(NoteLayout.LIST)
        compose.setContent {
            MDEditorTheme(settings) {
                MainScreen(
                    emptyList(),
                    notes.map { it.title },
                    true,
                    false,
                    settings.copy(noteLayout = layout.value),
                    {},
                    "",
                    section = HomeSection.NOTEBOOKS,
                    onSectionChange = {},
                    selectedTag = null,
                    onSelectTag = {},
                    onNoteClick = {},
                    onCreateNewNote = { _, _ -> },
                    onFolderSelected = {},
                )
            }
        }
        val menu = compose.onNodeWithContentDescription(ZhTwStrings.menu, useUnmergedTree = true)
        scroll(200f)
        menu.assertIsNotDisplayed()
        compose.runOnIdle { layout.value = NoteLayout.MASONRY }
        menu.assertIsDisplayed()
        compose.runOnIdle { layout.value = NoteLayout.LIST }
        menu.assertIsNotDisplayed()
    }

    @Test
    fun statsFollowList() {
        compose.setContent {
            MDEditorTheme(settings) {
                StatsScreen(
                    StatsSnapshot(),
                    settings,
                    onOpenDrawer = {},
                    onOpenStatsSettings = {},
                    onEnableStats = {},
                )
            }
        }
        checkBar(ZhTwStrings.statsSettingsTitle)
    }

    @Test
    fun settingsFollowColumn() {
        compose.setContent {
            MDEditorTheme(settings) {
                SettingsDetailScaffold("Options", {}) { Spacer(Modifier.height(2000.dp)) }
            }
        }
        checkBar(ZhTwStrings.back)
    }

    @Test
    fun searchFollowsResultsAndResetsForNewQuery() {
        compose.setContent { MDEditorTheme(settings) { SearchScreen(notes, {}, {}) } }
        val input = compose.onNode(hasSetTextAction())
        input.performTextInput("Note")
        checkBar(ZhTwStrings.back)
        scroll(150f)
        input.performTextClearance()
        compose.onNodeWithContentDescription(ZhTwStrings.back).assertIsDisplayed()
    }

    private fun scroll(dp: Float) {
        val list =
            compose.onNode(
                SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
            )
        list.performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, with(compose.density) { dp.dp.toPx() })
        }
        compose.waitForIdle()
    }

    private fun checkBar(description: String) {
        val button = compose.onNodeWithContentDescription(description, useUnmergedTree = true)
        val start = button.assertIsDisplayed().fetchSemanticsNode().positionInRoot.y
        scroll(16f)
        assertEquals(
            start - with(compose.density) { 16.dp.toPx() },
            button.fetchSemanticsNode().positionInRoot.y,
            1f,
        )
        scroll(150f)
        button.assertIsNotDisplayed()
        scroll(-200f)
        assertEquals(start, button.assertIsDisplayed().fetchSemanticsNode().positionInRoot.y, 1f)
    }
}
