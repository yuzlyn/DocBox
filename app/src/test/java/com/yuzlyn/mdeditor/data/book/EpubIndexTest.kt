package com.yuzlyn.mdeditor.data.book

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EpubIndexTest {
    @get:Rule val folder = TemporaryFolder()

    private fun write(file: File, title: String, chapters: List<String>, root: String = "OPS") {
        ZipOutputStream(file.outputStream()).use { archive ->
            fun entry(path: String, text: String) {
                archive.putNextEntry(ZipEntry(path))
                archive.write(text.toByteArray())
                archive.closeEntry()
            }
            entry("META-INF/container.xml", """<rootfile full-path="$root/book.opf"/>""")
            entry(
                "$root/book.opf",
                """<package><metadata><dc:title>$title</dc:title></metadata>
                <manifest><item id="a" href="a.html"/><item id='b' href='b.html'/>
                <item id="nav" href="toc.ncx"/></manifest>
                <spine toc="nav"><itemref idref="a"/><itemref idref="b"/></spine></package>""",
            )
            val targets =
                chapters.joinToString("") { name ->
                    entry("$root/$name.html", "<p>$name</p>")
                    """<navPoint><navLabel><text>$name</text></navLabel><content src="$name.html#title"/></navPoint>"""
                }
            entry("$root/toc.ncx", "<ncx>$targets</ncx>")
        }
    }

    @Test
    fun cachedPackageUsesCurrentArchiveAndDirectory() = runBlocking {
        val file = folder.newFile("one.epub")
        write(file, "第一版", listOf("a", "b"))
        EpubBook.open(file).use { book ->
            assertEquals(2, book.chapterCount)
            assertEquals(listOf("a", "b"), book.toc.map { it.title })
        }
        write(file, "第一版", listOf("b"))
        EpubBook.open(file).use { book ->
            assertEquals(1, book.chapterCount)
            assertEquals("<p>b</p>", book.readChapter(0).html)
            assertEquals("title", book.toc.single().anchor)
        }
        write(file, "第一版", listOf("a"), "Other")
        EpubBook.open(file).use { assertEquals("<p>a</p>", it.readChapter(0).html) }
        write(file, "第二版", listOf("a"))
        EpubBook.open(file).use { assertEquals("第二版", it.metadata.title) }
    }
}
