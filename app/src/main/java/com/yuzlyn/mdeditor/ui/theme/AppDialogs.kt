package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import ui.feice.mochi.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

/**
 * 對話框外框的圓角。
 *
 * 取 Mochi 警告框（`MochiDialog`）的規格：圓角 = 按鈕半高（48/2 = 24dp）+ 按鈕離邊
 * （`MochiDialogDefaults.ButtonInset` = 14dp）= 38dp。內容內縮取同一個 38dp 的一部分，
 * 所以正文的左上角一定落在圓角**內側**（見下面 [AppDialogInset] 的推導）。
 *
 * 形狀用 `MochiRoundedRectangle`（G2 連續曲率）而不是 `RoundedCornerShape`：
 * 本專案應用級圓角一律走 Mochi 定義（docs/CONVENTIONS.md 第 3 節）。
 */
private val AppDialogCorner: Dp = 28.dp

/**
 * 內容離對話框四邊的距離。
 *
 * **為什麼一定要 ≥ 圓角半徑的一部分、而不是等於**：圓角是「以 (R,R) 為圓心、半徑 R 的
 * 四分之一圓」把角切掉，內容的左上角 (i,i) 要落在圓內才有完整留白：
 *
 *     (R - i)² + (R - i)² < R²   ⇒   i > R(1 - √½) ≈ 0.293R
 *
 * 24dp 的內距在 28dp 圓角下是 24 > 8.2，**幾何上本來就不會被切到**；但那是「剛好夠」，
 * 一旦哪天內容改成滿寬的列表或圖片，`padding` 之外的部分就會越過圓角邊界冒出去。
 * 這裡把圓角本身也交給 `clip(shape)`（內容與底色一起裁），內距維持 24dp，
 * 兩者一起保證「彈窗內容避讓上方圓角」——不再依賴「內距剛好大於 8dp」這個巧合。
 */
private val AppDialogInset: Dp = 24.dp

/**
 * `AlertDialog` 的替代。
 *
 * Mochi 有 `MochiDialog`，但它的 API 是 iOS 式「標題 + 訊息 + 一排膠囊按鈕」，
 * 而本專案的 `AlertDialog` 呼叫點有兩種完全不同的用法：
 *   1. 真的確認框（標題 + 文字 + 確定/取消）；
 *   2. **把自訂內容塞進對話框**（例如新筆記開合浮層、字典查詢結果）——
 *      這種 `text = { Column { … } }` 塞了一整組自繪 UI，`MochiDialog` 的
 *      `content` 雖然也能放，但它會自己排標題與按鈕列，版面一定會被改寫。
 *
 * 為了讓第二種用法原樣通過，這裡用 Compose 的 `Dialog`（不是 material3 的）
 * 自繪外框：圓角、底紙、標題字級全部取自 Mochi，內容與按鈕由呼叫端決定。
 * 這樣兩種用法的呼叫形狀都保持不變。
 *
 * 另外三個「邊到邊」的細節（AGENTS 第 17 條）：
 *  - `decorFitsSystemWindows = false`：否則視窗自己留白，`windowInsetsPadding` 讀不到
 *    真實 inset，鍵盤彈出時對話框不會跟著讓位。
 *  - 自己 `windowInsetsPadding(systemBars ∪ ime)`：`MochiDialog` 也是這樣做
 *    （`.systemBarsPadding().imePadding()`），差別只在這裡用的是 union，
 *    鍵盤開著時不會把「狀態列 + 鍵盤」相加成兩倍的頂部留白。
 *  - 內容可長高（`text` 槽裡的長清單）時要能捲：`text` 由呼叫端包 `verticalScroll`，
 *    這裡不重複包一層（`LazyColumn` 外面再套 `verticalScroll` 會直接崩）。
 */
@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties(decorFitsSystemWindows = false),
) {
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        AppSurface(
            modifier = modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime)),
            shape = AppDialogShape,
            color = MochiTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier.padding(AppDialogInset),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                title?.invoke()
                text?.invoke()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}

/**
 * 對話框的形狀（`AppSurface` 的 `shape` 與內容裁切共用同一個物件）。
 *
 * 只留一個來源：`AppSurface(shape = …)` **已經**會 `clip(shape)` 再畫底色
 * （見 MochiMapping.kt），所以呼叫端**不要**再補一次 `.clip()`——
 * 那就是 docs/MOCHI-MIGRATION.md 坑二說的雙重裁切。
 */
internal val AppDialogShape: androidx.compose.ui.graphics.Shape =
    MochiRoundedRectangle(AppDialogCorner)

/**
 * `MochiSheet` 的面板本體：標題 + 內容，**自動避讓面板上方的圓角與抓握條**。
 *
 * 為什麼需要這一層：`MochiSheet` 的面板頂部圓角固定上限 48dp（半屏浮起時左右與上方各留
 * 8dp，圓角取 `min(螢幕圓角 − 邊距, 48dp)`），而抓握條畫在 y = 6…11dp 且**不佔排版**。
 * 面板本體的內容 `ColumnScope` 沒有任何內縮（庫只補了底部導覽列安全區），
 * 所以「第一行寫 `padding(horizontal = 24.dp)`」的舊寫法會讓標題落在
 * (24, 0)——那個點到圓心 (48,48) 的距離是 53.7dp > 48dp，**整個標題的左半被圓角裁掉**，
 * 而且還壓在抓握條底下。
 *
 * 內縮量取庫自己的同心公式：面板圓角 − 44dp（頂欄按鈕的一半），下限 12dp。
 * 48dp 圓角時就是 26dp——按鈕的圓與面板的圓心同一個，內容也因此退到圓角內側。
 * 26dp 在 48dp 圓角下餘裕 16.9dp（見 [AppDialogInset] 的同一條推導）。
 *
 * 用法：
 * ```
 * MochiSheet(state = state, onDismiss = …) {
 *     AppSheetBody(title = strings.sortTitle) {
 *         // 內容：不要再自己 navigationBarsPadding（庫已補）、
 *         // 也不要再套 verticalScroll（這個函式已經套了）
 *     }
 * }
 * ```
 *
 * @param scroll `false` 用於內容自己就是 `LazyColumn` 的面板——`LazyColumn` 外面再包
 *   `verticalScroll` 會直接拋 `IllegalStateException`（無限高度約束）。
 */
@Composable
fun AppSheetBody(
    title: String?,
    modifier: Modifier = Modifier,
    scroll: Boolean = true,
    titleStyle: TextStyle = MochiTheme.textStyles.titleLarge,
    spacing: Dp = Space.s150,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MochiTheme.colorScheme
    val scrolling = if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(scrolling)
            // 頂部留 48dp：面板圓角上限就是 48dp，抓握條佔掉最上面 11dp。
            // 這個值不需要跟著半屏／全屏變——全屏那一檔圓角只會更小（貼到狀態列下方），
            // 留 48dp 一定夠，且不會因為拖動換檔而讓內容跳位。
            .padding(
                start = AppSheetInset,
                end = AppSheetInset,
                top = Space.s600,
                bottom = Space.s300,
            ),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        if (title != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = titleStyle,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                trailing?.invoke()
            }
        }
        content()
    }
}

/**
 * 面板內容的左右內縮。
 *
 * 取庫的同心公式（面板圓角 − 44dp 的頂欄按鈕一半，下限 12dp）在 48dp 圓角下的結果 26dp。
 * 形狀是**圓角**而不是硬內距的替代品：真正的保證來自 `MochiSheet` 自己對面板輪廓的
 * `clip`，這裡只是讓內容不要貼著圓角走。
 */
private val AppSheetInset: Dp = 26.dp

/** `SnackbarHostState` 的替代。 */
class AppSnackbarHostState internal constructor(
    internal val toast: ui.feice.mochi.basic.MochiToastState
) {
    suspend fun showSnackbar(
        message: String,
        actionLabel: String? = null,
        withDismissAction: Boolean = false,
        duration: Any? = null,
    ): AppSnackbarResult {
        toast.show(title = message)
        return AppSnackbarResult.Dismissed
    }
}

/** 對應 M3 的 `SnackbarResult`。 */
enum class AppSnackbarResult {
    Dismissed,
    ActionPerformed
}

/** 建立 `AppSnackbarHostState`。 */
@Composable
fun rememberAppSnackbarHostState(): AppSnackbarHostState {
    val toast = ui.feice.mochi.basic.rememberMochiToastState()
    return androidx.compose.runtime.remember(toast) { AppSnackbarHostState(toast) }
}

/** 顯示提示的 host。原本 `SnackbarHost(state)` 的呼叫點直接換成這個。 */
@Composable
fun AppSnackbarHost(
    hostState: AppSnackbarHostState,
    modifier: Modifier = Modifier,
) {
    ui.feice.mochi.basic.MochiToastHost(state = hostState.toast, modifier = modifier)
}
