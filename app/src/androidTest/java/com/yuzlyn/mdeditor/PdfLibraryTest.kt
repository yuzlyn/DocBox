package com.yuzlyn.mdeditor

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.database.MatrixCursor
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SdkSuppress
import com.yuzlyn.mdeditor.data.book.BookLibrary
import com.yuzlyn.mdeditor.data.book.BookOpener
import com.yuzlyn.mdeditor.data.book.BookShare
import com.yuzlyn.mdeditor.data.book.ReaderMode
import com.yuzlyn.mdeditor.data.book.ReadingProgress
import com.yuzlyn.mdeditor.data.book.ReadingProgressStore
import com.yuzlyn.mdeditor.data.book.ReadingTheme
import com.yuzlyn.mdeditor.data.importer.resolveShelfName
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.CoverStyle
import com.yuzlyn.mdeditor.data.settings.NoteLayout
import com.yuzlyn.mdeditor.data.settings.ReaderSettings
import com.yuzlyn.mdeditor.ui.component.AppNavHost
import com.yuzlyn.mdeditor.ui.component.MochiRoutes
import com.yuzlyn.mdeditor.ui.component.rememberAppNavigator
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.library.BookCoverCache
import com.yuzlyn.mdeditor.ui.library.LibraryScreen
import com.yuzlyn.mdeditor.ui.library.LibraryShelf
import com.yuzlyn.mdeditor.ui.library.rememberLibraryShelf
import com.yuzlyn.mdeditor.ui.navigation.LibraryFolder
import com.yuzlyn.mdeditor.ui.screen.PdfViewerScreen
import com.yuzlyn.mdeditor.ui.theme.MDEditorTheme
import java.io.File
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ui.feice.mochi.anim.LocalMochiReduceMotion
import ui.feice.mochi.navigation.MochiNavigator

class PdfLibraryTest {
    @get:Rule val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val root = File(app.cacheDir, "pdf-library-${System.nanoTime()}").apply { mkdirs() }
    private var resolver: ContentResolver? = null
    private val context =
        object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this

            override fun getFilesDir() = root

            override fun getContentResolver() = resolver ?: super.getContentResolver()

            override fun getSharedPreferences(name: String, mode: Int) =
                app.getSharedPreferences(root.name, mode)
        }
    private val library = BookLibrary(context)

    @After
    fun cleanup() {
        root.deleteRecursively()
        app.deleteSharedPreferences(root.name)
    }

    private fun volume(series: String, height: Int, pages: Int = 1): File {
        val file = File(root, "$series/01.PDF")
        file.parentFile!!.mkdirs()
        val pdf = PdfDocument()
        try {
            repeat(pages) {
                pdf.finishPage(
                    pdf.startPage(PdfDocument.PageInfo.Builder(240, height, it + 1).create())
                )
            }
            file.outputStream().use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return file
    }

    @Test
    fun sameVolumeNameInDifferentSeriesSurvivesReopenAndDeletion() = runBlocking {
        val first = volume("first", 360)
        val second = volume("second", 480)
        val unnamed = first.copyTo(File(root, "vol1"))
        assertEquals("vol1.pdf", resolveShelfName(context, Uri.fromFile(unnamed)))
        assertEquals(first.name, resolveShelfName(context, Uri.fromFile(first)))
        val a = library.import(Uri.fromFile(first), first.name, "first")
        val b = library.import(Uri.fromFile(second), second.name, "second")
        assertNotEquals(a.id, b.id)
        assertEquals(a.id, library.import(Uri.fromFile(first), first.name, "first").id)
        assertTrue(library.fileOf(b).readBytes().contentEquals(second.readBytes()))
        first.copyTo(File(library.directory(), "single.pdf"))
        library.refreshLocal()
        val reopened = BookLibrary(context)
        assertEquals(3, reopened.books().size)
        assertTrue(reopened.books().all { it.isPdf })
        assertEquals(a, reopened.booksIn("first").single())
        assertEquals(b, reopened.booksIn("second").single())
        reopened.remove(a)
        assertTrue(first.exists())
        second.delete()
        assertNotNull(BookCoverCache(reopened).load(b))
        assertEquals(2, reopened.books().size)
    }

    private lateinit var navigator: MochiNavigator
    private lateinit var shelf: LibraryShelf
    private lateinit var scanningLabel: String
    private var opened = ""
    private var back = ""

    private fun showFolderShelf(
        reduced: Boolean,
        covers: Boolean = false,
        style: () -> CoverStyle = { CoverStyle.FIT },
    ) {
        val settings = AppSettings()
        compose.setContent {
            CompositionLocalProvider(LocalMochiReduceMotion provides reduced) {
                MDEditorTheme(settings) {
                    back = LocalAppStrings.current.back
                    navigator = rememberAppNavigator()
                    scanningLabel = LocalAppStrings.current.libraryScanning
                    shelf = rememberLibraryShelf(library)
                    AppNavHost(navigator) { route ->
                        LibraryScreen(
                            shelf,
                            "",
                            covers,
                            style(),
                            if (covers) NoteLayout.MASONRY else NoteLayout.LIST,
                            settings.cardShape,
                            folderId = (MochiRoutes.decode(route) as? LibraryFolder)?.id,
                            onOpenFolder = { id, source ->
                                navigator.push(MochiRoutes.encode(LibraryFolder(id)), from = source)
                            },
                            onOpenSearch = {},
                            onOpenDrawer = {},
                            onToggleLayout = {},
                            onOpenProfile = {},
                            onOpenBook = { _, name, _ -> opened = name },
                        )
                    }
                }
            }
        }
    }

    @Test fun scanShowsAnimatedProgressUntilFinished() = checkScanLoading(false)

    @Test fun scanShowsStaticLabelWithReducedMotion() = checkScanLoading(true)

    private fun checkScanLoading(reduced: Boolean) {
        showFolderShelf(reduced)
        val finish = CompletableDeferred<Unit>()
        compose.runOnIdle { shelf.scan { finish.await() } }
        val label = compose.onNodeWithText(scanningLabel)
        val clock = compose.mainClock
        clock.autoAdvance = false
        try {
            clock.advanceTimeBy(250)
            val first = label.assertIsDisplayed().captureToImage().asAndroidBitmap()
            clock.advanceTimeBy(250)
            val second = label.assertIsDisplayed().captureToImage().asAndroidBitmap()
            assertEquals(reduced, first.sameAs(second))
        } finally {
            finish.complete(Unit)
            clock.autoAdvance = true
        }
        compose.waitForIdle()
        label.assertDoesNotExist()
    }

    @Test fun folderCardGroupsAndOrdersVolumesWithReducedMotion() = checkFolder(true)

    @Test fun folderAnimatesOpenAndReturnThroughAppNavigator() = checkFolder(false)

    private fun checkFolder(reduced: Boolean) {
        context.getSharedPreferences("book_library", Context.MODE_PRIVATE).edit {
            putString(
                "folders",
                """[{"id":"first","treeUri":"content://test/tree/first","name":"Series"}]""",
            )
        }
        val file = volume("first", 360)
        runBlocking {
            for (n in listOf(2, 10, 1)) {
                val copy = file.copyTo(File(root, "Vol $n.pdf"))
                library.import(Uri.fromFile(copy), copy.name, "first")
            }
            library.import(Uri.fromFile(file), "Single.pdf")
        }
        showFolderShelf(reduced)
        compose.waitUntil(6000) {
            compose.onAllNodesWithText("Single").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Vol 1").assertDoesNotExist()
        fun checkTransition(action: () -> Unit) {
            val clock = compose.mainClock
            clock.autoAdvance = false
            try {
                action()
                clock.advanceTimeBy(112)
                compose.runOnIdle { assertEquals(!reduced, navigator.isTransitioning) }
            } finally {
                clock.autoAdvance = true
            }
            compose.runOnIdle { assertTrue(!navigator.isTransitioning) }
        }
        val before = compose.onNodeWithText("Series").fetchSemanticsNode().boundsInRoot
        checkTransition { compose.onNodeWithText("Series").performClick() }
        compose.onNodeWithText("Single").assertDoesNotExist()
        fun top(n: Int) = compose.onNodeWithText("Vol $n").fetchSemanticsNode().boundsInRoot.top
        assertTrue(top(1) < top(2) && top(2) < top(10))
        compose.onNodeWithText("Vol 2").performClick()
        compose.runOnIdle { assertEquals("Vol 2.pdf", opened) }
        checkTransition { compose.onNodeWithContentDescription(back).performClick() }
        assertEquals(
            before,
            compose.onNodeWithText("Series").assertIsDisplayed().fetchSemanticsNode().boundsInRoot,
        )
        compose.onNodeWithText("Single").assertIsDisplayed()
    }

    @SdkSuppress(minSdkVersion = 29)
    @Test
    fun scanIndexesLargeVolumesWithoutOpeningThem() = runBlocking {
        val source = volume("source", 360)
        val comic = File(root, "combo.mobi")
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .context
            .assets
            .open("books/combo.mobi")
            .use { input -> comic.outputStream().use { input.copyTo(it) } }
        var queries = 0
        var opens = 0
        var volumes = 500
        val provider =
            object : ContentProvider() {
                override fun onCreate() = true

                override fun getType(uri: Uri) = "application/pdf"

                override fun insert(uri: Uri, values: ContentValues?) = error("read only")

                override fun update(
                    uri: Uri,
                    values: ContentValues?,
                    selection: String?,
                    selectionArgs: Array<out String>?,
                ) = error("read only")

                override fun delete(
                    uri: Uri,
                    selection: String?,
                    selectionArgs: Array<out String>?,
                ) = error("read only")

                override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
                    opens++
                    val file = if (uri.lastPathSegment == "mobi") comic else source
                    return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                }

                override fun query(
                    uri: Uri,
                    projection: Array<out String>?,
                    selection: String?,
                    selectionArgs: Array<out String>?,
                    sortOrder: String?,
                ): MatrixCursor {
                    queries++
                    return MatrixCursor(requireNotNull(projection)).apply {
                        if (DocumentsContract.getDocumentId(uri) == "first") {
                            repeat(volumes) {
                                addRow(
                                    arrayOf<Any?>(
                                        "vol$it",
                                        "$it.PDF",
                                        "application/pdf",
                                        150_000_000L,
                                    )
                                )
                            }
                            addRow(arrayOf<Any?>("other", "other", Document.MIME_TYPE_DIR, null))
                            addRow(arrayOf<Any?>("ignore", "unrelated.png", "image/png", 100))
                        } else {
                            addRow(
                                arrayOf<Any?>(
                                    "mobi",
                                    "combo.mobi",
                                    "application/octet-stream",
                                    comic.length(),
                                )
                            )
                            addRow(arrayOf<Any?>("extra", "0.PDF", "application/pdf", null))
                            addRow(arrayOf<Any?>("mime", "Extra", "application/pdf", 200))
                        }
                    }
                }
            }
        resolver = ContentResolver.wrap(provider)
        context.getSharedPreferences("book_library", Context.MODE_PRIVATE).edit {
            putString(
                "folders",
                """[{"id":"first","treeUri":"content://test/tree/first","name":"Series"}]""",
            )
        }
        val folder = library.folders().single()
        val ms = measureTimeMillis { assertEquals(503, library.scanFolder(folder)) }
        Log.i("DocBoxScan", "503 PDF/MOBI entries in $ms ms, $queries queries, $opens opens")
        assertEquals(2, queries)
        assertEquals(0, opens)
        assertTrue(library.directory().listFiles()!!.isEmpty())
        val books = BookLibrary(context).books()
        assertEquals(503, books.size)
        assertEquals(2, books.count { it.displayName == "0.PDF" })
        val book = books.first { it.displayName == "1.PDF" }
        assertEquals(150_000_000L, book.documentSize)
        assertEquals("content", library.uriOf(book).scheme)
        assertEquals(0, library.scanFolder(folder))
        assertEquals(0, opens)
        assertNotNull(BookCoverCache(library).load(book))
        assertEquals(1, opens)
        val linked = books.single { it.displayName == comic.name }
        assertEquals("content", library.uriOf(linked).scheme)
        assertNotNull(BookCoverCache(library).load(linked))
        BookOpener.open(context, library.uriOf(linked), linked.displayName).use { book ->
            assertEquals(2, book.chapterCount)
            assertNotNull(book.readResource("embed:1"))
        }
        assertEquals(3, opens)
        assertTrue(library.directory().listFiles()!!.isEmpty())
        assertEquals(
            library.uriOf(book),
            BookShare.intent(context, library, listOf(book)).clipData!!.getItemAt(0).uri,
        )
        source.copyTo(File(library.directory(), book.displayName))
        library.refreshLocal()
        library.remove(book)
        volumes--
        assertEquals(0, library.scanFolder(folder))
        assertEquals(501, library.booksIn(folder.id).size)
        library.removeFolder(folder, keepPermission = true)
        assertEquals(book.displayName, library.books().single().displayName)
        assertTrue(source.isFile)
    }

    @Test
    fun folderPdfsFollowEachShelfCoverStyle() {
        context.getSharedPreferences("book_library", Context.MODE_PRIVATE).edit {
            putString(
                "folders",
                """[{"id":"first","treeUri":"content://test/tree/first","name":"Series"}]""",
            )
        }
        val file = volume("first", 360)
        runBlocking { library.import(Uri.fromFile(file), "Comic.pdf", "first") }
        val style = mutableStateOf(CoverStyle.FIT)
        showFolderShelf(reduced = true, covers = true) { style.value }
        compose.waitUntil(6000) {
            compose.onAllNodesWithText("Series").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Series").performClick()
        for (mode in listOf(CoverStyle.FIT, CoverStyle.LARGE, CoverStyle.TRIM)) {
            compose.runOnIdle { style.value = mode }
            compose.waitUntil(6000) {
                compose.onAllNodesWithContentDescription("Comic").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Comic").assertDoesNotExist()
        }
        compose.runOnIdle { style.value = CoverStyle.CAPTION }
        compose.onNodeWithText("Comic").assertIsDisplayed()
    }

    @Test
    fun pdfUsesReaderControlsAndRestoresCurrentPage() {
        val uri = Uri.fromFile(volume("reader", 360, 5)).toString()
        val settings = AppSettings()
        val prefs =
            mutableStateOf(
                ReaderSettings(
                    false,
                    "system",
                    ReadingTheme.CREAM,
                    ReaderMode.PAGED,
                    100,
                    17,
                    16,
                    true,
                )
            )
        val open = mutableStateOf(true)
        var pageLabel: (Int) -> String = { "" }
        var layout = ""
        var vertical = ""
        var horizontal = ""
        var font = ""
        compose.setContent {
            CompositionLocalProvider(LocalMochiReduceMotion provides true) {
                MDEditorTheme(settings) {
                    val s = LocalAppStrings.current
                    pageLabel = s.pdfPage
                    layout = s.readerLayout
                    font = s.font
                    vertical = s.readerModeScrollVertical
                    horizontal = s.readerModeScrollHorizontal
                    if (open.value)
                        PdfViewerScreen(
                            uri,
                            {},
                            prefs.value,
                            settings.language,
                            { prefs.value = it(prefs.value) },
                        )
                }
            }
        }
        fun waitForPage(n: Int) {
            compose.waitUntil(10000) {
                compose
                    .onAllNodesWithContentDescription(pageLabel(n))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            compose.onNodeWithContentDescription(pageLabel(n)).assertIsDisplayed()
        }
        waitForPage(1)
        compose.onRoot().performTouchInput { click(Offset(width * 0.86f, center.y)) }
        waitForPage(2)
        compose.runOnIdle { prefs.value = prefs.value.copy(pdfRightToLeft = true) }
        compose.onRoot().performTouchInput { click(Offset(width * 0.14f, center.y)) }
        waitForPage(3)
        compose.runOnIdle { open.value = false }
        compose.waitForIdle()
        assertEquals(2, ReadingProgressStore(app).load("pdf/$uri")?.chapter)
        compose.runOnIdle { open.value = true }
        waitForPage(3)
        compose.onRoot().performTouchInput { click(center) }
        compose.onNodeWithText(font).assertDoesNotExist()
        compose.onNodeWithContentDescription(layout).performClick()
        compose.waitUntil(5000) {
            compose.onAllNodesWithText(vertical).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(vertical).performClick()
        compose.runOnIdle { assertEquals(ReaderMode.SCROLL_VERTICAL, prefs.value.mode) }
        compose.onNodeWithText(horizontal).performClick()
        compose.runOnIdle { assertEquals(ReaderMode.SCROLL_HORIZONTAL, prefs.value.mode) }
        compose.runOnIdle { open.value = false }
        compose.waitForIdle()
        ReadingProgressStore(app).clear("pdf/$uri")
    }

    @Test
    fun verticalScrollRestoresShortLastPageAtTop() {
        val uri = Uri.fromFile(volume("end", 255, 4)).toString()
        val store = ReadingProgressStore(app)
        store.save("pdf/$uri", ReadingProgress(3, null, 0f))
        val settings = AppSettings()
        val prefs =
            ReaderSettings(
                false,
                "system",
                ReadingTheme.CREAM,
                ReaderMode.SCROLL_VERTICAL,
                100,
                17,
                16,
                true,
            )
        val open = mutableStateOf(true)
        var lastPage = ""
        var previousPage = ""
        compose.setContent {
            CompositionLocalProvider(LocalMochiReduceMotion provides true) {
                MDEditorTheme(settings) {
                    lastPage = LocalAppStrings.current.pdfPage(4)
                    previousPage = LocalAppStrings.current.pdfPage(3)
                    if (open.value) PdfViewerScreen(uri, {}, prefs, settings.language, {})
                }
            }
        }
        compose.waitUntil(10000) {
            compose.onAllNodesWithContentDescription(lastPage).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(previousPage).assertDoesNotExist()
        compose.onRoot().performTouchInput { click(center) }
        compose.onNodeWithText(lastPage).assertIsDisplayed()
        compose.runOnIdle { open.value = false }
        compose.waitForIdle()
        assertEquals(3, store.load("pdf/$uri")?.chapter)
        store.clear("pdf/$uri")
    }
}
