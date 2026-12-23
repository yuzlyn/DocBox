package com.yuzlyn.mdeditor.ui.component

import androidx.compose.ui.Modifier
import com.yuzlyn.mdeditor.ui.navigation.Author
import com.yuzlyn.mdeditor.ui.navigation.BookCoverSettings
import com.yuzlyn.mdeditor.ui.navigation.BookSourceSettings
import com.yuzlyn.mdeditor.ui.navigation.CursorSettings
import com.yuzlyn.mdeditor.ui.navigation.DarkModeSettings
import com.yuzlyn.mdeditor.ui.navigation.Dictionaries
import com.yuzlyn.mdeditor.ui.navigation.FolderSettings
import com.yuzlyn.mdeditor.ui.navigation.FontSettings
import com.yuzlyn.mdeditor.ui.navigation.GlobalSearch
import com.yuzlyn.mdeditor.ui.navigation.Help
import com.yuzlyn.mdeditor.ui.navigation.Home
import com.yuzlyn.mdeditor.ui.navigation.LanguageSettings
import com.yuzlyn.mdeditor.ui.navigation.LayoutSettings
import com.yuzlyn.mdeditor.ui.navigation.LibraryFolder
import com.yuzlyn.mdeditor.ui.navigation.LibrarySearch
import com.yuzlyn.mdeditor.ui.navigation.NavKey
import com.yuzlyn.mdeditor.ui.navigation.NoteBackgroundSettings
import com.yuzlyn.mdeditor.ui.navigation.NoteEditor
import com.yuzlyn.mdeditor.ui.navigation.PdfViewer
import com.yuzlyn.mdeditor.ui.navigation.Profile
import com.yuzlyn.mdeditor.ui.navigation.Reader
import com.yuzlyn.mdeditor.ui.navigation.ReaderDefaults
import com.yuzlyn.mdeditor.ui.navigation.Search
import com.yuzlyn.mdeditor.ui.navigation.Settings
import com.yuzlyn.mdeditor.ui.navigation.StatsSettings
import com.yuzlyn.mdeditor.ui.navigation.Support
import com.yuzlyn.mdeditor.ui.navigation.ThemeSettings
import com.yuzlyn.mdeditor.ui.navigation.WordEditor
import java.net.URLDecoder
import java.net.URLEncoder
import ui.feice.mochi.navigation.mochiNavSource

/**
 * `NavKey` ⇄ Mochi route 字串的唯一转换点。
 *
 * Mochi 的导航器只认 `String` route（`push(route, from)` / `pop()`），而本专案 各个目的地都是带类型的 `NavKey`。没有这层，route
 * 字符串会散落在 20 几个入口上， 改一个目的地就要全仓搜一次——漂了也没人发现。
 *
 * 坚持**双向**（encode 与 decode 成对），且 decode 对未知 route 回 `null` 而不是猜： 宁可让那一跳什么都不显示（一眼看得出来），也不要默默渲染错页面。
 */
object MochiRoutes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val SEARCH = "search"
    const val GLOBAL_SEARCH = "global-search"
    const val LIBRARY_SEARCH = "library-search"
    const val PROFILE = "profile"
    const val THEME = "theme"
    const val FONT = "font"
    const val DICTIONARIES = "dictionaries"
    const val NOTE_BACKGROUND = "note-background"
    const val DARK_MODE = "dark-mode"
    const val LANGUAGE = "language"
    const val LAYOUT = "layout"
    const val CURSOR = "cursor"
    const val BOOK_COVERS = "book-covers"
    const val READER_DEFAULTS = "reader-defaults"
    const val FOLDERS = "folders"
    const val BOOK_SOURCES = "book-sources"
    const val HELP = "help"
    const val STATS_SETTINGS = "stats-settings"
    const val AUTHOR = "author"
    const val SUPPORT = "support"

    private const val LIBRARY_FOLDER_PREFIX = "library-folder/"
    private const val NOTE_PREFIX = "note/"
    private const val READER_PREFIX = "reader/"
    private const val WORD_PREFIX = "word/"
    private const val PDF_PREFIX = "pdf/"

    /** `NavKey` → route 字符串。 */
    fun encode(key: NavKey): String =
        when (key) {
            is Home -> HOME
            is Settings -> SETTINGS
            is Search -> SEARCH
            is GlobalSearch -> GLOBAL_SEARCH
            is LibrarySearch -> LIBRARY_SEARCH
            is LibraryFolder -> LIBRARY_FOLDER_PREFIX + enc(key.id)
            is Profile -> PROFILE
            is ThemeSettings -> THEME
            is FontSettings -> FONT
            is Dictionaries -> DICTIONARIES
            is NoteBackgroundSettings -> NOTE_BACKGROUND
            is DarkModeSettings -> DARK_MODE
            is LanguageSettings -> LANGUAGE
            is LayoutSettings -> LAYOUT
            is CursorSettings -> CURSOR
            is BookCoverSettings -> BOOK_COVERS
            is ReaderDefaults -> READER_DEFAULTS
            is FolderSettings -> FOLDERS
            is BookSourceSettings -> BOOK_SOURCES
            is Help -> HELP
            is StatsSettings -> STATS_SETTINGS
            is Author -> AUTHOR
            is Support -> SUPPORT
            is NoteEditor -> NOTE_PREFIX + enc(key.noteId)
            is Reader -> READER_PREFIX + encodeBook(key.uri, key.displayName)
            is WordEditor -> WORD_PREFIX + enc(key.uri)
            is PdfViewer -> PDF_PREFIX + encodeBook(key.uri, key.displayName)
        }

    /** route 字符串 → `NavKey`；认不出来就 `null`（不猜）。 */
    fun decode(route: String): NavKey? =
        when {
            route == HOME -> Home
            route == SETTINGS -> Settings
            route == SEARCH -> Search
            route == GLOBAL_SEARCH -> GlobalSearch
            route == LIBRARY_SEARCH -> LibrarySearch
            route == PROFILE -> Profile
            route == THEME -> ThemeSettings
            route == FONT -> FontSettings
            route == DICTIONARIES -> Dictionaries
            route == NOTE_BACKGROUND -> NoteBackgroundSettings
            route == DARK_MODE -> DarkModeSettings
            route == LANGUAGE -> LanguageSettings
            route == LAYOUT -> LayoutSettings
            route == CURSOR -> CursorSettings
            route == BOOK_COVERS -> BookCoverSettings
            route == READER_DEFAULTS -> ReaderDefaults
            route == FOLDERS -> FolderSettings
            route == BOOK_SOURCES -> BookSourceSettings
            route == HELP -> Help
            route == STATS_SETTINGS -> StatsSettings
            route == AUTHOR -> Author
            route == SUPPORT -> Support

            route.startsWith(LIBRARY_FOLDER_PREFIX) ->
                route
                    .removePrefix(LIBRARY_FOLDER_PREFIX)
                    .takeIf { it.isNotBlank() }
                    ?.let { LibraryFolder(dec(it)) }
            route.startsWith(NOTE_PREFIX) ->
                route.removePrefix(NOTE_PREFIX).let { NoteEditor(dec(it)) }

            route.startsWith(READER_PREFIX) ->
                decodeBook(route.removePrefix(READER_PREFIX), ::Reader)
            route.startsWith(WORD_PREFIX) -> WordEditor(dec(route.removePrefix(WORD_PREFIX)))
            route.startsWith(PDF_PREFIX) -> decodeBook(route.removePrefix(PDF_PREFIX), ::PdfViewer)

            else -> null
        }

    private fun encodeBook(uri: String, name: String?) =
        enc(uri) + (name?.let { "?name=" + enc(it) } ?: "")

    private fun decodeBook(rest: String, destination: (String, String?) -> NavKey): NavKey {
        val name = rest.substringAfter("?name=", "").takeIf { it.isNotEmpty() }?.let(::dec)
        return destination(dec(rest.substringBefore('?')), name)
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    // URLDecoder 会把 `+` 还原成空白；encode 出来的是 `%2B`，所以这里对称还原，
    // 不会把书名里真正的 `+` 弄丢。
    private fun dec(value: String): String = URLDecoder.decode(value, "UTF-8")
}

/** 把一颗可点区域标记成 Mochi 的「源元素」。 */
fun Modifier.noteSource(
    key: String,
    cornerRadius: androidx.compose.ui.unit.Dp,
    color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Transparent,
): Modifier = this.mochiNavSource(key = key, cornerRadius = cornerRadius, color = color)
