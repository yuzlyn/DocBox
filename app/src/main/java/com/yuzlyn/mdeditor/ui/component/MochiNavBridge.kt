package com.yuzlyn.mdeditor.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import ui.feice.mochi.navigation.MochiNavDefaults
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.MochiNavigator
import ui.feice.mochi.navigation.MochiScreenCorners
import ui.feice.mochi.navigation.mochiNavSource
import ui.feice.mochi.navigation.rememberMochiNavigator

/**
 * 「主頁 → 編輯器」這一跳的 Mochi 源元素導航。
 *
 * ## 為什麼需要這一層
 *
 * 使用者回報了兩個症狀，兩者是同一個根因：
 *
 * 1. **只有第一次打開會跟隨卡片，之後都不跟隨**；
 * 2. **跟隨也不緊密，感覺亂開亂關**。
 *
 * 上一版的做法是「用 `boundsInWindow()` 量一張矩形的快照、再按高度比例縮放」。
 * 快照是死的：卡片一滾動、多選一變、列表一重組，它就和實際位置脫節；
 * 而「按比例縮放 + 一個支點」也不是形變，只是把整屏當成一個矩形去縮放，
 * 所以看起來永遠像從某個固定角落冒出來，而不是「這張卡長大了」。
 *
 * Mochi 的 `mochiNavSource(key)` 把卡片登記成**活的**源元素：它持續提供
 * `LayoutCoordinates` 與 `GraphicsLayer`，`MochiNavHost` 拿兩邊真實的矩形去插值。
 * 所以位置天然跟隨、開合天然對稱——這正是官方設計這套元件要解決的問題。
 *
 * ## 為什麼只接這一跳
 *
 * `MochiNavHost` 的路由是 `push(route: String, source: String?)`，而本專案有
 * 19 個 `NavKey` 目的地。全量替換是換地基，風險與回歸面都遠大於「補一個動畫」。
 * 所以先只把最關鍵的一條接上去，真機確認手感達標再決定是否鋪開。
 */

/** 主頁在 Mochi 導航器裡的路由。 */
const val MochiRouteHome = "home"

/** 編輯器在 Mochi 導航器裡的路由前綴；後面接筆記 id。 */
const val MochiRouteEditorPrefix = "editor/"

/** 把筆記 id 包成 Mochi 的路由字串。 */
fun mochiEditorRoute(noteId: String): String = MochiRouteEditorPrefix + noteId

/** 從 Mochi 路由字串還原筆記 id；不是編輯器路由就回 `null`。 */
fun mochiEditorNoteId(route: String): String? =
    route.takeIf { it.startsWith(MochiRouteEditorPrefix) }
        ?.removePrefix(MochiRouteEditorPrefix)

/**
 * 建立並持有 Mochi 導航器。
 *
 * `rememberMochiNavigator(root)` 的 `root` 是最底層那頁的路由；主頁永遠在棧底，
 * 所以從編輯器返回時底下不會是一片空白。
 */
@Composable
fun rememberNoteNavigator(): MochiNavigator = rememberMochiNavigator(MochiRouteHome)

/**
 * 把一顆可點區域標記成 Mochi 的「源元素」。
 *
 * @param key 必須與 `push(route, source = key)` 傳的來源一致；
 *   Mochi 靠它把「哪張卡」和「打開的是哪一頁」配對，配錯就會出現
 *   「點 A 卡、從 B 卡的位置放大」。
 * @param cornerRadius 卡片的圆角。形变时圆角要從卡片过渡到全屏，
 *   不给的话边角会在使用者眼前跳一下。
 */
fun Modifier.noteSource(
    key: String,
    cornerRadius: androidx.compose.ui.unit.Dp,
    color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Transparent
): Modifier = this.mochiNavSource(key = key, cornerRadius = cornerRadius, color = color)

/**
 * 监听导航器当前路由的变化，把「现在该显示哪一页」回报给调用端。
 *
 * 为什么需要这支：`MochiNavHost` 只在转场当下把 route 交给 content lambda，
 * 但本专案的外层（侧栏、沉浸层是否可见）也要知道「现在是不是在编辑器」。
 * 用 `LaunchedEffect` 盯着 `current`，比在每个入口手动同步状态可靠——
 * 少了任何一条入口（抽屉、快速返回、系统返回）都会漏。
 */
@Composable
fun NoteNavWatcher(
    navigator: MochiNavigator,
    onRouteChange: (String) -> Unit
) {
    val current = navigator.current
    LaunchedEffect(current) { onRouteChange(current) }
}

/**
 * 最小验证的宿主：只承载「主页」与「编辑器」两条路由。
 *
 * @param navigator 由 [rememberNoteNavigator] 建立。
 * @param home 主页内容（笔记列表 + 侧栏等照旧由呼叫端组装）。
 * @param editor 编辑器内容，参数是被打开的笔记 id。
 */
@Composable
fun NoteNavHost(
    navigator: MochiNavigator,
    home: @Composable () -> Unit,
    editor: @Composable (noteId: String) -> Unit
) {
    MochiNavHost(
        navigator = navigator,
        // `MochiNavDefaults.spec()` 是全套弹簧参数（open/close/cancel/underScale/
        // backScale/sourceScrim…），取官方默认而不是自己拼一组：
        // 这套数字是配合源元素形变调过的，手调只会让「源放大」跟兄弟页不一致。
        spec = MochiNavDefaults.spec(),
        // 圆角取 0：本项目是 edge-to-edge 透明系统栏，页面自己吃 inset；
        // 给窗口加圆角会在刘海机与手势条上露出背景色。
        corners = MochiScreenCorners(0f, 0f, 0f, 0f)
    ) { route ->
        val noteId = mochiEditorNoteId(route)
        if (noteId != null) {
            editor(noteId)
        } else {
            home()
        }
    }
}
