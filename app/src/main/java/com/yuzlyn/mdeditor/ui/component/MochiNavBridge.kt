package com.yuzlyn.mdeditor.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import ui.feice.mochi.navigation.MochiNavDefaults
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.MochiNavigator
import ui.feice.mochi.navigation.MochiScreenCorners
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
 * 全量之后 19 个 `NavKey` 全部经 `MochiRoutes` 转成 route 字符串。
 */

/**
 * 建立并持有 Mochi 导航器；根页永远是主頁。
 *
 * `root` 是最底层那页的路由。主頁永远在栈底，所以从任何页返回时底下不会是一片空白。
 */
@Composable
fun rememberAppNavigator(): MochiNavigator = rememberMochiNavigator(MochiRoutes.HOME)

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
 * 全量宿主：19 个目的地都由 Mochi 的导航器承载。
 *
 * ## 两个关键约束（都是真机调出来的，别省略）
 *
 * ### 1. `modifier` 必须显式 `fillMaxSize()`
 *
 * `MochiNavHost` 的 `modifier` 默认是空的 `Modifier`，它不像 `Nav3` 的 `NavDisplay`
 * 那样自己撑满父容器。它内部靠 `onPlaced` 量出自己的 `NavGeometry.size`、
 * 再按这个尺寸给每一页做裁剪——尺寸拿不到，内容会被裁成空。
 *
 * ### 2. 每一页必须包一层 `Box(fillMaxSize)`，**不能直接裸画**
 *
 * 这是「全量后 App 启动一片空白」的真正原因，也是上一版判断失误的地方。
 *
 * `MochiNavHost` 把同一 entry 的内容放在它自己的绘制序列里；如果 content 直接返回
 * 一棵没有尺寸修饰的子树，它会以「内容自然尺寸」参与测量，于是挤成一条窄带
 * （真机 dump 里所有节点都在 `x<100`，约 24dp）。给每页套一层 `fillMaxSize` 的 Box
 * 之后，页面才拿到整块画布。
 *
 * 上一版最小验证之所以「看起来能用」，是因为那时 `home` 里画的是 Nav3 的
 * `NavDisplay`——它**自带**一层 `fillMaxSize` 与独立绘制层，替我们把这件事做掉了。
 * 换成 `when` 直画之后，这层就没有了，于是全白。
 *
 * @param content 收到 route 字符串，由呼叫端渲染对应页面。
 */
@Composable
fun AppNavHost(
    navigator: MochiNavigator,
    content: @Composable (route: String) -> Unit
) {
    MochiNavHost(
        navigator = navigator,
        // `MochiNavDefaults.spec()` 是全套弹簧参数（open/close/cancel/underScale/
        // backScale/sourceScrim/openMove…），取官方默认而不是自己拼一组：
        // 这套数字是配合源元素形变调过的，手调只会让「源放大」跟兄弟页不一致。
        spec = MochiNavDefaults.spec(),
        // 圆角取 0：本项目是 edge-to-edge 透明系统栏，页面自己吃 inset；
        // 给窗口加圆角会在刘海机与手势条上露出背景色。
        corners = MochiScreenCorners(0f, 0f, 0f, 0f)
    ) { route ->
        // **不要再包 `Box(fillMaxSize)`，也不要给 `MochiNavHost` 传 `fillMaxSize()`。**
        //
        // 这两样是「全量后 App 一片空白」的元凶。对照实验证明：
        // - 第五轮能用的 `NoteNavHost`：content 直接返回页面，宿主不传 modifier；
        // - 全量的 `AppNavHost`：加了 fillMaxSize + 外层 Box → 全白。
        //
        // 也就是说 `MochiNavHost` **自己**会给每页正确的约束，我在外面再套一层反而
        // 把它的测量/裁剪链路打断（它靠 `onPlaced` 量 `NavGeometry.size`，外面多一层
        // 会让尺寸算成 0，`NavPageClip` 的 path 为空，内容被整块裁掉）。
        // 页面自身的 `fillMaxSize`（各 screen 内部都有）已经足够。
        content(route)
    }
}
