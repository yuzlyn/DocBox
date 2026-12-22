package com.yuzlyn.mdeditor

import android.content.Context
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.yuzlyn.mdeditor.data.book.*
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.source.*
import com.yuzlyn.mdeditor.ui.component.AppNavHost
import com.yuzlyn.mdeditor.ui.component.MochiRoutes
import com.yuzlyn.mdeditor.ui.i18n.EnUsStrings
import com.yuzlyn.mdeditor.ui.i18n.ZhTwStrings
import com.yuzlyn.mdeditor.ui.library.BookSourceSettingsScreen
import com.yuzlyn.mdeditor.ui.library.LibraryScreen
import com.yuzlyn.mdeditor.ui.library.SourceDetails
import com.yuzlyn.mdeditor.ui.library.SourceManager
import com.yuzlyn.mdeditor.ui.library.rememberLibraryShelf
import com.yuzlyn.mdeditor.ui.screen.GlobalSearchScreen
import com.yuzlyn.mdeditor.ui.screen.LibrarySearchScreen
import com.yuzlyn.mdeditor.ui.screen.SearchPage
import com.yuzlyn.mdeditor.ui.screen.SettingsScreen
import com.yuzlyn.mdeditor.ui.theme.MDEditorTheme
import com.yuzlyn.mdeditor.ui.theme.Space
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import ui.feice.mochi.anim.LocalMochiReduceMotion
import ui.feice.mochi.navigation.rememberMochiNavigator

class SourceInteractionTest {
    @get:Rule val compose = createComposeRule()
    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val store
        get() = SourceStore.get(context)

    private val raw =
        """{"bookSourceName":"Test Source","bookSourceUrl":"https://fixture.example/","searchUrl":"/search?q={{key}}","ruleSearch":{"bookList":"li","name":"text","bookUrl":"href"}}"""
    private val source
        get() = SourceImport.read(raw.reader()).entries.single()

    private val settings = AppSettings(language = AppLanguage.EN_US)

    private fun waitFor(text: String) =
        compose.waitUntil(6000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }

    private fun action(label: String) =
        hasAnyDescendant(hasText(label)) and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) and
            hasClickAction()

    private val fileButton = action("Import from file")

    private fun assertActionPair(leading: String, trailing: String, requireRow: Boolean = false) {
        val first =
            compose
                .onNode(action(leading))
                .assertIsDisplayed()
                .assertIsEnabled()
                .fetchSemanticsNode()
        val second =
            compose
                .onNode(action(trailing))
                .assertIsDisplayed()
                .assertIsEnabled()
                .fetchSemanticsNode()
        assertEquals(first.size, second.size)
        val a = first.boundsInRoot
        val b = second.boundsInRoot
        assertTrue(
            "Actions must align without overlap: $a, $b",
            (!requireRow && a.left == b.left && a.bottom < b.top) ||
                (a.top == b.top && a.right < b.left),
        )
    }

    private fun assertEmptyImportForm() {
        waitFor("Import from file")
        compose.onNode(fileButton).assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText("Import sources").assertDoesNotExist()
        compose.onNodeWithText("Only import trusted sources", substring = true).assertDoesNotExist()
    }

    private fun openLibrary(reduced: Boolean) {
        val library = BookLibrary(context)
        compose.setContent {
            CompositionLocalProvider(LocalMochiReduceMotion provides reduced) {
                MDEditorTheme(settings) {
                    LibraryScreen(
                        rememberLibraryShelf(library),
                        "",
                        false,
                        settings.coverStyle,
                        settings.libraryLayout,
                        settings.cardShape,
                        onOpenSearch = {},
                        showFolderPanel = false,
                        onDismissFolderPanel = {},
                        onOpenDrawer = {},
                        onToggleLayout = {},
                        onOpenProfile = {},
                        onOpenBook = { _, _, _ -> },
                    )
                }
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Test
    fun onlineActionsAreButtonsAndSourceChooserOpensAtHalfHeight() {
        val second =
            SourceImport.read(
                    raw.replace("fixture.example", "second.example")
                        .replace("Test Source", "Second Source")
                        .reader()
                )
                .entries
                .single()
        try {
            runBlocking { store.save(listOf(source, second)) }
            lateinit var keyboardSettled: () -> Boolean
            lateinit var keyboardHidden: () -> Boolean
            compose.setContent {
                val ime = WindowInsets.ime
                val target = WindowInsets.imeAnimationTarget
                val navigation = WindowInsets.navigationBars
                val density = LocalDensity.current
                keyboardSettled = { ime.getBottom(density) == target.getBottom(density) }
                keyboardHidden = { ime.getBottom(density) <= navigation.getBottom(density) }
                MDEditorTheme(settings) { LibrarySearchScreen(emptyList(), {}, {}) }
            }
            compose.onNode(hasSetTextAction()).performTextInput("demo")
            waitFor("Choose sources")
            assertActionPair("Search online sources", "Choose sources", requireRow = true)
            compose.onNodeWithText("No matching books").assertDoesNotExist()
            compose.waitUntil(6000) { keyboardSettled() }
            compose.onNode(action("Choose sources")).performTouchInput { click() }
            waitFor("Done")
            // IME animations run outside the Compose test clock and temporarily lift the sheet.
            compose.waitUntil(6000) { keyboardHidden() }
            compose.assertHalfSheetExpands(compose.onNodeWithText("Done"))
            compose.onNodeWithText("Clear").performTouchInput { click() }
            compose.onNodeWithText("Done").performTouchInput { click() }
            compose.onNode(action("Search online sources")).assertIsNotEnabled()
        } finally {
            runBlocking {
                store.delete(source)
                store.delete(second)
            }
        }
    }

    @Test
    fun libraryFabExpandsFromBottomAndCanReverseMidFlight() {
        openLibrary(false)
        val fab = compose.onNodeWithContentDescription("Import book")
        val close = compose.onNodeWithContentDescription("Cancel")
        val add = compose.onNodeWithText("Add source")
        compose.mainClock.autoAdvance = false
        fab.performTouchInput { click() }
        compose.mainClock.advanceTimeBy(80)
        val midway = add.fetchSemanticsNode().boundsInRoot
        close.performTouchInput { click() }
        compose.mainClock.advanceTimeBy(48)
        fab.performTouchInput { click() }
        compose.mainClock.advanceTimeBy(600)
        val settled = add.fetchSemanticsNode().boundsInRoot
        assertTrue(
            "$midway -> $settled",
            midway.center.y > settled.center.y && midway.width < settled.width,
        )
        close.performTouchInput { click() }
        compose.mainClock.advanceTimeBy(500)
        add.assertDoesNotExist()
    }

    @Test
    fun reducedMotionLibraryImportsWithOneTapAndKeepsDisabledState() {
        runBlocking { store.delete(source) }
        try {
            openLibrary(true)
            compose.mainClock.autoAdvance = false
            compose.onNodeWithContentDescription("Import book").performTouchInput { click() }
            compose.mainClock.advanceTimeBy(48)
            val add = compose.onNodeWithText("Add source")
            val initial = add.fetchSemanticsNode().boundsInRoot
            compose.mainClock.advanceTimeBy(350)
            assertEquals(initial, add.fetchSemanticsNode().boundsInRoot)
            compose.mainClock.autoAdvance = true
            add.performTouchInput { click() }
            assertEmptyImportForm()
            compose.onNode(hasSetTextAction()).performClick().performTextReplacement(raw)
            val submit =
                hasAnyDescendant(hasText("Import sources")) and isEnabled() and hasClickAction()
            compose.waitUntil(6000) {
                compose.onAllNodes(submit).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(submit).assertIsDisplayed().performTouchInput { click() }
            waitFor("Imported · 1")
            compose.onNodeWithText("Import selected sources").assertDoesNotExist()
            assertEquals(source.name, runBlocking { store.list(source.id) }.single().name)
            compose.onNodeWithText("Test Source").performScrollTo().performClick()
            compose.onNodeWithText("Enabled").performClick()
            waitFor("Disabled")
            runBlocking {
                store.save(listOf(source.copy(name = "Updated")))
                val updated = store.list(source.id).single()
                assertEquals("Updated", updated.name)
                assertFalse(updated.enabled)
            }
        } finally {
            runBlocking { store.delete(source) }
        }
    }

    @Test
    fun invalidAddressRemainsEditableAndCanBeRetried() {
        runBlocking { store.delete(source) }
        try {
            compose.setContent { MDEditorTheme(settings) { SourceManager {} } }
            assertEmptyImportForm()
            val input = compose.onNode(hasSetTextAction())
            input.performClick().performTextReplacement("http://fixture.example/")
            input.performImeAction()
            waitFor("Use a public HTTPS URL")
            val retry =
                compose.onNode(hasSetTextAction()).assertTextContains("http://fixture.example/")
            assertTrue(runBlocking { store.list(source.id) }.isEmpty())
            retry.performClick().performTextReplacement("[$raw,$raw]")
            retry.performImeAction()
            waitFor("Imported · 1\nSkipped duplicates or unsupported sources · 1")
            assertEquals(1, runBlocking { store.list(source.id) }.size)
        } finally {
            runBlocking { store.delete(source) }
        }
    }

    @Test
    fun largeBatchImportsAllOnDoneAndFiltersSavedSources() {
        val rules =
            (1..40).joinToString(",", "[", "]") {
                raw.replace("Test Source", "Fixture $it")
                    .replace("fixture.example", "fixture.example/#$it")
            }
        val fixtures = SourceImport.read(rules.reader()).entries
        try {
            compose.setContent { MDEditorTheme(settings) { SourceManager {} } }
            assertEmptyImportForm()
            compose.onNode(hasSetTextAction()).performClick().performTextReplacement(rules)
            compose.onNode(hasSetTextAction()).performImeAction()
            compose.waitUntil(6000) {
                compose
                    .onAllNodesWithText("Imported · 40", substring = true)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            assertTrue(
                runBlocking { store.list() }.map { it.id }.containsAll(fixtures.map { it.id })
            )
            compose
                .onNode(hasSetTextAction())
                .performScrollTo()
                .performClick()
                .performTextReplacement("40")
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Fixture 40"))
            compose.onNodeWithText("Fixture 40").assertIsDisplayed()
            compose.onNodeWithText("Fixture 1").assertDoesNotExist()
        } finally {
            runBlocking { fixtures.forEach { store.delete(it) } }
        }
    }

    @Test
    fun prioritySurvivesUpdatesAndRespectsDisabledSourcesAndLimit() {
        val fixtures = (1..40).map { source.copy(id = "priority-$it", name = "Priority $it") }
        val last = fixtures.last()
        try {
            runBlocking { store.save(fixtures) }
            compose.setContent { MDEditorTheme(settings) { BookSourceSettingsScreen {} } }
            waitFor(fixtures.first().name)
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(last.name))
            compose.onNodeWithText(last.name).performScrollTo().performClick()
            waitFor("Search first")
            compose.onNodeWithText("Search first").performClick()
            compose.waitUntil(6000) { runBlocking { store.list().first().id == last.id } }
            runBlocking {
                store.save(fixtures)
                assertTrue(store.list().first().priority)
                store.toggle(last)
                assertFalse(store.list().filter { it.enabled }.take(32).any { it.id == last.id })
                store.save(fixtures)
                assertFalse(store.list(last.id).single().enabled)
                store.toggle(store.list(last.id).single())
                assertEquals(last.id, store.list().first().id)
                fixtures.take(31).forEach { assertTrue(store.togglePriority(it)) }
                assertFalse(store.togglePriority(fixtures[31]))
                assertTrue(store.list().take(32).all { it.priority })
            }
        } finally {
            runBlocking { fixtures.forEach { store.delete(it) } }
        }
    }

    @Test
    fun managementFilterHasEqualGapsBetweenCards() {
        val fixtures =
            (1..9).map {
                SourceImport.read(
                        raw.replace("Test Source", "Spacing $it")
                            .replace("fixture.example", "spacing$it.example")
                            .reader()
                    )
                    .entries
                    .single()
            }
        try {
            val first = runBlocking {
                store.save(fixtures)
                store.list().first()
            }
            compose.setContent { MDEditorTheme(settings) { BookSourceSettingsScreen {} } }
            waitFor(first.name)
            val above = compose.onNodeWithText("Add source").fetchSemanticsNode().boundsInRoot
            val input = compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
            val below = compose.onNodeWithText(first.name).fetchSemanticsNode().boundsInRoot
            assertEquals(input.top - above.bottom, below.top - input.bottom, 2f)
            assertTrue(below.top - input.bottom >= with(compose.density) { Space.s150.toPx() } - 1f)
            compose.onNode(hasSetTextAction()).performTextReplacement("Spacing 9")
            compose.onNode(hasText("Spacing 9") and hasSetTextAction().not()).assertIsDisplayed()
            compose.onNodeWithText("Spacing 1").assertDoesNotExist()
        } finally {
            runBlocking { fixtures.forEach { store.delete(it) } }
        }
    }

    @Test fun sourcePagesSlideBothWays() = checkSourceMotion(false)

    @Test fun reducedSourcePagesSkipTravel() = checkSourceMotion(true)

    private fun checkSourceMotion(reduced: Boolean) {
        runBlocking { store.save(listOf(source)) }
        try {
            compose.setContent {
                CompositionLocalProvider(LocalMochiReduceMotion provides reduced) {
                    MDEditorTheme(settings) { BookSourceSettingsScreen {} }
                }
            }
            waitFor("Test Source")
            val row = compose.onNodeWithText("Test Source")
            val origin = row.fetchSemanticsNode().boundsInRoot.center.x
            compose.mainClock.autoAdvance = false
            row.performTouchInput { click() }
            compose.mainClock.advanceTimeBy(96)
            val field = compose.onNode(hasSetTextAction())
            val opening = field.fetchSemanticsNode().boundsInRoot.left
            compose.mainClock.advanceTimeBy(600)
            val opened = field.fetchSemanticsNode().boundsInRoot.left
            if (reduced) assertEquals(opened, opening, 1f)
            else assertTrue("$opening -> $opened", opening > opened)
            compose.onNodeWithContentDescription("Back").performTouchInput { click() }
            compose.mainClock.advanceTimeBy(96)
            val returning = row.fetchSemanticsNode().boundsInRoot.center.x
            if (reduced) assertEquals(origin, returning, 1f)
            else assertTrue("$returning -> $origin", returning < origin)
            compose.mainClock.advanceTimeBy(600)
            assertEquals(origin, row.fetchSemanticsNode().boundsInRoot.center.x, 1f)
            field.assertDoesNotExist()
        } finally {
            compose.mainClock.autoAdvance = true
            runBlocking { store.delete(source) }
        }
    }

    @Test
    fun settingsManagesTheSameSources() {
        runBlocking { store.save(listOf(source)) }
        try {
            compose.setContent {
                MDEditorTheme(settings) {
                    val nav = rememberMochiNavigator(MochiRoutes.SETTINGS)
                    AppNavHost(nav) { route ->
                        if (route == MochiRoutes.BOOK_SOURCES)
                            BookSourceSettingsScreen { nav.pop() }
                        else
                            SettingsScreen(
                                settings,
                                onChange = {},
                                onOpenTheme = {},
                                onOpenDarkMode = {},
                                onOpenFont = {},
                                onOpenDictionaries = {},
                                onOpenNoteBackground = {},
                                onChangeFolder = {},
                                onManageLibraryFolders = {},
                                onOpenLanguage = {},
                                onOpenLayout = {},
                                onOpenCursor = {},
                                onOpenBookCovers = {},
                                onOpenSources = { nav.push(MochiRoutes.BOOK_SOURCES, from = null) },
                                onOpenStats = {},
                                onBack = {},
                            )
                    }
                }
            }
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Manage sources"))
            val row = compose.onNodeWithText("Manage sources").performScrollTo()
            val originalPosition = row.fetchSemanticsNode().boundsInRoot.center.y
            row.performTouchInput { click() }
            waitFor("Test Source")
            compose.onNode(isDialog()).assertDoesNotExist()
            compose.onNodeWithText("Add source").performTouchInput { click() }
            assertEmptyImportForm()
            val address = compose.onNode(hasSetTextAction())
            val file = compose.onNode(fileButton)
            val start = file.fetchSemanticsNode().boundsInRoot.left
            assertEquals(
                compose.onNode(hasScrollToIndexAction()).fetchSemanticsNode().boundsInRoot.left +
                    with(compose.density) { Space.s200.toPx() },
                start,
                1f,
            )
            address.performTouchInput { click() }
            address.performTextReplacement("https://fixture.example/rules.json")
            assertActionPair("Import from file", "Import sources")
            assertEquals(start, file.fetchSemanticsNode().boundsInRoot.left, 1f)
            address.performTextReplacement("   ")
            assertEmptyImportForm()
            compose.onNodeWithContentDescription("Back").performTouchInput { click() }
            waitFor("Test Source")
            compose.onNodeWithText("Test Source").performTouchInput { click() }
            waitFor("Enabled")
            compose.onNodeWithText("Enabled").performTouchInput { click() }
            waitFor("Disabled")
            assertFalse(runBlocking { store.list(source.id) }.single().enabled)
            compose.onNodeWithContentDescription("Back").performTouchInput { click() }
            waitFor("Add source")
            compose.onNodeWithContentDescription("Back").performTouchInput { click() }
            compose.onNodeWithText("Add source").assertDoesNotExist()
            assertEquals(
                originalPosition,
                row.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.center.y,
                1f,
            )
        } finally {
            runBlocking { store.delete(source) }
        }
    }

    @Test fun loginUsesChildPageAndDiscardsCancelledInput() = checkLoginPage(false)

    @Test fun reducedLoginUsesChildPageAndDiscardsCancelledInput() = checkLoginPage(true)

    @Test fun nextPageButtonAppendsOnceAndStopsAtDuplicatePage() = checkPagination(false)

    @Test fun reducedMotionNextPageButtonAppendsOnce() = checkPagination(true)

    private fun checkPagination(reduced: Boolean) {
        val labels = if (reduced) ZhTwStrings else EnUsStrings
        val preferences = if (reduced) settings.copy(language = AppLanguage.ZH_TW) else settings
        val rule =
            raw.replace("fixture.example", "pagination.example")
                .replace("{{key}}", "{{key}}&page={{page}}")
        val entry = SourceImport.read(rule.reader()).entries.single()
        val pages = java.util.concurrent.CopyOnWriteArrayList<Int>()
        val release = CompletableDeferred<Unit>()
        val engine =
            object : SourceAdapter by store.engine {
                override suspend fun search(source: Source, keyword: String, page: Int): List<Hit> {
                    if (source.id != entry.id) return emptyList()
                    pages.add(page)
                    if (page == 2) release.await()
                    val index = page.coerceAtMost(2)
                    return listOf(Hit(source, "Book $index", "${source.base}book/$index"))
                }
            }
        try {
            runBlocking { store.save(listOf(entry)) }
            compose.setContent {
                CompositionLocalProvider(LocalMochiReduceMotion provides reduced) {
                    MDEditorTheme(preferences) {
                        SearchPage(onOpenBook = {}, onBack = {}, engine = engine)
                    }
                }
            }
            compose.onNode(hasSetTextAction()).performTextInput("Book")
            waitFor(labels.sourceOnline)
            val next = compose.onNode(action(labels.sourceNext))
            next.assertDoesNotExist()
            compose.onNode(action(labels.sourceOnline)).performTouchInput { click() }
            waitFor(labels.sourceNext)
            val button =
                next.assertIsDisplayed().assertIsEnabled().fetchSemanticsNode().boundsInRoot
            val book = compose.onNodeWithText("Book 1").fetchSemanticsNode().boundsInRoot
            assertTrue(button.width < book.width)
            assertEquals(book.center.x, button.center.x, 1f)
            assertTrue(button.height >= with(compose.density) { Space.s600.toPx() } - 1f)
            next.performTouchInput {
                down(center)
                cancel()
            }
            next.assertIsEnabled().performTouchInput {
                click()
                click()
            }
            next.assertIsNotEnabled()
            compose.onNodeWithText("Book 1").assertIsDisplayed()
            release.complete(Unit)
            waitFor("Book 2")
            compose.onNodeWithText("Book 1").assertIsDisplayed()
            assertEquals(listOf(1, 2), pages.toList())
            next.assertIsEnabled().performTouchInput { click() }
            compose.waitUntil(6000) {
                pages.size >= 3 &&
                    compose.onAllNodesWithText(labels.sourceNext).fetchSemanticsNodes().isEmpty()
            }
            compose.onAllNodesWithText("Book 2").assertCountEquals(1)
            assertEquals(listOf(1, 2, 3), pages.toList())
        } finally {
            release.complete(Unit)
            runBlocking { store.delete(entry) }
        }
    }

    @Test fun searchOffersBrowserWhenRequiredLoginIsMissing() = checkMissingLogin(false)

    @Test fun searchCanContinueInBrowserForSignedOutForms() = checkMissingLogin(true)

    private fun checkMissingLogin(form: Boolean) {
        val rule =
            raw.dropLast(1) +
                if (form) {
                    """, "auth":{"type":"form","path":"/login","usernameField":"email","passwordField":"password","sessionCookie":"sid"}}"""
                } else """, "auth":{"type":"basic"}}"""
        val entry = SourceImport.read(rule.reader()).entries.single()
        try {
            val sourceCount = runBlocking {
                store.save(listOf(entry))
                store.list().count { it.enabled }
            }
            compose.setContent {
                MDEditorTheme(settings) { LibrarySearchScreen(emptyList(), {}, {}) }
            }
            compose.onNode(hasSetTextAction()).performTextInput("demo")
            waitFor("Search online sources")
            // The test device can contain other sources. Only query our offline fixture.
            if (sourceCount > 1) {
                compose.onNode(action("Choose sources")).performTouchInput { click() }
                waitFor("Done")
                val sheet =
                    compose.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Done")))
                compose.assertHalfSheetExpands(compose.onNodeWithText("Done"))
                compose.onNodeWithText("Clear").performTouchInput { click() }
                sheet.performScrollToNode(hasText(entry.name))
                compose.onNodeWithText(entry.name).performScrollTo().performTouchInput { click() }
                compose.onNodeWithText(entry.name).assertIsSelected()
                compose
                    .onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText(entry.name)))
                    .performScrollToIndex(0)
                compose.onNodeWithText("Done").performTouchInput { click() }
                compose.waitUntil(6000) {
                    compose.onAllNodesWithText("Done").fetchSemanticsNodes().isEmpty()
                }
                compose
                    .onNode(action("Choose sources") and hasAnyDescendant(hasText("1")))
                    .assertExists()
            }
            compose.onNode(action("Search online sources")).assertIsEnabled().performTouchInput {
                click()
            }
            val label = if (form) "Search in browser" else "Open homepage"
            waitFor(label)
            compose.onNodeWithText(label).assertIsDisplayed()
            compose
                .onNodeWithText(if (form) "fixture.example" else "Sign in to fixture.example")
                .assertIsDisplayed()
            compose.onNodeWithText("No matching books").assertDoesNotExist()
            assertFalse(SourceNetwork.signedIn(entry))
        } finally {
            runBlocking { store.delete(entry) }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Test
    fun librarySourcePanelCanCancelEditingSiteAndOpenVerification() {
        val custom =
            raw.replace("fixture.example", "panel.invalid").dropLast(1) +
                """, "auth":{"type":"form","path":"/login","userOrigin":true,"defaultOrigin":"https://example.org/",
               "usernameField":"email","passwordField":"password","sessionCookie":"sid"}}"""
        val entry = SourceImport.read(custom.reader()).entries.single()
        try {
            runBlocking { store.save(listOf(entry)) }
            lateinit var keyboardSettled: () -> Boolean
            compose.setContent {
                val ime = WindowInsets.ime
                val target = WindowInsets.imeAnimationTarget
                val density = LocalDensity.current
                keyboardSettled = { ime.getBottom(density) == target.getBottom(density) }
                MDEditorTheme(settings) { SourceManager {} }
            }
            waitFor("Manage sources")
            compose.onNodeWithText("Manage sources").performTouchInput { click() }
            waitFor(entry.name)
            compose.onNodeWithText(entry.name).performTouchInput { click() }
            waitFor("Sign in")
            compose.onNodeWithText("Sign in").performTouchInput { click() }
            waitFor("Account")
            compose.onNodeWithText("https://example.org/").performTouchInput { click() }
            waitFor("Site address")
            val field = compose.onNode(hasSetTextAction())
            field.performTouchInput { click() }
            field.performTextReplacement("https://custom.example.org/")
            field.assertTextEquals("https://custom.example.org/")
            // 先等系統鍵盤的視窗變化結束，再取面板內返回列的觸控座標。
            compose.waitUntil(6000) { keyboardSettled() }
            compose.onNodeWithText("Back").assertIsDisplayed().performTouchInput { click() }
            waitFor("Account")
            compose.onNodeWithText("https://example.org/").assertIsDisplayed()
            compose.onNodeWithText("Verify in browser").assertIsDisplayed().assertHasClickAction()
        } finally {
            runBlocking { store.delete(entry) }
        }
    }

    private fun checkLoginPage(reduced: Boolean) {
        val entry =
            SourceImport.read(
                    """{"name":"Login fixture","opdsUrl":"https://fixture.example/feed",
            "auth":{"type":"basic"}}"""
                        .reader()
                )
                .entries
                .single()
        try {
            runBlocking { store.save(listOf(entry)) }
            compose.setContent {
                CompositionLocalProvider(LocalMochiReduceMotion provides reduced) {
                    MDEditorTheme(settings) { BookSourceSettingsScreen {} }
                }
            }
            waitFor("Add source")
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Login fixture"))
            compose.onNodeWithText("Sign-in required", substring = true).assertIsDisplayed()
            compose.onNodeWithText("Login fixture").performScrollTo().performTouchInput { click() }
            waitFor("Sign in")
            compose.onNodeWithText("Sign in").performTouchInput { click() }
            waitFor("Account")
            compose.onNode(isDialog()).assertDoesNotExist()
            compose.onNodeWithText("https://fixture.example/").assertIsDisplayed()
            compose.onNodeWithText("Verify in browser").assertIsDisplayed().assertHasClickAction()
            compose.onNode(action("Sign in")).assertIsNotEnabled()
            compose.onAllNodes(hasSetTextAction())[0].performTextInput("tester")
            compose.onAllNodes(hasSetTextAction())[1].performTextInput("cancelled")
            compose.onNode(action("Sign in")).assertIsEnabled()
            compose.onNodeWithContentDescription("Back").performTouchInput { click() }
            waitFor("Enabled")
            compose.onNodeWithText("Sign in").performTouchInput { click() }
            waitFor("Account")
            compose.onNodeWithText("Password").assertIsDisplayed()
            compose.onNode(action("Sign in")).assertIsNotEnabled()
            assertFalse(SourceNetwork.signedIn(entry))
        } finally {
            runBlocking { store.delete(entry) }
        }
    }

    @Test fun loginTemplateOpensAccountPageWithEditableDefault() = checkSiteEditor(false)

    @Test fun reducedMotionSiteEditorOpensAndReturnsImmediately() = checkSiteEditor(true)

    private fun checkSiteEditor(reduced: Boolean) {
        val custom =
            raw.replace("fixture.example", "preset.invalid").dropLast(1) +
                """, "auth":{"type":"form","path":"/login","userOrigin":true,"defaultOrigin":"https://example.org/",
               "usernameField":"email","passwordField":"password","sessionCookie":"sid"}}"""
        val entry = SourceImport.read(custom.reader()).entries.single()
        try {
            runBlocking { store.save(listOf(entry)) }
            compose.setContent {
                CompositionLocalProvider(LocalMochiReduceMotion provides reduced) {
                    MDEditorTheme(settings) { BookSourceSettingsScreen {} }
                }
            }
            waitFor("Add source")
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(entry.name))
            compose.onNodeWithText(entry.name).performScrollTo().performTouchInput { click() }
            waitFor("Sign in")
            compose.onNodeWithText("Sign in").performTouchInput { click() }
            waitFor("Account")
            compose.onNodeWithText("Password").assertIsDisplayed()
            compose.onNode(action("Sign in")).assertIsNotEnabled()
            val address = compose.onNodeWithText("https://example.org/")
            val origin = address.fetchSemanticsNode().boundsInRoot.center.x
            compose.mainClock.autoAdvance = false
            address.performTouchInput { click() }
            compose.mainClock.advanceTimeBy(96)
            val field = compose.onNode(hasSetTextAction())
            val opening = field.fetchSemanticsNode().boundsInRoot.left
            compose.mainClock.advanceTimeBy(600)
            val opened = field.fetchSemanticsNode().boundsInRoot.left
            if (reduced) assertEquals(opened, opening, 1f)
            else assertTrue("$opening -> $opened", opening > opened)
            compose.onNodeWithContentDescription("Back").performTouchInput { click() }
            compose.mainClock.advanceTimeBy(96)
            val returning = address.fetchSemanticsNode().boundsInRoot.center.x
            if (reduced) assertEquals(origin, returning, 1f)
            else assertTrue("$returning -> $origin", returning < origin)
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            compose.onNodeWithText("Verify in browser").assertIsDisplayed().assertHasClickAction()
            address.performTouchInput { click() }
            compose
                .onNode(hasSetTextAction())
                .performTextReplacement("https://custom.example.org/?ts=1234")
            compose.onNode(hasSetTextAction()).performImeAction()
            waitFor("Account")
            compose.onNodeWithText("https://custom.example.org/").assertIsDisplayed()
            runBlocking {
                store.save(listOf(entry))
                assertEquals(
                    "https://custom.example.org/",
                    store.loginSite(store.list(entry.id).single()).base,
                )
            }
        } finally {
            compose.mainClock.autoAdvance = true
            runBlocking { store.delete(entry) }
        }
    }

    @Test
    fun loginTemplateConfirmsSiteBeforeCredentialsAndSurvivesUpdates() {
        val custom =
            raw.replace("fixture.example", "fixture.invalid").dropLast(1) +
                """, "auth":{"type":"form","path":"/login","userOrigin":true,"usernameField":"email",
               "passwordField":"password","sessionCookie":"sid"}}"""
        val entry = SourceImport.read(custom.reader()).entries.single()
        try {
            runBlocking { store.save(listOf(entry)) }
            compose.setContent { MDEditorTheme(settings) { BookSourceSettingsScreen {} } }
            waitFor("Add source")
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(entry.name))
            compose.onNodeWithText("Sign-in required").assertIsDisplayed()
            compose.onNodeWithText(entry.name).performScrollTo().performTouchInput { click() }
            waitFor("Sign in")
            compose.onNodeWithText("Sign in").performTouchInput { click() }
            waitFor("Site URL (HTTPS)")
            compose.onNodeWithText("Password").assertDoesNotExist()
            compose.onNodeWithText("Verify in browser").assertDoesNotExist()
            compose.onNode(hasSetTextAction()).performTextInput("https://example.org/")
            compose.onNode(hasSetTextAction()).performImeAction()
            waitFor("Account")
            compose.onNodeWithText("https://example.org/").assertIsDisplayed()
            compose.onNodeWithText("Verify in browser").assertIsDisplayed().assertHasClickAction()
            compose.onNode(action("Sign in")).assertIsNotEnabled()
            runBlocking {
                store.save(listOf(entry))
                assertEquals("https://example.org/", store.list(entry.id).single().base)
            }
        } finally {
            runBlocking { store.delete(entry) }
        }
    }

    @Test
    fun newSourceFormHasNoBundledSources() {
        val originals = runBlocking { store.list() }
        compose.setContent { MDEditorTheme(settings) { BookSourceSettingsScreen {} } }
        waitFor("Add source")
        compose.onNodeWithText("Add source").performTouchInput { click() }
        assertEmptyImportForm()
        compose.onNodeWithText("Import bundled sources").assertDoesNotExist()
        assertEquals(originals, runBlocking { store.list() })
    }

    @Test fun bookDetailsOpenAtMediumAndExpand() = checkBookSheet(false)

    @Test fun reducedBookDetailsOpenAtMediumAndExpand() = checkBookSheet(true)

    private fun checkBookSheet(reduced: Boolean) {
        val hit = Hit(source, "Remote book", "${source.base}book.epub", fileFormat = "epub")
        compose.setContent {
            CompositionLocalProvider(LocalMochiReduceMotion provides reduced) {
                MDEditorTheme(settings) {
                    SourceDetails(listOf(hit), onSaved = {}, onRead = {}, onDismiss = {})
                }
            }
        }
        waitFor("Download")
        compose.assertHalfSheetExpands(compose.onNodeWithText(hit.title))
    }

    @Test fun toggleKeepsSwitchAndAnimatesBothWays() = checkToggle(false)

    @Test fun reducedToggleSkipsTravel() = checkToggle(true)

    private fun checkToggle(reduced: Boolean) {
        runBlocking { store.save(listOf(source)) }
        try {
            compose.setContent {
                CompositionLocalProvider(LocalMochiReduceMotion provides reduced) {
                    MDEditorTheme(settings) { BookSourceSettingsScreen {} }
                }
            }
            waitFor("Add source")
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(source.name))
            compose.onNodeWithText(source.name).performScrollTo().performTouchInput { click() }
            waitFor("Enabled")
            val toggle =
                compose.onNode(isToggleable() and (hasText("Enabled") or hasText("Disabled")))
            fun y() = compose.onNodeWithText("Delete").fetchSemanticsNode().boundsInRoot.center.y
            val start = y()
            compose.mainClock.autoAdvance = false
            fun change(enabled: Boolean): Float {
                toggle.performTouchInput { click() }
                compose.waitUntil(4000) {
                    compose.mainClock.advanceTimeByFrame()
                    compose
                        .onAllNodesWithText(if (enabled) "Enabled" else "Disabled")
                        .fetchSemanticsNodes()
                        .isNotEmpty()
                }
                compose.mainClock.advanceTimeBy(48)
                if (enabled) toggle.assertIsOn() else toggle.assertIsOff()
                return y()
            }
            val closing = change(false)
            compose.mainClock.advanceTimeBy(600)
            val off = y()
            assertTrue(off < start)
            if (reduced) assertEquals(off, closing, 1f)
            else assertTrue("$start -> $closing -> $off", closing > off && closing < start)
            val opening = change(true)
            compose.mainClock.advanceTimeBy(600)
            if (reduced) assertEquals(start, opening, 1f)
            else assertTrue("$off -> $opening -> $start", opening > off && opening < start)
            assertEquals(start, y(), 1f)
            assertTrue(runBlocking { store.list(source.id) }.single().enabled)
        } finally {
            compose.mainClock.autoAdvance = true
            runBlocking { store.delete(source) }
        }
    }

    @Test
    fun volumesHaveSeparateDownloadRowsAndNoChapterActions() {
        val hit = Hit(source, "Series", "${source.base}series")
        val volumes =
            listOf("One", "Two", "Three").map { title ->
                hit.copy(title = title, url = "${source.base}$title.epub", fileFormat = "epub")
            }
        compose.setContent {
            MDEditorTheme(settings) {
                SourceDetails(
                    listOf(hit),
                    existing = Listing(hit, emptyList(), volumes = volumes),
                    onSaved = {},
                    onRead = {},
                    onDismiss = {},
                )
            }
        }
        waitFor("One")
        compose.assertHalfSheetExpands(compose.onNodeWithText("Series"))
        for (volume in volumes) compose
            .onNodeWithText(volume.title)
            .performScrollTo()
            .assertIsDisplayed()
        compose.onAllNodesWithText("EPUB").assertCountEquals(3)
        compose.onAllNodesWithText("Download").assertCountEquals(3)
        compose.onNodeWithText("Read now").assertDoesNotExist()
    }

    @Test
    fun xpathAttributesWorkOnAndroid() = runBlocking {
        val reader = Rules(source.base, SourceScripts(context))
        val root = reader.root("<main><a href='/1'>Chapter</a></main>")
        assertEquals("/1", reader.extract(root, "//a/@href"))
    }

    @Test
    fun globalImeDoesNotSubmitOnline() {
        runBlocking { store.save(listOf(source)) }
        try {
            val local = ShelfBook("book", "private.epub", "Private journal.epub", 1L)
            compose.setContent {
                MDEditorTheme(settings) {
                    GlobalSearchScreen(emptyList(), listOf(local), {}, {}, {})
                }
            }
            compose.onNode(hasSetTextAction()).performTextInput("private")
            waitFor("Search online sources")
            val first = compose.onNodeWithText(local.title).fetchSemanticsNode().boundsInRoot
            val online =
                compose.onNodeWithText("Search online sources").fetchSemanticsNode().boundsInRoot
            assertTrue(first.bottom <= online.top)
            compose.onNode(hasSetTextAction()).performImeAction()
            compose.waitForIdle()
            compose.onNodeWithText("Online results", substring = true).assertDoesNotExist()
        } finally {
            runBlocking { store.delete(source) }
        }
    }

    @Test
    fun sandboxTransformsCannotSeeAndroidOrRetainState() = runBlocking {
        val scripts = SourceScripts(context)
        assertEquals(
            "ABC",
            scripts.evaluate(
                "globalThis.secret = 42; result.toUpperCase()",
                "abc",
                source.base,
                "",
                1,
            ),
        )
        assertEquals(
            "undefined,undefined,undefined,undefined",
            scripts.evaluate(
                "[typeof secret,typeof java,typeof fetch,typeof document].join(',')",
                "",
                source.base,
                "",
                1,
            ),
        )
    }

    @Test
    fun onlinePreviewBookmarkAndRemovalAreSeparate() = runBlocking {
        val listing =
            Listing(Hit(source, "Example", source.base), listOf(Chapter("First", source.base)))
        val library = BookLibrary(context)
        val id = listing.hit.id
        try {
            val entry = OnlineBooks.prepare(context, listing, false)
            library.touch(entry)
            assertFalse(library.books().any { it.id == entry.id })
            store.save(listOf(source))
            val saved = OnlineBooks.prepare(context, listing, true)
            store.delete(source)
            assertTrue(library.books().any { it.id == saved.id })
            val book = BookOpener.open(context, library.uriOf(saved))
            assertEquals("First", book.toc.first().title)
            assertEquals(saved.id, ReadingProgressStore(context).keyOf(book))
            library.remove(saved)
            assertFalse(OnlineBooks.dir(context, id).exists())
        } finally {
            store.delete(source)
            OnlineBooks.remove(context, id)
        }
    }
}
