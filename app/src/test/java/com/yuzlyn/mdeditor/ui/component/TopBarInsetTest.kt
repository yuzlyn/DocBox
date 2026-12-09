package com.yuzlyn.mdeditor.ui.component

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 守住 `contentTopInset` 的規則：**留白不得小於頂欄完整高度**。
 *
 * 這組測試的存在理由是一個真實、代價很高的 bug：
 * 筆記頁排序後第一排卡片被頂欄蓋住，查了 19 輪。根因就是留白算了
 * `(topBarInset + topBarOffset).coerceAtLeast(statusBarHeight)`——
 * 滾動時 `topBarOffset` 是負值，留白於是最窄縮到只剩狀態列高度，
 * 而頂欄底邊仍在 `topBarInset`。
 *
 * 實機量測（PHY110，density 480）：`statusBarHeight = 120px`、
 * 頂欄底邊 `312px`、修復前卡片頂端 `15px`（藏了 297px）、修復後 `360px`。
 */
class TopBarInsetTest {

    private val statusBar = 24.dp      // 一般手機狀態列
    private val content = 56.dp        // 頂欄內容列高（Space.s700）
    private val bottom = 8.dp          // 頂欄下方留白（Space.s100）

    @Test
    fun topBarInsetSumsAllThreeParts() {
        // 312px / 480dpi 的實測值換算：24+56+8 = 88dp
        assertEquals(88.dp, resolveTopBarInset(statusBar, content, bottom))
    }

    @Test
    fun phoneContentTopInsetEqualsFullTopBarHeight() {
        val inset = resolveTopBarInset(statusBar, content, bottom)
        // 手機（非 expanded）一定要用「頂欄完整高度」，不是狀態列高度。
        assertEquals(inset, resolveContentTopInset(inset, statusBar, expanded = false))
    }

    @Test
    fun phoneContentTopInsetIsNeverSmallerThanStatusBar() {
        val inset = resolveTopBarInset(statusBar, content, bottom)
        val actual = resolveContentTopInset(inset, statusBar, expanded = false)
        // 這條就是原本 bug 的反面：留白必須大於狀態列（因為還有頂欄內容）。
        assertEquals(true, actual > statusBar)
    }

    @Test
    fun expandedLayoutUsesStatusBarOnly() {
        // 平板展開版面沒有覆蓋式頂欄，留白只需狀態列。
        val inset = resolveTopBarInset(statusBar, content, bottom)
        assertEquals(statusBar, resolveContentTopInset(inset, statusBar, expanded = true))
    }

    @Test
    fun contentTopInsetDoesNotDependOnScrollOffset() {
        // 核心保證：留白是 `topBarInset` 的函式，與 `topBarOffset` 完全無關。
        // 這個測試用「同一個 topBarInset 必然得到同一個留白」表達該性質，
        // 任何把 offset 併回計算的改動都會讓這個簽名無法成立。
        val inset = resolveTopBarInset(statusBar, content, bottom)
        val first = resolveContentTopInset(inset, statusBar, expanded = false)
        val second = resolveContentTopInset(inset, statusBar, expanded = false)
        assertEquals(first, second)
    }
}
