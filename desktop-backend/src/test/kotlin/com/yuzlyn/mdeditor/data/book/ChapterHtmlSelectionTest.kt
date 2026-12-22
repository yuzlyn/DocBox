package com.yuzlyn.mdeditor.data.book

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读器页面的选取层有没有被真正产出。
 *
 * JS 的语法错误在 Kotlin 编译时看不出来，只有真的把 `<script>` 交给浏览器才会炸； 这个测试负责盯住“选取所需的 CSS 与函数都在”，并把样本写到 `build/tmp/`
 * 供 `node --check` 或真机排查（不留进版本库）。
 */
class ChapterHtmlSelectionTest {

    private class FakeBook : Book {
        override val metadata =
            BookMetadata(title = "Test", language = "fr", format = BookFormat.EPUB)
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
        val style =
            ReaderStyle(
                background = 0xFFFFFF,
                foreground = 0x1F1D1B,
                link = 0x2E6DA4,
                vertical = true,
                mode = ReaderMode.PAGED,
            )
        val html =
            ChapterHtml.build(
                book = book,
                content = ChapterContent("<p>Bonjour le monde.</p>", ""),
                style = style,
                chapter = 0,
                chapterCount = 2,
            )

        assertTrue("缺少選取覆蓋層", html.contains("#__sel"))
        assertTrue("缺少選取底色變數", html.contains("--rd-sel"))
        assertTrue("缺少長按選取函式", html.contains("function selBegin"))
        assertTrue("缺少全選入口", html.contains("selectAll: selSelectAll"))
        assertTrue("缺少選取文字入口", html.contains("selectionText: function"))
        // 长按要以词为单位：WebView 的 ICU 词界，而不是把汉字一路扩到标点。
        assertTrue("缺少 Intl.Segmenter 分詞", html.contains("Intl.Segmenter"))
        assertTrue("漢字不應再整段擴張", !html.contains("while (start > 0 && isHanChar"))
        // 高亮要一栏／一行一整块，圆角只留给整体头尾。
        assertTrue("缺少矩形合併", html.contains("function mergeSelectionRects"))
        // 直排的栏宽不能只信 --rd-lh：它拿不到 px 值时旧版会整段跳过校正，
        // 大字号标题的底色就溢出到隔壁栏（真机上表现成“高亮不在同一行”）。
        // 这段脚本必须能自己从文字矩形的中心推栏距。
        assertTrue("高亮應該自行推算欄寬", html.contains("var derived = 0"))
        assertTrue("缺少頭尾圓角樣式", html.contains("rd-start"))
        // 选取底色不能被书本主题的 `body div { background: transparent !important }` 盖掉。
        assertTrue("選取底色缺少 !important", html.contains("background: var(--rd-sel) !important"))
        // 头尾把手要能拖。
        assertTrue("缺少把手觸控區", html.contains("#__sel .__grip"))
        assertTrue("缺少拖把手邏輯", html.contains("function rangeBetween") && html.contains("selGrip"))

        val out = File("build/tmp/reader-preview.html")
        out.parentFile?.mkdirs()
        out.writeText(html)
    }
}
