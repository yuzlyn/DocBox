package com.yuzlyn.mdeditor

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import com.yuzlyn.mdeditor.data.book.BookLibrary
import com.yuzlyn.mdeditor.data.book.ShelfBook
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences
import com.yuzlyn.mdeditor.data.settings.CoverStyle
import com.yuzlyn.mdeditor.ui.library.BookCoverCache
import com.yuzlyn.mdeditor.ui.library.trimCoverMargins
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BookCoverTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun trimRemovesOnlyUniformMargins() {
        val source = Bitmap.createBitmap(100, 120, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.WHITE)
        assertSame(source, trimCoverMargins(source))
        android.graphics.Canvas(source).drawRect(6f, 8f, 94f, 112f, android.graphics.Paint())
        val result = trimCoverMargins(source)
        assertEquals(88, result.width)
        assertEquals(104, result.height)
        assertEquals(Color.WHITE, source.getPixel(0, 0))
    }

    @Test
    fun coverIsCachedAcrossReadsButNotReimports() = runBlocking {
        val library = BookLibrary(context)
        val cache = BookCoverCache(library)
        val file = File.createTempFile("cover-test", ".epub", library.directory())
        try {
            instrumentation.context.assets.open("books/sample.epub").use { source ->
                file.outputStream().use { source.copyTo(it) }
            }
            val book = ShelfBook(file.name, file.name, file.name, 1L)
            val image = cache.load(book)
            assertNotNull(image)
            assertSame(image, cache.load(book.copy(lastOpenedAt = 2L)))
            file.writeText("invalid book")
            assertNull(cache.load(book.copy(addedAt = 3L)))
        } finally {
            file.delete()
        }
    }

    @Test
    fun coversDefaultOnAndStayOffAfterReload() = runBlocking {
        assertTrue(AppSettings().showBookCovers)
        val preferences = AppSettingsPreferences(context)
        assertEquals(CoverStyle.FIT, AppSettings().coverStyle)
        val original = preferences.settings.first()
        try {
            preferences.update { it.copy(showBookCovers = false, coverStyle = CoverStyle.TRIM) }
            assertFalse(AppSettingsPreferences(context).settings.first().showBookCovers)
            preferences.update { it.copy(showBookCovers = true) }
            assertEquals(
                CoverStyle.TRIM,
                AppSettingsPreferences(context).settings.first().coverStyle,
            )
        } finally {
            preferences.update {
                it.copy(showBookCovers = original.showBookCovers, coverStyle = original.coverStyle)
            }
        }
    }
}
