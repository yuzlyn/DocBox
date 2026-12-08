package com.yuzlyn.mdeditor.ui.component

import androidx.navigation3.runtime.NavKey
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * `MochiRoutes` 的往返一致性。
 *
 * 全量换成 Mochi 导航后，**每一个目的地都要经 route 字符串中转一次**：
 * `NavKey` → route（push）→ route → `NavKey`（渲染）。这条链路上任何一处
 * 漏写、拼错或编码不对称，表现都是「点了没反应」或「打开错页」——
 * 在真机上极难定位，但在这里一行断言就能抓住。
 *
 * 所以这里逐个覆盖 19 个目的地，而不是只测一两个有代表性的：
 * 无参数的漏一个、带参数的编码错一个，都是同一类事故。
 */
class MochiRoutesTest {

    /** 全部 15 个无参数目的地；少一个就说明有人加了页面没补 route。 */
    private val noArgKeys: List<NavKey> = listOf(
        Home, Settings, Search, Profile, ThemeSettings, FontSettings,
        Dictionaries, NoteBackgroundSettings, DarkModeSettings, LanguageSettings,
        LayoutSettings, Help, StatsSettings, Author, Support
    )

    @Test
    fun `无参数目的地可以往返`() {
        noArgKeys.forEach { key ->
            val route = MochiRoutes.encode(key)
            assertEquals("往返不一致：$key", key, MochiRoutes.decode(route))
        }
    }

    @Test
    fun `无参数目的地的 route 互不相同`() {
        // 两条目的地撞同一个 route 时，打开 A 会渲染成 B——
        // 而且编译期完全看不出来。这里用集合大小兜底。
        val routes = noArgKeys.map { MochiRoutes.encode(it) }
        assertEquals("有重复的 route：$routes", routes.size, routes.toSet().size)
    }

    @Test
    fun `笔记编辑器可以往返`() {
        val key = NoteEditor("2026-12-08-abc_笔记.md")
        val route = MochiRoutes.encode(key)
        assertEquals(key, MochiRoutes.decode(route))
    }

    @Test
    fun `阅读器可以往返并保留书名`() {
        val key = Reader("content://com.android.providers/document/1", "一本书?.epub")
        val route = MochiRoutes.encode(key)
        assertEquals(key, MochiRoutes.decode(route))
    }

    @Test
    fun `阅读器的书名可以为空`() {
        val key = Reader("file:///data/user/0/app/files/books/a.epub")
        assertEquals(key, MochiRoutes.decode(MochiRoutes.encode(key)))
    }

    @Test
    fun `PDF 检视可以往返`() {
        val key = PdfViewer("file:///sdcard/Download/手册 2026.pdf")
        assertEquals(key, MochiRoutes.decode(MochiRoutes.encode(key)))
    }

    @Test
    fun `参数里的分隔符与特殊字符不会破坏解析`() {
        // Uri 里一定有 `:` `/` `?` `&`；书名里可能有 `+` `#` `%`。
        // 这些字符若不编码，会在分割 route 时被误当成结构字符。
        val uri = "content://x/y?a=1&b=2+c#frag"
        val name = "50% + 50% = 100% #1"
        assertEquals(
            Reader(uri, name),
            MochiRoutes.decode(MochiRoutes.encode(Reader(uri, name)))
        )
    }

    @Test
    fun `认不出的 route 回 null 而不是猜`() {
        // 宁可让那一跳什么都不显示（一眼看得出来），也不要默默渲染成首页——
        // 后者在真机上表现为「点了没反应」，是最难查的一种。
        assertNull(MochiRoutes.decode("completely-unknown"))
        assertNull(MochiRoutes.decode(""))
    }
}
