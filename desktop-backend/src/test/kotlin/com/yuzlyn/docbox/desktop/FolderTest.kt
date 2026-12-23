package com.yuzlyn.docbox.desktop

import com.yuzlyn.docbox.desktop.config.AppConfig
import com.yuzlyn.docbox.desktop.config.DatabaseConfig
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FolderTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun switchingFoldersKeepsSeparateIndexesForSameFileName() {
        val data = temp.newFolder("data").toPath()
        val first = temp.newFolder("first").toPath()
        val second = temp.newFolder("書房").toPath()
        Files.writeString(second.resolve("note.md"), "other")
        Files.writeString(first.resolve("note.md"), "original")
        fun config() = AppConfig("localhost", 0, data, first, DatabaseConfig.embedded(data))
        for ((target, expected) in
            listOf(second to "original", first to "other", first to "original")) {
            val current = config()
            DocBoxApp(current).use { app ->
                app.bootstrap()
                current.selectNotesDir(target)
                assertEquals(expected, app.scanNotes().single().content)
            }
        }
        assertEquals("other", Files.readString(second.resolve("note.md")))
    }
}
