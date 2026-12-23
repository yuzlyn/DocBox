package com.yuzlyn.mdeditor.ui.component

import com.yuzlyn.mdeditor.ui.navigation.Author
import com.yuzlyn.mdeditor.ui.navigation.BookCoverSettings
import com.yuzlyn.mdeditor.ui.navigation.BookSourceSettings
import com.yuzlyn.mdeditor.ui.navigation.CursorSettings
import com.yuzlyn.mdeditor.ui.navigation.DarkModeSettings
import com.yuzlyn.mdeditor.ui.navigation.Dictionaries
import com.yuzlyn.mdeditor.ui.navigation.FolderSettings
import com.yuzlyn.mdeditor.ui.navigation.FontSettings
import com.yuzlyn.mdeditor.ui.navigation.GlobalSearch
import com.yuzlyn.mdeditor.ui.navigation.Help
import com.yuzlyn.mdeditor.ui.navigation.Home
import com.yuzlyn.mdeditor.ui.navigation.LanguageSettings
import com.yuzlyn.mdeditor.ui.navigation.LayoutSettings
import com.yuzlyn.mdeditor.ui.navigation.LibraryFolder
import com.yuzlyn.mdeditor.ui.navigation.LibrarySearch
import com.yuzlyn.mdeditor.ui.navigation.NavKey
import com.yuzlyn.mdeditor.ui.navigation.NoteBackgroundSettings
import com.yuzlyn.mdeditor.ui.navigation.NoteEditor
import com.yuzlyn.mdeditor.ui.navigation.PdfViewer
import com.yuzlyn.mdeditor.ui.navigation.Profile
import com.yuzlyn.mdeditor.ui.navigation.Reader
import com.yuzlyn.mdeditor.ui.navigation.ReaderDefaults
import com.yuzlyn.mdeditor.ui.navigation.Search
import com.yuzlyn.mdeditor.ui.navigation.Settings
import com.yuzlyn.mdeditor.ui.navigation.StatsSettings
import com.yuzlyn.mdeditor.ui.navigation.Support
import com.yuzlyn.mdeditor.ui.navigation.ThemeSettings
import com.yuzlyn.mdeditor.ui.navigation.bookDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * `MochiRoutes` 的往返一致性。
 *
 * ## 為什麼這幾條值得測
 *
 * 全量換成 `MochiNavigator` 之後，route 字符串是**唯一的導航真相**： `encode` 寫進棧、`decode` 從棧裡讀回來。這兩支一旦對不上，
 * 表現是「點了目的地卻停在原地」或「回來時變成另一個頁面」—— 兩者在真機上都不會拋例外，只會安靜地錯，非常難查。
 *
 * 尤其 `Reader` / `PdfViewer` 帶著使用者檔案路徑（`content://` 或 `file://`， 含中文書名、空格、`%`、`?`、`#`），沒有 URL
 * 編碼就會被截斷。 這裡刻意用「難看的」字串把這件事釘住。
 */
class MochiRoutesTest {

    /** 所有無參數目的地，漏一個就會在 `encode` 的 `else` 分支炸掉。 */
    private val noArgKeys: List<NavKey> =
        listOf(
            Home,
            Settings,
            Search,
            LibrarySearch,
            GlobalSearch,
            Profile,
            ThemeSettings,
            FontSettings,
            Dictionaries,
            NoteBackgroundSettings,
            DarkModeSettings,
            LanguageSettings,
            LayoutSettings,
            CursorSettings,
            BookCoverSettings,
            ReaderDefaults,
            FolderSettings,
            BookSourceSettings,
            Help,
            StatsSettings,
            Author,
            Support,
        )

    @Test
    fun `每個無參數目的地往返一致`() {
        for (key in noArgKeys) {
            val route = MochiRoutes.encode(key)
            assertEquals("$key 的 route 解不回來", key, MochiRoutes.decode(route))
        }
    }

    @Test
    fun `無參數目的地的 route 互不重複`() {
        val routes = noArgKeys.map { MochiRoutes.encode(it) }
        assertEquals("有兩個目的地用了同一條 route", routes.size, routes.toSet().size)
    }

    @Test
    fun `書庫資料夾與管理設定有獨立路由`() {
        val folder = LibraryFolder("漫畫/1 + 2%")
        assertEquals(folder, MochiRoutes.decode(MochiRoutes.encode(folder)))
        assertNull(MochiRoutes.decode("library-folder/"))
    }

    @Test
    fun `筆記 id 往返一致`() {
        for (id in listOf("a", "note-123", "含中文的-id", "id with space")) {
            val key = NoteEditor(id)
            assertEquals(key, MochiRoutes.decode(MochiRoutes.encode(key)))
        }
    }

    @Test
    fun `讀者不帶書名也能往返`() {
        val key = Reader("content://com.android.providers.downloads/1", null)
        assertEquals(key, MochiRoutes.decode(MochiRoutes.encode(key)))
    }

    /** 書名是最容易出問題的一段：它接在 `?name=` 後面， 若沒有編碼，書名裡的 `?`、`&`、`#` 都會把後半段吃掉。 */
    @Test
    fun `讀者帶刁鑽書名也能往返`() {
        val uri = "content://media/external/file%3A1000000034"
        val names = listOf("萬有漢字《說文解字》部首解讀", "book & notes #1 ?really", "a+b=c 100%", "帶 空白 的 名字")
        for (name in names) {
            val key = Reader(uri, name)
            assertEquals("書名「$name」往返後變了", key, MochiRoutes.decode(MochiRoutes.encode(key)))
        }
    }

    @Test
    fun `PDF 路徑往返一致`() {
        val key = PdfViewer("file:///storage/emulated/0/Books/中文 書名.pdf")
        assertEquals(key, MochiRoutes.decode(MochiRoutes.encode(key)))
    }

    @Test
    fun `同名漫畫使用原始卷名開啟 PDF`() {
        val uri = "file:///books/01%20(2).PDF"
        val name = "第 01 卷 + 100% #.PDF"
        val linked = "content://books/tree/series/document/series%2F01.PDF"
        assertEquals(PdfViewer(linked, name), bookDestination(linked, name))
        val pdf = bookDestination(uri, name)
        assertEquals(PdfViewer(uri, name), pdf)
        assertEquals(pdf, MochiRoutes.decode(MochiRoutes.encode(pdf)))
        assertEquals(
            Reader("file:///books/a.epub", "a.epub"),
            bookDestination("file:///books/a.epub", "a.epub"),
        )
    }

    /** 認不出來必須回 `null`，不能猜成首頁——猜了就成了「點了沒反應」。 */
    @Test
    fun `未知 route 回 null`() {
        assertNull(MochiRoutes.decode(""))
        assertNull(MochiRoutes.decode("nope"))
        assertNull(MochiRoutes.decode("reader"))
    }

    /** 前綴相近的 route 不能被誤認：`note/` 與 `notex/` 不是同一件事。 */
    @Test
    fun `相似前綴不會誤判成別的目的地`() {
        val note = MochiRoutes.encode(NoteEditor("x"))
        assertEquals("note/x", note)
        // 少了斜線就不該被當成筆記。
        assertNull(MochiRoutes.decode("note"))
    }
}
