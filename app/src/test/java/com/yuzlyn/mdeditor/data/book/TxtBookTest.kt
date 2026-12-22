package com.yuzlyn.mdeditor.data.book

import com.yuzlyn.mdeditor.data.importer.DocumentTarget
import com.yuzlyn.mdeditor.data.importer.ImportFormat
import com.yuzlyn.mdeditor.data.importer.documentTarget
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class TxtBookTest {
    @Test
    fun nativeTargets() {
        fun open(name: String?, mime: String, path: String? = null) =
            documentTarget(name, path, mime) { error("不應重讀檔案") }
        assertEquals(DocumentTarget.Book("小說.TXT"), open("小說.TXT", "application/octet-stream"))
        assertEquals(DocumentTarget.Book("小說.txt"), open("小說", "text/plain; charset=utf-8"))
        assertEquals(DocumentTarget.Book("a.txt"), open(null, "*/*", "primary:Download/a.txt"))
        assertEquals(DocumentTarget.Note, open("a.md", "text/plain"))
        assertEquals(DocumentTarget.Word, open(null, ImportFormat.DOCX.mimeTypes.first()))
        assertEquals(DocumentTarget.Pdf, open("a.PDF", "text/plain"))
        assertEquals(
            DocumentTarget.Pdf,
            documentTarget(null, null, null) { "%PDF-1.5".toByteArray() },
        )
        assertTrue("text/plain" in BookFormat.pickerMimeTypes)
    }

    @Test
    fun plainTextIsEscaped() = runBlocking {
        val file = File.createTempFile("safe", ".txt")
        try {
            file.writeText("\uFEFF第一章\r\n<script>a&b</script>\n第二章\n正文")
            val book = TxtBook.open(file, "書.txt")
            assertEquals(listOf("第一章", "第二章"), book.toc.map { it.title })
            assertTrue(book.readChapter(0).html.contains("&lt;script&gt;a&amp;b&lt;/script&gt;"))
            assertThrows(BookException::class.java) { runBlocking { book.readChapter(-1) } }
            file.writeText("")
            assertThrows(BookException::class.java) { TxtBook.open(file, file.name) }
            Unit
        } finally {
            file.delete()
        }
    }

    @Test
    fun boundedChaptersKeepEveryCharacter() = runBlocking {
        val file = File.createTempFile("long", ".txt")
        try {
            for (encoding in listOf("UTF-8", "GB18030", "UTF-16LE", "UTF-16BE")) {
                val text = "第一章 開頭\n" + "一🌳測試".repeat(180000) + "\nChapter 2\n尾頁"
                val bom = if (encoding.startsWith("UTF-16")) "\uFEFF" else ""
                file.writeText(bom + text, charset(encoding))
                val book = TxtBook.open(file, file.name)
                assertTrue(book.chapterCount > 20)
                val result = buildString {
                    repeat(book.chapterCount) {
                        append(
                            book
                                .readChapter(it)
                                .html
                                .substringAfter('>')
                                .substringBeforeLast("</div>")
                        )
                    }
                }
                assertEquals(encoding, text, result)
            }
        } finally {
            file.delete()
        }
    }
}
