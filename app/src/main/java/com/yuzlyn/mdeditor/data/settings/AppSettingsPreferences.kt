package com.yuzlyn.mdeditor.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.yuzlyn.mdeditor.data.book.ReaderMode
import com.yuzlyn.mdeditor.data.book.ReadingTheme
import com.yuzlyn.mdeditor.data.export.CardPosition
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.appSettingsStore by preferencesDataStore(name = "app_settings")

private object Keys {
    val LANGUAGE = stringPreferencesKey("language")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val SEED_COLOR = stringPreferencesKey("seed_color")
    val CAT_ACCENT = stringPreferencesKey("catppuccin_accent")
    val LAUNCHER_GLYPH = stringPreferencesKey("launcher_glyph")
    val DARK_MODE = stringPreferencesKey("dark_mode")
    val NOTE_LAYOUT = stringPreferencesKey("note_layout")
    val LIBRARY_LAYOUT = stringPreferencesKey("library_layout")
    val SHOW_BOOK_COVERS = booleanPreferencesKey("show_book_covers")
    val COVER_STYLE = stringPreferencesKey("cover_style")
    val NOTE_SORT = stringPreferencesKey("note_sort")
    val CARD_SHAPE = stringPreferencesKey("card_shape")
    val NOTE_FONT = stringPreferencesKey("note_font")
    val READER_FONT = stringPreferencesKey("reader_font")
    val NOTE_BACKGROUND = stringPreferencesKey("note_background")
    val NOTE_BACKGROUND_PRESET = stringPreferencesKey("note_background_preset")
    val NOTE_BACKGROUND_INK = stringPreferencesKey("note_background_ink")
    val VERTICAL_LAYOUT = booleanPreferencesKey("vertical_layout")
    val SHOW_LINE_NUMBERS = booleanPreferencesKey("show_line_numbers")
    val CARET_SHAPE = stringPreferencesKey("caret_shape")
    val CARET_BLINK = booleanPreferencesKey("caret_blink")
    val CARET_DURATION = intPreferencesKey("caret_duration")
    val WRITING_GUIDE = stringPreferencesKey("writing_guide")
    val READER_THEME = stringPreferencesKey("reader_theme")
    val READER_VERTICAL = booleanPreferencesKey("reader_vertical")
    val READER_TEXT_SCALE = intPreferencesKey("reader_text_scale")
    val READER_MODE = stringPreferencesKey("reader_mode")
    val READER_LINE_HEIGHT = intPreferencesKey("reader_line_height")
    val READER_MARGIN = intPreferencesKey("reader_margin")
    val PDF_MODE = stringPreferencesKey("pdf_mode")
    val PDF_MARGIN = intPreferencesKey("pdf_margin")
    val PDF_RIGHT_TO_LEFT = booleanPreferencesKey("pdf_right_to_left")
    val READER_CORNER_QUOTES = booleanPreferencesKey("reader_corner_quotes")
    val HOME_TARGET = stringPreferencesKey("home_target")
    val STATS_ENABLED = booleanPreferencesKey("stats_enabled")
    val STATS_TRACK_READING = booleanPreferencesKey("stats_track_reading")
    val STATS_TRACK_DOCUMENTS = booleanPreferencesKey("stats_track_documents")
    val STATS_SHOW_HEATMAP = booleanPreferencesKey("stats_show_heatmap")
    val STATS_SHOW_RANKING = booleanPreferencesKey("stats_show_ranking")
    val CARD_ENABLED = booleanPreferencesKey("card_enabled")
    val CARD_POSITION = stringPreferencesKey("card_position")
    val CARD_SHOW_AVATAR = booleanPreferencesKey("card_show_avatar")
    val CARD_SHOW_NICKNAME = booleanPreferencesKey("card_show_nickname")
    val CARD_SHOW_EMAIL = booleanPreferencesKey("card_show_email")
    val CARD_SHOW_GITHUB = booleanPreferencesKey("card_show_github")
}

class AppSettingsPreferences private constructor(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.appSettingsStore)

    companion object {
        internal fun fromStore(store: DataStore<Preferences>) = AppSettingsPreferences(store)

        /** 閱讀字級的可調範圍（百分比）。再小就讀不動，再大一行放不下兩個字。 */
        const val MIN_TEXT_SCALE = 70
        const val MAX_TEXT_SCALE = 200
        const val TEXT_SCALE_STEP = 10

        /** 行距倍數（十分之一）。1.4 太擠、2.1 一頁放不下幾行。 */
        const val MIN_LINE_HEIGHT_TENTHS = 13
        const val MAX_LINE_HEIGHT_TENTHS = 21
        const val LINE_HEIGHT_STEP = 1

        /** 頁邊留白範圍（dp）：12 已近滿版，36 適合單手捧讀。 */
        const val MIN_MARGIN = 12
        const val MAX_MARGIN = 40
        const val MARGIN_STEP = 4

        fun marginRange(pdf: Boolean) = (if (pdf) 0 else MIN_MARGIN)..MAX_MARGIN
    }

    private val data =
        store.data.catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }

    val settings: Flow<AppSettings> = data.map(::readSettings).distinctUntilChanged()

    internal fun readerSettings(uri: String, pdf: Boolean = false): Flow<ReaderSettings> {
        val book = BookReaderPreferences(uri, pdf)
        return data.map { book.read(it, readSettings(it)) }.distinctUntilChanged()
    }

    internal suspend fun updateReaderSettings(
        uri: String,
        pdf: Boolean = false,
        transform: (ReaderSettings) -> ReaderSettings,
    ) {
        val book = BookReaderPreferences(uri, pdf)
        store.edit { values ->
            val current = book.read(values, readSettings(values))
            book.write(values, current, transform(current))
        }
    }

    internal suspend fun forgetFont(fileName: String) {
        store.edit { values ->
            for (key in listOf(Keys.NOTE_FONT, Keys.READER_FONT)) {
                if (values[key] == fileName) values.remove(key)
            }
            BookReaderPreferences.forgetFont(values, fileName)
        }
    }

    private fun readSettings(preferences: Preferences): AppSettings {
        val noteLayout =
            NoteLayout.entries.find { it.name == preferences[Keys.NOTE_LAYOUT] }
                ?: NoteLayout.MASONRY
        val vertical = preferences[Keys.READER_VERTICAL] ?: false
        val mode = preferences[Keys.READER_MODE]?.takeIf(ReaderMode::isKnown) ?: ReaderMode.PAGED.id
        val margin = (preferences[Keys.READER_MARGIN] ?: 20).coerceIn(marginRange(false))
        // 舊版 PDF 沿用橫排的翻頁方式與留白。首次寫入後兩者獨立保存。
        val pdfMode = preferences[Keys.PDF_MODE] ?: if (vertical) ReaderMode.PAGED.id else mode
        return AppSettings(
            language = AppLanguage.fromTag(preferences[Keys.LANGUAGE]),
            themeMode =
                runCatching {
                        ThemeMode.valueOf(
                            preferences[Keys.THEME_MODE] ?: ThemeMode.CUSTOM_SEED.name
                        )
                    }
                    .getOrDefault(ThemeMode.CUSTOM_SEED),
            seedColor =
                runCatching {
                        SeedColor.valueOf(preferences[Keys.SEED_COLOR] ?: SeedColor.LOTUS.name)
                    }
                    .getOrDefault(SeedColor.LOTUS),
            catAccent =
                CatAccent.entries.find { it.name == preferences[Keys.CAT_ACCENT] }
                    ?: CatAccent.Blue,
            launcherGlyph = LauncherGlyph.fromId(preferences[Keys.LAUNCHER_GLYPH]),
            darkMode =
                runCatching {
                        DarkModeOption.valueOf(
                            preferences[Keys.DARK_MODE] ?: DarkModeOption.FOLLOW_SYSTEM.name
                        )
                    }
                    .getOrDefault(DarkModeOption.FOLLOW_SYSTEM),
            noteLayout = noteLayout,
            libraryLayout =
                NoteLayout.entries.find { it.name == preferences[Keys.LIBRARY_LAYOUT] }
                    ?: noteLayout,
            noteSort =
                runCatching {
                        NoteSort.valueOf(preferences[Keys.NOTE_SORT] ?: NoteSort.CUSTOM.name)
                    }
                    .getOrDefault(NoteSort.CUSTOM),
            cardShape =
                runCatching {
                        CardShape.valueOf(preferences[Keys.CARD_SHAPE] ?: CardShape.DEFAULT.name)
                    }
                    .getOrDefault(CardShape.DEFAULT),
            noteFont = preferences[Keys.NOTE_FONT] ?: "system",
            readerFont = preferences[Keys.READER_FONT] ?: "system",
            noteBackground = preferences[Keys.NOTE_BACKGROUND] ?: "",
            noteBackgroundPreset =
                NoteBackground.fromId(preferences[Keys.NOTE_BACKGROUND_PRESET]).id,
            noteBackgroundInk = NoteBackgroundInk.fromId(preferences[Keys.NOTE_BACKGROUND_INK]).id,
            verticalLayout = preferences[Keys.VERTICAL_LAYOUT] ?: false,
            showLineNumbers = preferences[Keys.SHOW_LINE_NUMBERS] ?: true,
            caret =
                CaretSettings(
                    shape =
                        CaretShape.entries.find { it.name == preferences[Keys.CARET_SHAPE] }
                            ?: CaretShape.BAR,
                    blink = preferences[Keys.CARET_BLINK] ?: true,
                    duration =
                        preferences[Keys.CARET_DURATION]?.takeIf { it in CaretSettings.durations }
                            ?: 90,
                ),
            showBookCovers = preferences[Keys.SHOW_BOOK_COVERS] ?: true,
            coverStyle =
                CoverStyle.entries.find { it.name == preferences[Keys.COVER_STYLE] }
                    ?: CoverStyle.FIT,
            writingGuide = WritingGuide.fromId(preferences[Keys.WRITING_GUIDE]).id,
            readerTheme = ReadingTheme.fromId(preferences[Keys.READER_THEME]).id,
            readerVertical = vertical,
            readerTextScale =
                (preferences[Keys.READER_TEXT_SCALE] ?: 100).coerceIn(
                    MIN_TEXT_SCALE,
                    MAX_TEXT_SCALE,
                ),
            readerMode = mode,
            readerLineHeightTenths =
                (preferences[Keys.READER_LINE_HEIGHT] ?: 17).coerceIn(
                    MIN_LINE_HEIGHT_TENTHS,
                    MAX_LINE_HEIGHT_TENTHS,
                ),
            readerMargin = margin,
            pdfMode =
                if (pdfMode == "scroll") ReaderMode.defaultFor(false)
                else ReaderMode.fromId(pdfMode),
            pdfMargin = (preferences[Keys.PDF_MARGIN] ?: margin).coerceIn(marginRange(true)),
            pdfRightToLeft = preferences[Keys.PDF_RIGHT_TO_LEFT] ?: false,
            // 沒存過就當開：這是閱讀器預設的引號排法，只有明確關掉的人才讀原文。
            readerCornerQuotes = preferences[Keys.READER_CORNER_QUOTES] ?: true,
            homeTarget = HomeTarget.fromId(preferences[Keys.HOME_TARGET]),
            statsEnabled = preferences[Keys.STATS_ENABLED] ?: true,
            statsTrackReading = preferences[Keys.STATS_TRACK_READING] ?: true,
            statsTrackDocuments = preferences[Keys.STATS_TRACK_DOCUMENTS] ?: true,
            statsShowHeatmap = preferences[Keys.STATS_SHOW_HEATMAP] ?: true,
            statsShowRanking = preferences[Keys.STATS_SHOW_RANKING] ?: true,
            cardEnabled = preferences[Keys.CARD_ENABLED] ?: true,
            cardPosition = CardPosition.fromId(preferences[Keys.CARD_POSITION]).id,
            cardShowAvatar = preferences[Keys.CARD_SHOW_AVATAR] ?: true,
            cardShowNickname = preferences[Keys.CARD_SHOW_NICKNAME] ?: true,
            cardShowEmail = preferences[Keys.CARD_SHOW_EMAIL] ?: true,
            cardShowGithub = preferences[Keys.CARD_SHOW_GITHUB] ?: true,
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { preferences ->
            val next = transform(readSettings(preferences))
            preferences[Keys.LANGUAGE] = next.language.tag
            preferences[Keys.THEME_MODE] = next.themeMode.name
            preferences[Keys.SEED_COLOR] = next.seedColor.name
            preferences[Keys.CAT_ACCENT] = next.catAccent.name
            preferences[Keys.LAUNCHER_GLYPH] = next.launcherGlyph.id
            preferences[Keys.DARK_MODE] = next.darkMode.name
            preferences[Keys.NOTE_LAYOUT] = next.noteLayout.name
            preferences[Keys.LIBRARY_LAYOUT] = next.libraryLayout.name
            preferences[Keys.SHOW_BOOK_COVERS] = next.showBookCovers
            preferences[Keys.COVER_STYLE] = next.coverStyle.name
            preferences[Keys.NOTE_SORT] = next.noteSort.name
            preferences[Keys.CARD_SHAPE] = next.cardShape.name
            preferences[Keys.NOTE_FONT] = next.noteFont
            preferences[Keys.READER_FONT] = next.readerFont
            preferences[Keys.NOTE_BACKGROUND] = next.noteBackground
            preferences[Keys.NOTE_BACKGROUND_PRESET] = next.noteBackgroundPreset
            preferences[Keys.NOTE_BACKGROUND_INK] = next.noteBackgroundInk
            preferences[Keys.VERTICAL_LAYOUT] = next.verticalLayout
            preferences[Keys.SHOW_LINE_NUMBERS] = next.showLineNumbers
            preferences[Keys.CARET_SHAPE] = next.caret.shape.name
            preferences[Keys.CARET_BLINK] = next.caret.blink
            preferences[Keys.CARET_DURATION] = next.caret.duration
            preferences[Keys.WRITING_GUIDE] = next.writingGuide
            preferences[Keys.READER_THEME] = next.readerTheme
            preferences[Keys.READER_VERTICAL] = next.readerVertical
            preferences[Keys.READER_TEXT_SCALE] =
                next.readerTextScale.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
            preferences[Keys.READER_MODE] = next.readerMode
            preferences[Keys.READER_LINE_HEIGHT] =
                next.readerLineHeightTenths.coerceIn(MIN_LINE_HEIGHT_TENTHS, MAX_LINE_HEIGHT_TENTHS)
            preferences[Keys.READER_MARGIN] = next.readerMargin.coerceIn(marginRange(false))
            preferences[Keys.PDF_MODE] = next.pdfMode.id
            preferences[Keys.PDF_MARGIN] = next.pdfMargin.coerceIn(marginRange(true))
            preferences[Keys.PDF_RIGHT_TO_LEFT] = next.pdfRightToLeft
            preferences[Keys.READER_CORNER_QUOTES] = next.readerCornerQuotes
            preferences[Keys.HOME_TARGET] = next.homeTarget.id
            preferences[Keys.STATS_ENABLED] = next.statsEnabled
            preferences[Keys.STATS_TRACK_READING] = next.statsTrackReading
            preferences[Keys.STATS_TRACK_DOCUMENTS] = next.statsTrackDocuments
            preferences[Keys.STATS_SHOW_HEATMAP] = next.statsShowHeatmap
            preferences[Keys.STATS_SHOW_RANKING] = next.statsShowRanking
            preferences[Keys.CARD_ENABLED] = next.cardEnabled
            preferences[Keys.CARD_POSITION] = next.cardPosition
            preferences[Keys.CARD_SHOW_AVATAR] = next.cardShowAvatar
            preferences[Keys.CARD_SHOW_NICKNAME] = next.cardShowNickname
            preferences[Keys.CARD_SHOW_EMAIL] = next.cardShowEmail
            preferences[Keys.CARD_SHOW_GITHUB] = next.cardShowGithub
        }
    }
}
