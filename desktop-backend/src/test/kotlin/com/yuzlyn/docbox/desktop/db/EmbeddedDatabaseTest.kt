package com.yuzlyn.docbox.desktop.db

import com.yuzlyn.docbox.desktop.config.DatabaseConfig
import com.yuzlyn.mdeditor.data.dictionary.DictionaryInfo
import com.yuzlyn.mdeditor.data.dictionary.DictionaryKind
import com.yuzlyn.mdeditor.data.local.NoteEntity
import com.yuzlyn.mdeditor.data.settings.CaretShape
import com.yuzlyn.mdeditor.data.settings.SeedColor
import com.yuzlyn.mdeditor.data.settings.ThemeMode
import com.yuzlyn.mdeditor.data.stats.StatKind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EmbeddedDatabaseTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun upgradesExistingSettingsAndKeepsCursorChoices() {
        val config = DatabaseConfig.embedded(folder.newFolder().toPath())
        Database(config).use { database ->
            database.migrate()
            SettingsStore(database).update { it.copy(themeMode = ThemeMode.MOCHA) }
            database.withConnection { connection ->
                connection.createStatement().use { statement ->
                    statement.execute("DELETE FROM schema_version WHERE version = 4")
                    for (column in
                        listOf(
                            "caret_shape",
                            "caret_blink",
                            "caret_duration",
                            "pdf_mode",
                            "pdf_margin",
                            "pdf_right_to_left",
                            "cover_style",
                        )) {
                        statement.execute("ALTER TABLE app_settings DROP COLUMN $column")
                    }
                }
            }
            database.migrate()
            val store = SettingsStore(database)
            val defaults = store.load()
            assertEquals(ThemeMode.MOCHA, defaults.themeMode)
            assertEquals(CaretShape.BAR, defaults.caretShape)
            assertEquals(true, defaults.caretBlink)
            assertEquals(90, defaults.caretDuration)
            assertEquals(20, defaults.pdfMargin)
            assertEquals(false, defaults.pdfRightToLeft)
            store.update {
                it.copy(
                    caretShape = CaretShape.FILLED,
                    caretBlink = false,
                    caretDuration = 0,
                    pdfMargin = 0,
                    pdfMode = "scroll-h",
                    pdfRightToLeft = true,
                    coverStyle = "hidden",
                )
            }
        }
        Database(config).use { database ->
            database.migrate()
            val loaded = SettingsStore(database).load()
            assertEquals(CaretShape.FILLED, loaded.caretShape)
            assertEquals(false, loaded.caretBlink)
            assertEquals(0, loaded.caretDuration)
            assertEquals(0, loaded.pdfMargin)
            assertEquals("scroll-h", loaded.pdfMode)
            assertEquals(true, loaded.pdfRightToLeft)
            assertEquals("hidden", loaded.coverStyle)
        }
    }

    @Test
    fun builtInDictionariesMayUseLocalizedNames() {
        Database(DatabaseConfig.embedded(folder.newFolder().toPath())).use { database ->
            database.migrate()
            val packs = DictionaryPackRepository(database)
            val info = DictionaryInfo("builtin", DictionaryKind.EN_EN, null, true, 2, 1024)
            repeat(2) { packs.sync(listOf(info)) }
            assertEquals(info, packs.list().single())
        }
    }

    @Test
    fun persistsNotesPreferencesAndStatsAcrossRestarts() {
        val config = DatabaseConfig.embedded(folder.newFolder("文書 匣子").toPath())
        val note = NoteEntity("test.md", "筆記", "test.md", "內容", "工作", 2, 1)
        Database(config).use { database ->
            database.migrate()
            val notes = NoteStore(database)
            notes.insert(note)
            notes.insert(note.copy(content = "更新"))
            SettingsStore(database).update {
                it.copy(themeMode = ThemeMode.MOCHA, seedColor = SeedColor.TEAL)
            }
            repeat(2) {
                StatsRepository(database)
                    .record(StatKind.OPEN, note.id, note.title, 1, "2026-12-18")
            }
        }
        Database(config).use { database ->
            database.migrate()
            assertEquals("更新", NoteStore(database).get(note.id)?.content)
            val settings = SettingsStore(database).load()
            assertEquals(ThemeMode.MOCHA, settings.themeMode)
            assertEquals(SeedColor.TEAL, settings.seedColor)
            assertEquals(
                2L,
                StatsRepository(database).rows("2026-12-18", "2026-12-18").single().value,
            )
        }
    }
}
