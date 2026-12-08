package com.yuzlyn.mdeditor.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavKey
import java.net.URLDecoder
import java.net.URLEncoder
import ui.feice.mochi.navigation.MochiNavDefaults
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.MochiNavigator
import ui.feice.mochi.navigation.MochiScreenCorners
import ui.feice.mochi.navigation.mochiNavSource
import ui.feice.mochi.navigation.rememberMochiNavigator
import com.yuzlyn.mdeditor.ui.navigation.Author
import com.yuzlyn.mdeditor.ui.navigation.DarkModeSettings
import com.yuzlyn.mdeditor.ui.navigation.Dictionaries
import com.yuzlyn.mdeditor.ui.navigation.FontSettings
import com.yuzlyn.mdeditor.ui.navigation.Help
import com.yuzlyn.mdeditor.ui.navigation.Home
import com.yuzlyn.mdeditor.ui.navigation.LanguageSettings
import com.yuzlyn.mdeditor.ui.navigation.LayoutSettings
import com.yuzlyn.mdeditor.ui.navigation.NoteBackgroundSettings
import com.yuzlyn.mdeditor.ui.navigation.NoteEditor
import com.yuzlyn.mdeditor.ui.navigation.PdfViewer
import com.yuzlyn.mdeditor.ui.navigation.Profile
import com.yuzlyn.mdeditor.ui.navigation.Reader
import com.yuzlyn.mdeditor.ui.navigation.Search
import com.yuzlyn.mdeditor.ui.navigation.Settings
import com.yuzlyn.mdeditor.ui.navigation.StatsSettings
import com.yuzlyn.mdeditor.ui.navigation.Support
import com.yuzlyn.mdeditor.ui.navigation.ThemeSettings

/**
 * `NavKey` ⇄ Mochi route 字串的唯一转换点。
 *
 * ## 为什么要这一层
 *
 * Mochi 的导航器只认 `String` route（`push(route, from)` / `pop()`），而本专案
 * 19 个目的地都是带类型的 `NavKey`。如果没有这层，route 字符串会散落在
 * 20 几个入口上，改一个目的地就要全仓搜一次——漂了也没人发现。
 *
 * 这里坚持**双向**（encode 与 decode 成对），并且 decode 对未知 route 返回 `null`
 * 而不是猜：宁可让那一跳什么都不显示（一眼就看得出来），也不要默默渲染错页面。
 *
 * ## route 的形式
 *
 * - 无参数：`"home"`、`"settings"`、`"help"`…
 * - 带参数：`"note/<id>"`、`"reader/<encoded uri>?name=<encoded name>"`
 *
 * 参数一律 URL-encode：笔记 id 是文件名派生的，Uri 里则一定有 `:`、`/`、`?`，
 * 直接拼接会在第一个 `?` 处被误解析成查询串。
 */
object MochiRoutes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val SEARCH = "search"
    const val PROFILE = "profile"
    const val THEME = "theme"
    const val FONT = "font"
    const val DICTIONARIES = "dictionaries"
    const val NOTE_BACKGROUND = "note-background"
    const val DARK_MODE = "dark-mode"
    const val LANGUAGE = "language"
    const val LAYOUT = "layout"
    const val HELP = "help"
    const val STATS_SETTINGS = "stats-settings"
    const val AUTHOR = "author"
    const val SUPPORT = "support"

    private const val NOTE_PREFIX = "note/"
    private const val READER_PREFIX = "reader/"
    private const val PDF_PREFIX = "pdf/"

    /** `NavKey` → route 字符串。 */
    fun encode(key: NavKey): String = when (key) {
        is Home -> HOME
        is Settings -> SETTINGS
        is Search -> SEARCH
        is Profile -> PROFILE
        is ThemeSettings -> THEME
        is FontSettings -> FONT
        is Dictionaries -> DICTIONARIES
        is NoteBackgroundSettings -> NOTE_BACKGROUND
        is DarkModeSettings -> DARK_MODE
        is LanguageSettings -> LANGUAGE
        is LayoutSettings -> LAYOUT
        is Help -> HELP
        is StatsSettings -> STATS_SETTINGS
        is Author -> AUTHOR
        is Support -> SUPPORT
        is NoteEditor -> NOTE_PREFIX + enc(key.noteId)
        is Reader -> READER_PREFIX + enc(key.uri) +
                (key.displayName?.let { "?name=" + enc(it) } ?: "")
        is PdfViewer -> PDF_PREFIX + enc(key.uri)
        // `NavKey` 是开放接口，编译器要求兜底。**刻意让它抛**而不是回退成某个默认页：
        // 新增目的地却没接 route 时，应该在第一次点它的时候就炸出来，
        // 而不是默默渲染成首页——后者在真机上表现为「点了没反应」，最难查。
        else -> error("MochiRoutes.encode 未覆盖的 NavKey: ${key::class.simpleName}")
    }

    /** route 字符串 → `NavKey`；认不出来就 `null`（不猜）。 */
    fun decode(route: String): NavKey? = when {
        route == HOME -> Home
        route == SETTINGS -> Settings
        route == SEARCH -> Search
        route == PROFILE -> Profile
        route == THEME -> ThemeSettings
        route == FONT -> FontSettings
        route == DICTIONARIES -> Dictionaries
        route == NOTE_BACKGROUND -> NoteBackgroundSettings
        route == DARK_MODE -> DarkModeSettings
        route == LANGUAGE -> LanguageSettings
        route == LAYOUT -> LayoutSettings
        route == HELP -> Help
        route == STATS_SETTINGS -> StatsSettings
        route == AUTHOR -> Author
        route == SUPPORT -> Support

        route.startsWith(NOTE_PREFIX) ->
            route.removePrefix(NOTE_PREFIX).let { NoteEditor(dec(it)) }

        route.startsWith(READER_PREFIX) ->
            route.removePrefix(READER_PREFIX).let { rest ->
                // `?name=` 是可选的那一段；`split` 限一次，book 名里的 `?` 不会被吃掉。
                val uriPart = rest.substringBefore('?')
                val namePart = rest.substringAfter('?', "").takeIf { it.isNotEmpty() }
                    ?.substringAfter("name=", "")
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { dec(it) }
                Reader(dec(uriPart), namePart)
            }

        route.startsWith(PDF_PREFIX) ->
            route.removePrefix(PDF_PREFIX).let { PdfViewer(dec(it)) }

        else -> null
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    // URLDecoder 会把 `+` 还原成空白；encode 出来的是 `%2B`，所以这里对称还原，
    // 不会把书名里真正的 `+` 弄丢。
    private fun dec(value: String): String = URLDecoder.decode(value, "UTF-8")
}

/** 建立并持有 Mochi 导航器；根页永远是主頁。 */
@Composable
fun rememberAppNavigator(): MochiNavigator = rememberMochiNavigator(MochiRoutes.HOME)

/**
 * 把一颗可点区域标记成 Mochi 的「源元素」。
 *
 * @param key 必须与 `push(route, from = key)` 传的来源一致；Mochi 靠它把
 *   「哪张卡」和「打开哪一页」配对，配错就会「点 A 卡、从 B 卡的位置放大」。
 * @param cornerRadius 卡片的圆角。形变时圆角要从卡片过渡到全屏，
 *   不给的话边角会在使用者眼前跳一下。
 */
fun Modifier.noteSource(
    key: String,
    cornerRadius: androidx.compose.ui.unit.Dp,
    color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Transparent
): Modifier = this.mochiNavSource(key = key, cornerRadius = cornerRadius, color = color)

/**
 * 全量宿主：19 个目的地全部由 Mochi 的导航器承载。
 *
 * ## 侧栏为什么也交给它
 *
 * 使用者选了「由 `MochiNavHost` 接管侧栏层级」。`MochiNavHost` 会遍历
 * `navigator.entries` 并在**同一次组合**里把所有 entry 叠起来（内部靠
 * `under` / `above` / `coverOf` 算层级与让位），所以：
 *
 * - `home` 那一层永远在（它是 root），侧栏挂在它上面；
 * - 上层页面盖过来时，`home` 不会卸载，侧栏的滚动位置、选中项都还在；
 * - 「沉浸页盖住含侧栏的整个窗口」不再需要额外的浮层——上层 entry 本来就
 *   盖住整窗，这是 `MochiNavHost` 的默认模型。
 *
 * 这正好替掉了原先「沉浸层浮层 + 右窗格固定宽度」那套手工拼的东西。
 *
 * @param content 收到 route 字符串，由呼叫端渲染对应页面。
 */
@Composable
fun AppNavHost(
    navigator: MochiNavigator,
    modifier: Modifier = Modifier,
    content: @Composable (route: String) -> Unit
) {
    MochiNavHost(
        navigator = navigator,
        modifier = modifier,
        // `MochiNavDefaults.spec()` 是全套弹簧参数（open/close/cancel/underScale/
        // backScale/sourceScrim/openMove…），取官方默认而不是自己拼一组：
        // 这套数字是配合源元素形变调过的，手调只会让「源放大」跟兄弟页不一致。
        spec = MochiNavDefaults.spec(),
        // 圆角取 0：本项目是 edge-to-edge 透明系统栏，页面自己吃 inset；
        // 给窗口加圆角会在刘海机与手势条上露出背景色。
        corners = MochiScreenCorners(0f, 0f, 0f, 0f),
        content = { route -> content(route) }
    )
}
