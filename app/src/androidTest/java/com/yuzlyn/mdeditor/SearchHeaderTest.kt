package com.yuzlyn.mdeditor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.platform.app.InstrumentationRegistry
import com.yuzlyn.mdeditor.data.NoteModel
import com.yuzlyn.mdeditor.data.book.ShelfBook
import com.yuzlyn.mdeditor.data.source.SourceStore
import com.yuzlyn.mdeditor.ui.component.TopBarCircleButton
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.screen.GlobalSearchScreen
import com.yuzlyn.mdeditor.ui.screen.LibrarySearchScreen
import com.yuzlyn.mdeditor.ui.screen.SearchScreen
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.MDEditorTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class SearchHeaderTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun searchKeepsHomeButtonSizeAndFillsRemainingWidth() {
        val width = mutableStateOf(360.dp)
        val searching = mutableStateOf(false)
        var backLabel = ""
        var clearLabel = ""
        compose.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(width.value, 800.dp))
            ) {
                MDEditorTheme {
                    backLabel = LocalAppStrings.current.back
                    clearLabel = LocalAppStrings.current.clear
                    Box(Modifier.fillMaxSize().testTag("pane")) {
                        if (searching.value) {
                            SearchScreen(
                                emptyList(),
                                onOpenNote = {},
                                onBack = { searching.value = false },
                            )
                        } else {
                            TopBarCircleButton(
                                AppIcons.Menu,
                                "menu",
                                onClick = { searching.value = true },
                            )
                        }
                    }
                }
            }
        }

        fun topButton(description: String) =
            compose.onNode(
                hasClickAction() and
                    hasAnyDescendant(hasContentDescription(description)) and
                    !hasAnyDescendant(hasSetTextAction()),
                useUnmergedTree = true,
            )

        for (paneWidth in listOf(360.dp, 960.dp)) {
            compose.runOnIdle { width.value = paneWidth }
            val menu = topButton("menu")
            val homeButton = menu.getUnclippedBoundsInRoot()
            menu.performClick()
            val back = topButton(backLabel)
            val button = back.getUnclippedBoundsInRoot()
            val field =
                compose.onNode(
                    hasClickAction() and hasAnyDescendant(hasSetTextAction()),
                    useUnmergedTree = true,
                )
            val input = field.getUnclippedBoundsInRoot()
            val pane = compose.onNodeWithTag("pane").getUnclippedBoundsInRoot()
            assertEquals(homeButton.width.value, button.width.value, 0.5f)
            assertEquals(homeButton.height.value, button.height.value, 0.5f)
            assertEquals(
                (button.top + button.height / 2).value,
                (input.top + input.height / 2).value,
                1f,
            )
            assertTrue(input.left > button.right)
            assertEquals(60f, (input.left - pane.left).value, 1f)
            assertEquals(12f, (pane.right - input.right).value, 1f)
            compose.onNode(hasSetTextAction()).performTextInput("DocBox")
            assertEquals(input, field.getUnclippedBoundsInRoot())
            topButton(clearLabel).performClick()
            compose.onNode(hasSetTextAction()).assertTextEquals("").assertIsFocused()
            assertEquals(input, field.getUnclippedBoundsInRoot())
            back.performClick()
            compose.runOnIdle { assertTrue(!searching.value) }
        }
    }

    @Test
    fun librarySearchMatchesTitleAndFilenameAndOpensTheSelectedBook() {
        val first = ShelfBook("1", "a.epub", "海上日記.EPUB", 1L)
        val second = ShelfBook("2", "b.azw3", "Notebook.azw3", 2L)
        var opened: ShelfBook? = null
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val hasSources = runBlocking { SourceStore.get(context).list().any { it.enabled } }
        var noMatch = ""
        var online = ""
        compose.setContent {
            MDEditorTheme {
                noMatch = LocalAppStrings.current.libraryNoMatch
                online = LocalAppStrings.current.sourceOnline
                LibrarySearchScreen(
                    listOf(first, second),
                    onOpenBook = { opened = it },
                    onBack = {},
                )
            }
        }

        val input = compose.onNode(hasSetTextAction())
        input.assertIsFocused().performTextInput("  海上  ")
        compose.onNodeWithText(first.title).assertExists()
        compose.onNodeWithText(second.title).assertDoesNotExist()
        input.performTextReplacement("missing")
        compose.onNodeWithText(first.title).assertDoesNotExist()
        if (hasSources) {
            compose.onNodeWithText(online).assertExists()
            compose.onNodeWithText(noMatch).assertDoesNotExist()
        } else {
            compose.onNodeWithText(noMatch).assertExists()
        }
        input.performTextReplacement("BOOK.AZW3")
        compose.onNodeWithText(second.title).performClick()
        input.assertIsNotFocused()
        compose.runOnIdle { assertEquals(second, opened) }
    }

    @Test
    fun globalSearchShowsBothSourcesAndOpensTheCorrectResultAfterResizing() {
        val width = mutableStateOf(948.dp)
        val note = NoteModel("shared", "旅行日記", "", "Ocean", "假期", 1L, 1L)
        val book = ShelfBook("shared", "a.epub", "Ocean Atlas.epub", 1L)
        var openedNote: String? = null
        var openedBook: ShelfBook? = null
        compose.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(width.value, 760.dp))
            ) {
                MDEditorTheme {
                    GlobalSearchScreen(
                        notes = listOf(note),
                        books = listOf(book),
                        onOpenNote = { openedNote = it },
                        onOpenBook = { openedBook = it },
                        onBack = {},
                    )
                }
            }
        }
        val field = compose.onNode(hasSetTextAction())
        field.assertIsFocused().performTextInput(" ocean ")
        val left = compose.onNodeWithText(note.title)
        val right = compose.onNodeWithText(book.title)
        assertTrue(left.getUnclippedBoundsInRoot().right < right.getUnclippedBoundsInRoot().left)
        left.performSemanticsAction(SemanticsActions.OnClick)
        field.assertIsNotFocused()
        compose.runOnIdle {
            assertEquals(note.id, openedNote)
            width.value = 520.dp
        }
        field.assertTextEquals(" ocean ")
        // The IME can leave room for only one result. Both must now share a list, notes first.
        val list = compose.onNode(hasScrollToIndexAction())
        val index = list.fetchSemanticsNode().config[SemanticsProperties.IndexForKey]
        val noteIndex = index("note/${note.id}")
        val bookIndex = index("book/${book.id}")
        assertTrue(noteIndex >= 0 && bookIndex > noteIndex)
        list.performScrollToNode(hasText(book.title))
        compose.onNodeWithText(book.title).performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(book, openedBook) }
    }
}
