package com.yuzlyn.mdeditor.data.book

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 閱讀器頁面的選取層有沒有被真正產出。
 *
 * JS 的語法錯誤在 Kotlin 編譯時看不出來，只有真的把 `<script>` 交給瀏覽器才會炸；
 * 這個測試負責盯住「選取所需的 CSS 與函式都在」，並把樣本寫到 `build/tmp/`
 * 供 `node --check` 或真機排查（不留進版本庫）。
 */
class ChapterHtmlSelectionTest {

    private class FakeBook : Book {
        override val metadata = BookMetadata(
            title = "Test",
            language = "fr",
            format = BookFormat.EPUB
        )
        override val chapterCount = 2
        override val toc = emptyList<TocEntry>()
        override val readingDirection = "ltr"

        override suspend fun readChapter(index: Int) =
            ChapterContent("<p>Bonjour le monde. 明月幾時有，把酒問青天。</p>", "")

        override fun resolveHref(basePath: String, href: String): String? = null
        override fun chapterOfResource(key: String): Int? = null
        override suspend fun readResource(key: String): BookResource? = null
        override suspend fun cover(): ByteArray? = null
        override fun close() = Unit
    }

    @Test
    fun `selection css and script are present in the built page`() {
        val book = FakeBook()
        val style = ReaderStyle(
            background = 0xFFFFFF,
            foreground = 0x1F1D1B,
            link = 0x2E6DA4,
            vertical = true,
            mode = ReaderMode.PAGED
        )
        val html = ChapterHtml.build(
            book = book,
            content = ChapterContent("<p>Bonjour le monde.</p>", ""),
            style = style,
            chapter = 0,
            chapterCount = 2
        )

        assertTrue("缺少選取覆蓋層", html.contains("#__sel"))
        assertTrue("缺少選取底色變數", html.contains("--rd-sel"))
        assertTrue("缺少長按選取函式", html.contains("function selBegin"))
        assertTrue("缺少全選入口", html.contains("selectAll: selSelectAll"))
        assertTrue("缺少選取文字入口", html.contains("selectionText: function"))
        // 長按要以詞為單位：WebView 的 ICU 詞界，而不是把漢字一路擴到標點。
        assertTrue("缺少 Intl.Segmenter 分詞", html.contains("Intl.Segmenter"))
        assertTrue("漢字不應再整段擴張", !html.contains("while (start > 0 && isHanChar"))
        // 高亮要一欄／一行一整塊，圓角只留給整體頭尾。
        assertTrue("缺少矩形合併", html.contains("function mergeSelectionRects"))
        // 直排的欄寬不能只信 --rd-lh：它拿不到 px 值時舊版會整段跳過校正，
        // 大字号標題的底色就溢出到隔壁欄（真機上表現成「高亮不在同一行」）。
        // 這段腳本必須能自己從文字矩形的中心推欄距。
        assertTrue("高亮應該自行推算欄寬", html.contains("var derived = 0"))
        assertTrue("缺少頭尾圓角樣式", html.contains("rd-start"))
        // 選取底色不能被書本主題的 `body div { background: transparent !important }` 蓋掉。
        assertTrue("選取底色缺少 !important", html.contains("background: var(--rd-sel) !important"))
        // 頭尾把手要能拖。
        assertTrue("缺少把手觸控區", html.contains("#__sel .__grip"))
        assertTrue("缺少拖把手邏輯", html.contains("function rangeBetween") && html.contains("selGrip"))

        val out = File("build/tmp/reader-preview.html")
        out.parentFile?.mkdirs()
        out.writeText(html)
    }
}
