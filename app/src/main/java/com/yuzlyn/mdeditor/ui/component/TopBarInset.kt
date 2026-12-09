package com.yuzlyn.mdeditor.ui.component

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 內容區頂端留白的計算規則，抽成純函式以便單元測試守住。
 *
 * 這裡出過一個真實 bug，代價是 19 輪排查：
 *
 * ```kotlin
 * // 錯的寫法
 * (topBarInset + topBarOffset.toDp()).coerceAtLeast(statusBarHeight)
 * ```
 *
 * `topBarOffset` 在使用者往上捲時可以一路收到 `-topBarCollapseLimitPx`，
 * 所以那個運算式的最窄值只有 **狀態列高度**。但頂欄是**覆蓋層**，
 * 它的實際底邊始終是 `topBarInset`（狀態列 + 56dp + 8dp）。
 * 留白一旦比頂欄矮，第一排卡片就必然被蓋住。
 *
 * 實測數據（PHY110）：`statusBarHeight = 120px`、頂欄底邊 `312px`、
 * 修復前第一排卡片頂端只有 `15px`——有 297px 藏在頂欄後面。
 *
 * 正確做法：**留白固定等於頂欄完整高度**，頂欄的收合只表現為它自己的
 * `translationY` 與 `alpha`，不再擠壓內容的佈局空間。
 *
 * @param topBarInset 頂欄完整展開時的高度（已含狀態列）。
 * @param statusBarHeight 狀態列高度；平板（展開側欄）模式直接用這個值。
 * @param expanded 是否為平板展開版面（此時沒有覆蓋式頂欄）。
 */
internal fun resolveContentTopInset(
    topBarInset: Dp,
    statusBarHeight: Dp,
    expanded: Boolean,
): Dp = if (expanded) statusBarHeight else topBarInset

/**
 * 頂欄完整高度：狀態列 + 內容列高 + 下方留白。
 *
 * 抽出來的理由同上——它是留白的基準，必須和 [resolveContentTopInset] 用同一份計算，
 * 否則兩邊一改就會再度錯開（這正是原本 bug 的形態）。
 */
internal fun resolveTopBarInset(
    statusBarHeight: Dp,
    contentHeight: Dp,
    bottomSpace: Dp,
): Dp = statusBarHeight + contentHeight + bottomSpace

/** 內容區頂端的視覺呼吸，緊接在留白下方。 */
internal val ContentTopBreathing: Dp = 16.dp
