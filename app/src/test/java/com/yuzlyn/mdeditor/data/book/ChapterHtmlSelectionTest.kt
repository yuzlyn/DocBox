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

        val out = File("build/tmp/reader-preview.html")
        out.parentFile?.mkdirs()
        out.writeText(html)
    }
}
