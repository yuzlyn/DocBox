package com.yuzlyn.docbox.desktop.db

import com.yuzlyn.mdeditor.data.book.ReaderMode
import com.yuzlyn.mdeditor.data.book.ReadingTheme
import com.yuzlyn.mdeditor.data.export.CardPosition
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.CardShape
import com.yuzlyn.mdeditor.data.settings.CaretShape
import com.yuzlyn.mdeditor.data.settings.DarkModeOption
import com.yuzlyn.mdeditor.data.settings.HomeTarget
import com.yuzlyn.mdeditor.data.settings.LauncherGlyph
import com.yuzlyn.mdeditor.data.settings.NoteBackground
import com.yuzlyn.mdeditor.data.settings.NoteBackgroundInk
import com.yuzlyn.mdeditor.data.settings.NoteLayout
import com.yuzlyn.mdeditor.data.settings.NoteSort
import com.yuzlyn.mdeditor.data.settings.SeedColor
import com.yuzlyn.mdeditor.data.settings.ThemeMode
import com.yuzlyn.mdeditor.data.settings.WritingGuide
import com.yuzlyn.mdeditor.data.settings.caretDurations

/**
 * `app_settings` 单行表。
 *
 * 与手机版 DataStore 的键一一对应；读取时的容错策略也照搬： 认不出的枚举值一律回落到默认值，绝不让一份写坏的设置把应用卡死。
 */
class SettingsStore(private val database: Database) {

    fun load(): AppSettings =
        database.withConnection { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery("SELECT * FROM app_settings WHERE id = 1").use { rs ->
                    require(rs.next()) { "app_settings 缺少 id=1 的行" }
                    AppSettings(
                        language = AppLanguage.fromTag(rs.getString("language")),
                        themeMode =
                            runCatching { ThemeMode.valueOf(rs.getString("theme_mode")) }
                                .getOrDefault(ThemeMode.CUSTOM_SEED),
                        seedColor =
                            runCatching { SeedColor.valueOf(rs.getString("seed_color")) }
                                .getOrDefault(SeedColor.LOTUS),
                        launcherGlyph = LauncherGlyph.fromId(rs.getString("launcher_glyph")),
                        darkMode =
                            runCatching { DarkModeOption.valueOf(rs.getString("dark_mode")) }
                                .getOrDefault(DarkModeOption.FOLLOW_SYSTEM),
                        noteLayout =
                            runCatching { NoteLayout.valueOf(rs.getString("note_layout")) }
                                .getOrDefault(NoteLayout.MASONRY),
                        noteSort =
                            runCatching { NoteSort.valueOf(rs.getString("note_sort")) }
                                .getOrDefault(NoteSort.CUSTOM),
                        cardShape =
                            runCatching { CardShape.valueOf(rs.getString("card_shape")) }
                                .getOrDefault(CardShape.DEFAULT),
                        noteFont = rs.getString("note_font"),
                        readerFont = rs.getString("reader_font"),
                        noteBackground = rs.getString("note_background"),
                        noteBackgroundPreset =
                            NoteBackground.fromId(rs.getString("note_background_preset")).id,
                        noteBackgroundInk =
                            NoteBackgroundInk.fromId(rs.getString("note_background_ink")).id,
                        verticalLayout = rs.getBoolean("vertical_layout"),
                        showLineNumbers = rs.getBoolean("show_line_numbers"),
                        caretShape =
                            CaretShape.entries.find { it.name == rs.getString("caret_shape") }
                                ?: CaretShape.BAR,
                        caretBlink = rs.getBoolean("caret_blink"),
                        caretDuration =
                            rs.getInt("caret_duration").takeIf { it in caretDurations } ?: 90,
                        writingGuide = WritingGuide.fromId(rs.getString("writing_guide")).id,
                        readerTheme = ReadingTheme.fromId(rs.getString("reader_theme")).id,
                        readerVertical = rs.getBoolean("reader_vertical"),
                        readerTextScale =
                            rs.getInt("reader_text_scale").coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE),
                        readerMode =
                            rs.getString("reader_mode")?.takeIf(ReaderMode::isKnown)
                                ?: ReaderMode.PAGED.id,
                        readerLineHeightTenths =
                            rs.getInt("reader_line_height")
                                .coerceIn(MIN_LINE_HEIGHT_TENTHS, MAX_LINE_HEIGHT_TENTHS),
                        pdfMode = rs.getString("pdf_mode"),
                        pdfMargin = rs.getInt("pdf_margin").coerceIn(0, MAX_MARGIN),
                        pdfRightToLeft = rs.getBoolean("pdf_right_to_left"),
                        coverStyle = rs.getString("cover_style"),
                        readerMargin = rs.getInt("reader_margin").coerceIn(MIN_MARGIN, MAX_MARGIN),
                        readerCornerQuotes = rs.getBoolean("reader_corner_quotes"),
                        homeTarget = HomeTarget.fromId(rs.getString("home_target")),
                        statsEnabled = rs.getBoolean("stats_enabled"),
                        statsTrackReading = rs.getBoolean("stats_track_reading"),
                        statsTrackDocuments = rs.getBoolean("stats_track_documents"),
                        statsShowHeatmap = rs.getBoolean("stats_show_heatmap"),
                        statsShowRanking = rs.getBoolean("stats_show_ranking"),
                        cardEnabled = rs.getBoolean("card_enabled"),
                        cardPosition = CardPosition.fromId(rs.getString("card_position")).id,
                        cardShowAvatar = rs.getBoolean("card_show_avatar"),
                        cardShowNickname = rs.getBoolean("card_show_nickname"),
                        cardShowEmail = rs.getBoolean("card_show_email"),
                        cardShowGithub = rs.getBoolean("card_show_github"),
                    )
                }
            }
        }

    fun update(transform: (AppSettings) -> AppSettings): AppSettings =
        database.transaction { connection ->
            val next = transform(load())
            connection.prepareStatement(UPDATE_SQL).use { ps ->
                ps.setString(1, next.language.tag)
                ps.setString(2, next.themeMode.name)
                ps.setString(3, next.seedColor.name)
                ps.setString(4, next.launcherGlyph.id)
                ps.setString(5, next.darkMode.name)
                ps.setString(6, next.noteLayout.name)
                ps.setString(7, next.noteSort.name)
                ps.setString(8, next.cardShape.name)
                ps.setString(9, next.noteFont)
                ps.setString(10, next.readerFont)
                ps.setString(11, next.noteBackground)
                ps.setString(12, next.noteBackgroundPreset)
                ps.setString(13, next.noteBackgroundInk)
                ps.setBoolean(14, next.verticalLayout)
                ps.setBoolean(15, next.showLineNumbers)
                ps.setString(16, next.writingGuide)
                ps.setString(17, next.readerTheme)
                ps.setBoolean(18, next.readerVertical)
                ps.setInt(19, next.readerTextScale.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE))
                ps.setString(20, next.readerMode)
                ps.setInt(
                    21,
                    next.readerLineHeightTenths.coerceIn(
                        MIN_LINE_HEIGHT_TENTHS,
                        MAX_LINE_HEIGHT_TENTHS,
                    ),
                )
                ps.setInt(22, next.readerMargin.coerceIn(MIN_MARGIN, MAX_MARGIN))
                ps.setBoolean(23, next.readerCornerQuotes)
                ps.setString(24, next.homeTarget.id)
                ps.setBoolean(25, next.statsEnabled)
                ps.setBoolean(26, next.statsTrackReading)
                ps.setBoolean(27, next.statsTrackDocuments)
                ps.setBoolean(28, next.statsShowHeatmap)
                ps.setBoolean(29, next.statsShowRanking)
                ps.setBoolean(30, next.cardEnabled)
                ps.setString(31, next.cardPosition)
                ps.setBoolean(32, next.cardShowAvatar)
                ps.setBoolean(33, next.cardShowNickname)
                ps.setBoolean(34, next.cardShowEmail)
                ps.setBoolean(35, next.cardShowGithub)
                ps.setString(36, next.caretShape.name)
                ps.setBoolean(37, next.caretBlink)
                ps.setInt(38, next.caretDuration)
                ps.setString(39, next.pdfMode)
                ps.setInt(40, next.pdfMargin.coerceIn(0, MAX_MARGIN))
                ps.setBoolean(41, next.pdfRightToLeft)
                ps.setString(42, next.coverStyle)
                ps.executeUpdate()
            }
            next
        }

    companion object {
        /** 阅读字级的可调范围（百分比）。 */
        const val MIN_TEXT_SCALE = 70
        const val MAX_TEXT_SCALE = 200
        const val TEXT_SCALE_STEP = 10

        /** 行距倍数（十分之一）。 */
        const val MIN_LINE_HEIGHT_TENTHS = 13
        const val MAX_LINE_HEIGHT_TENTHS = 21
        const val LINE_HEIGHT_STEP = 1

        /** 页边留白范围（dp）。 */
        const val MIN_MARGIN = 12
        const val MAX_MARGIN = 40
        const val MARGIN_STEP = 4

        private val UPDATE_SQL =
            """
                UPDATE app_settings SET
                    language = ?, theme_mode = ?, seed_color = ?, launcher_glyph = ?, dark_mode = ?,
                    note_layout = ?, note_sort = ?, card_shape = ?, note_font = ?, reader_font = ?,
                    note_background = ?, note_background_preset = ?, note_background_ink = ?,
                    vertical_layout = ?, show_line_numbers = ?, writing_guide = ?, reader_theme = ?,
                    reader_vertical = ?, reader_text_scale = ?, reader_mode = ?, reader_line_height = ?,
                    reader_margin = ?, reader_corner_quotes = ?, home_target = ?, stats_enabled = ?,
                    stats_track_reading = ?, stats_track_documents = ?, stats_show_heatmap = ?,
                    stats_show_ranking = ?, card_enabled = ?, card_position = ?, card_show_avatar = ?,
                    card_show_nickname = ?, card_show_email = ?, card_show_github = ?,
                    caret_shape = ?, caret_blink = ?, caret_duration = ?,
                    pdf_mode = ?, pdf_margin = ?, pdf_right_to_left = ?, cover_style = ?
                WHERE id = 1
            """
                .trimIndent()
    }
}
