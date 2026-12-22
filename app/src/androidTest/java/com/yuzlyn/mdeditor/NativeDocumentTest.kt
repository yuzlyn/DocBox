package com.yuzlyn.mdeditor

import android.app.Application
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yuzlyn.mdeditor.data.book.BookLibrary
import com.yuzlyn.mdeditor.data.book.BookOpener
import com.yuzlyn.mdeditor.data.export.DocxBlock
import com.yuzlyn.mdeditor.data.export.DocxWriter
import com.yuzlyn.mdeditor.data.importer.EditableDocx
import com.yuzlyn.mdeditor.data.local.AppDatabase
import com.yuzlyn.mdeditor.data.local.NoteEntity
import com.yuzlyn.mdeditor.data.repository.NoteRepository
import com.yuzlyn.mdeditor.ui.screen.openPdf
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeDocumentTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun oversizedNoteAndDraftSurviveReopening() = runBlocking {
        val name = "cursor-test-${System.nanoTime()}"
        suspend fun withDb(block: suspend (AppDatabase) -> Unit) {
            val db = Room.databaseBuilder(app, AppDatabase::class.java, name).build()
            try {
                block(db)
            } finally {
                db.close()
            }
        }
        val text = "甲🍵書".repeat(410000)
        try {
            withDb { db ->
                db.noteDao()
                    .insert(NoteEntity("test", "舊筆記", "", text, "", 1, 1, sourceFormat = "txt"))
                NoteRepository(db).writeDraft("test", "草稿", text + "末")
            }
            withDb { db ->
                val repo = NoteRepository(db)
                assertEquals(text, repo.notes.first().single().content)
                assertEquals(text, repo.observeNote("test").first()?.content)
                assertEquals(text + "末", repo.getDraft("test")?.content)
                assertEquals(text + "末", repo.allDrafts().single().content)
                repo.applyScan(repo.notes.first())
                assertEquals(text + "末", repo.getNote("test")?.content)
            }
        } finally {
            app.deleteDatabase(name)
        }
    }

    @Test
    fun txtOpensFromLibraryAfterSourceDisappears() = runBlocking {
        val file = File.createTempFile("book", ".TXT", app.cacheDir)
        val library = BookLibrary(app)
        try {
            file.writeText("第一章 開始\n" + "中文".repeat(420000) + "\n第二章 完\n尾頁")
            val entry = library.import(Uri.fromFile(file), file.name)
            file.delete()
            val reopened = BookLibrary(app).books().single { it.id == entry.id }
            BookOpener.open(app, library.uriOf(reopened), reopened.displayName).use { book ->
                assertTrue(book.chapterCount > 2)
                assertEquals("第一章 開始", book.readChapter(0).html.substringAfter('>').take(6))
                assertEquals(listOf("第一章 開始", "第二章 完"), book.toc.map { it.title })
                assertEquals(
                    "尾頁",
                    book
                        .readChapter(book.chapterCount - 1)
                        .html
                        .substringBeforeLast("</div>")
                        .takeLast(2),
                )
                assertTrue(book.readChapter(book.toc.last().chapter).html.contains("尾頁"))
            }
        } finally {
            file.delete()
            library.books().find { it.displayName == file.name }?.let(library::remove)
        }
    }

    @Test
    fun pdfFromPipe() = runBlocking {
        val (read, write) = ParcelFileDescriptor.createPipe()
        launch(Dispatchers.IO) {
            ParcelFileDescriptor.AutoCloseOutputStream(write).use { out ->
                val pdf = PdfDocument()
                try {
                    pdf.finishPage(
                        pdf.startPage(PdfDocument.PageInfo.Builder(210, 297, 1).create())
                    )
                    pdf.writeTo(out)
                } finally {
                    pdf.close()
                }
            }
        }
        openPdf(read, app.cacheDir).use { renderer ->
            assertEquals(1, renderer.pageCount)
            renderer.openPage(0).use { assertEquals(297, it.height) }
        }
    }

    @Test
    fun wordRoundTrip() {
        val file = File.createTempFile("source", ".docx", app.cacheDir)
        val copy = File.createTempFile("copy", ".docx", app.cacheDir)
        try {
            file.writeBytes(DocxWriter.build(listOf(DocxBlock("第一段"), DocxBlock("保留"))))
            val doc = EditableDocx(file)
            doc.save(mapOf(0 to "新內容 & <文字>\n第二行"), copy.outputStream())
            assertEquals(listOf("新內容 & <文字>\n第二行", "保留"), EditableDocx(copy).paragraphs)
            assertEquals("第一段", EditableDocx(file).paragraphs.first())
        } finally {
            file.delete()
            copy.delete()
        }
    }
}
