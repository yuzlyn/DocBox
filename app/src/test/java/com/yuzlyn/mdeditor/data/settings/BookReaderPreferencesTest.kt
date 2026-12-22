package com.yuzlyn.mdeditor.data.settings

import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.PreferencesSerializer
import com.yuzlyn.mdeditor.data.book.ReaderMode
import com.yuzlyn.mdeditor.data.book.ReadingTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BookReaderPreferencesTest {
    @get:Rule val directory = TemporaryFolder()
    private val a = "file:///books/同名.epub"
    private val b = "docbox-source://book/other"

    private suspend fun withStore(test: suspend AppSettingsPreferences.() -> Unit) {
        val job = SupervisorJob()
        // Windows 的 File.renameTo 無法取代既有檔案，使用 AndroidX 提供的 Okio 後端。
        val store =
            PreferenceDataStoreFactory.create(
                storage =
                    OkioStorage(FileSystem.SYSTEM, PreferencesSerializer) {
                        directory.root.toOkioPath() / "reader.preferences_pb"
                    },
                scope = CoroutineScope(Dispatchers.IO + job),
            )
        try {
            AppSettingsPreferences.fromStore(store).test()
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun bothLayoutsAndBooksSurviveReopeningTheStore() = runBlocking {
        val horizontal =
            ReaderSettings(
                false,
                "a.ttf",
                ReadingTheme.CREAM,
                ReaderMode.SCROLL_VERTICAL,
                120,
                18,
                28,
                false,
            )
        val vertical =
            ReaderSettings(true, "v.ttf", ReadingTheme.NIGHT, ReaderMode.PAGED, 90, 15, 16, true)
        withStore {
            val original = settings.first()
            val other = readerSettings(b).first()
            updateReaderSettings(a) { horizontal }
            updateReaderSettings(a) { it.copy(vertical = true) }
            assertEquals(
                other.copy(vertical = true, mode = ReaderMode.SCROLL_HORIZONTAL),
                readerSettings(a).first(),
            )
            updateReaderSettings(a) { vertical }
            assertEquals(original, settings.first())
            assertEquals(other, readerSettings(b).first())
            updateReaderSettings(b) { it.copy(vertical = true) }
            updateReaderSettings(b) { it.copy(margin = 32, font = "b.ttf") }
        }
        withStore {
            assertEquals(vertical, readerSettings(a).first())
            updateReaderSettings(a) { it.copy(vertical = false) }
            assertEquals(horizontal, readerSettings(a).first())
            updateReaderSettings(a) { it.copy(vertical = true) }
            assertEquals(vertical, readerSettings(a).first())
            assertEquals("b.ttf", readerSettings(b).first().font)
            assertEquals(32, readerSettings(b).first().margin)
            assertEquals(AppSettings(), settings.first())
        }
    }

    @Test
    fun legacyDefaultsDoNotOverwriteBookOverrides() = runBlocking {
        withStore {
            update {
                it.copy(
                    readerVertical = true,
                    readerMode = "scroll",
                    readerFont = "old.ttf",
                    readerMargin = 24,
                )
            }
            val legacy = readerSettings(a).first()
            assertTrue(legacy.vertical)
            assertEquals(ReaderMode.SCROLL_HORIZONTAL, legacy.mode)
            assertEquals(24, legacy.margin)
            updateReaderSettings(a) { it.copy(vertical = false) }
            assertEquals(ReaderMode.PAGED, readerSettings(a).first().mode)
            updateReaderSettings(a) { it.copy(font = "system", margin = 12) }
            update { it.copy(readerFont = "new.ttf", noteFont = "note.ttf") }
            assertFalse(readerSettings(a).first().vertical)
            assertEquals("system", readerSettings(a).first().font)
            assertEquals(legacy.copy(font = "new.ttf"), readerSettings(b).first())
            updateReaderSettings(a) { it.copy(vertical = true) }
            assertEquals(legacy.copy(font = "new.ttf"), readerSettings(a).first())
        }
    }

    @Test
    fun deletingFontOnlyClearsMatchingOverrides() = runBlocking {
        withStore {
            update { it.copy(noteFont = "remove.ttf", readerFont = "default.ttf") }
            updateReaderSettings(a) { it.copy(font = "remove.ttf", margin = 32) }
            updateReaderSettings(a) { it.copy(vertical = true) }
            updateReaderSettings(a) { it.copy(font = "keep.ttf") }
            updateReaderSettings(b) { it.copy(vertical = true) }
            updateReaderSettings(b) { it.copy(font = "remove.ttf") }
            forgetFont("remove.ttf")
            assertEquals("system", settings.first().noteFont)
            assertEquals("keep.ttf", readerSettings(a).first().font)
            assertEquals("default.ttf", readerSettings(b).first().font)
            updateReaderSettings(a) { it.copy(vertical = false) }
            assertEquals("default.ttf", readerSettings(a).first().font)
            assertEquals(32, readerSettings(a).first().margin)
        }
    }

    @Test
    fun noteAndLibraryLayoutAreIndependent() = runBlocking {
        withStore {
            update { it.copy(noteLayout = it.noteLayout.toggled()) }
            assertEquals(NoteLayout.LIST, settings.first().noteLayout)
            assertEquals(NoteLayout.MASONRY, settings.first().libraryLayout)
            update { it.copy(libraryLayout = it.libraryLayout.toggled()) }
            update { it.copy(noteLayout = NoteLayout.MASONRY) }
        }
        withStore {
            assertEquals(NoteLayout.LIST, settings.first().libraryLayout)
            assertEquals(NoteLayout.MASONRY, settings.first().noteLayout)
        }
    }

    @Test
    fun rapidEditsUseTheLatestValueAndStayInRange() = runBlocking {
        withStore {
            coroutineScope {
                repeat(5) {
                    launch { updateReaderSettings(a) { it.copy(textScale = it.textScale + 10) } }
                }
                launch { updateReaderSettings(a) { it.copy(margin = 99, lineHeightTenths = 1) } }
                launch { update { it.copy(verticalLayout = true) } }
            }
            val current = readerSettings(a).first()
            assertEquals(150, current.textScale)
            assertEquals(40, current.margin)
            assertEquals(13, current.lineHeightTenths)
            assertTrue(settings.first().verticalLayout)
            assertFalse(current.vertical)
            assertEquals(100, readerSettings(b).first().textScale)
        }
    }
}
