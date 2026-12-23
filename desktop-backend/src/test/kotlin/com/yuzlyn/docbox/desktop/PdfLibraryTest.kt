package com.yuzlyn.docbox.desktop

import com.yuzlyn.docbox.desktop.config.AppConfig
import com.yuzlyn.docbox.desktop.config.DatabaseConfig
import com.yuzlyn.docbox.desktop.http.ApiServer
import java.net.URI
import java.nio.file.Files
import javax.imageio.ImageIO
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PdfLibraryTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun pdfFoldersSurviveRestartAndKeepIndependentCopies() {
        val data = temp.newFolder("data").toPath()
        val config =
            AppConfig(
                "127.0.0.1",
                0,
                data,
                temp.newFolder("notes").toPath(),
                DatabaseConfig.embedded(data),
            )
        val first = temp.newFolder("漫畫甲").toPath()
        val second = temp.newFolder("漫畫乙").toPath()
        val name = "第1卷.PDF"
        DocBoxApp(config).use { app ->
            app.bootstrap()
            val library = app.bookLibrary
            val folder = library.addFolder(first)
            PDDocument().use { doc ->
                doc.addPage(PDPage())
                doc.save(first.resolve(name).toFile())
            }
            Files.writeString(first.resolve("bad.pdf"), "invalid")
            Files.copy(first.resolve(name), second.resolve(name))
            assertEquals(1, library.scanFolder(folder))
            assertEquals(0, library.scanFolder(folder))
            val other = library.addFolder(second)
            assertEquals(2, library.books().size)
            library.remove(library.booksIn(folder.id).single())
            assertEquals(0, library.scanFolder(folder))
            assertEquals(1, library.booksIn(other.id).size)
            Files.delete(second.resolve(name))
        }
        DocBoxApp(config).use { app ->
            app.bootstrap()
            val book = app.bookLibrary.books().single()
            val server = ApiServer(app, config)
            server.start()
            try {
                fun url(endpoint: String) =
                    URI("http://127.0.0.1:${server.port}/api/books/$endpoint?id=${book.id}").toURL()
                assertEquals(360, ImageIO.read(url("cover")).height)
                assertEquals("application/pdf", url("pdf").openConnection().contentType)
                assertArrayEquals(Files.readAllBytes(first.resolve(name)), url("pdf").readBytes())
                assertTrue(app.bookLibrary.books().single().lastOpenedAt > 0)
            } finally {
                server.stop()
            }
        }
    }
}
