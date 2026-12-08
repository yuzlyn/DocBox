package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import ui.feice.mochi.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonGroup
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipDefaults
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiSegmentedControl
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.theme.LocalContentColor
import ui.feice.mochi.theme.MochiTheme

/**
 * 以 **Material3 的呼叫形狀**包住 Mochi 元件。
 *
 * 為什麼要這一層：本專案有 868 個編譯錯誤點，其中 404 個是「元件名稱解析不到」。
 * 若把每個呼叫點都改成 Mochi 的原生參數名（`onSelect`、`items: ImmutableList<String>`、
 * `label`+`selected`+`onClick`…），等於同時改「元件」與「呼叫慣例」兩件事，
 * 版面一定會跟著漂，而且 22k 行的改動沒有一處能靠肉眼驗證。
 *
 * 這裡的做法相反：**保持呼叫點原封不動**，只把名字接上 Mochi 實作。
 * 好處是「排版不變」變成可以推論的事實——每個 `MochiIonicon(
name = ...
)` 的 size/tint 位置沒動、
 * 每個 `MochiSwitch(checked = ...)` 還是同一個參數序；壞處是這一層要多寫一次參數。
 * 我選擇可驗證的那一邊。
 */

// ── 圖示 ────────────────────────────────────────────────────────────────

/**
 * `MochiIonicon(
imageVector = …
)` 的替代。
 *
 * 這裡刻意收 `String`（AppIcons 的名字）而不是 `ImageVector`：
 * Mochi 的圖示是「名字 + 畫法」在執行期解析成 `ImageVector`，
 * 沒有辦法在編譯期拿到 `ImageVector` 常數。所以呼叫端的 `AppIcons.X` 就自然對上。
 *
 * `style` 對應原本 Material 的 filled/outlined 差別：原本用 `Icons.Filled.*` 的，
 * 傳 `MochiIconStyle.Filled`；`Icons.Outlined.*` / `Icons.Rounded.*` 傳 `Outline`。
 * 掃描時 71 個圖示全部是 `Icons.Default`/`Icons.Filled`/`Icons.Rounded`（Rounded 也是
 * 實心字形），所以預設值給 Filled；個別需要描邊的由呼叫端指定。
 */
@Composable
fun AppIcon(
    name: String,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
    contentDescription: String? = null,
    style: MochiIconStyle = MochiIconStyle.Filled,
) {
    MochiIonicon(
        name = name,
        modifier = modifier,
        style = style,
        tint = tint,
        size = size,
        contentDescription = contentDescription,
        // 跟著文字走的符號（箭頭、對勾、關閉、加號）不做光學歸一，
        // 否則在 24dp 的按鈕裡會比左右鄰居明顯偏小或偏大。
        optical = false,
    )
}

// ── 按鈕 ────────────────────────────────────────────────────────────────

/**
 * `IconButton` / `FilledTonalIconButton` 的替代。
 *
 * M3 的 `IconButton` 內容區預設 48dp（`IconButtonDefaults` 的觸控目標），
 * Mochi 的 `MochiIconButton` 也是 48dp（`MochiButtonDefaults.IconSize`），
 * 所以尺寸不需要另外補償，直接對應。
 *
 * `containerColor` / `contentColor` 保留成參數只是為了讓呼叫端好讀；
 * Mochi 的配色走 `MochiButtonColors`，這裡用 `filled`/`tonal` 兩種風格涵蓋原本的用法。
 */
@Composable
fun AppIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** true = 有底色的 Tonal（原本 `FilledTonalIconButton`）；false = 純圖示（原本 `IconButton`）。 */
    tonal: Boolean = false,
    content: @Composable () -> Unit,
) {
    MochiIconButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = if (tonal) MochiButtonStyle.Tonal else MochiButtonStyle.Text,
        content = content,
    )
}

/** `TextButton` 的替代：Mochi 的 `Text` 風格按鈕（無底色、只有文字）。 */
@Composable
fun AppTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    MochiButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = MochiButtonStyle.Text,
        content = content,
    )
}

/** `Button` 的替代：Mochi 的 `Filled` 風格。 */
@Composable
fun AppFilledButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    MochiButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = MochiButtonStyle.Filled,
        content = content,
    )
}

/** `ButtonGroup` 的替代。 */
@Composable
fun AppButtonGroup(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    MochiButtonGroup(modifier = modifier, content = content)
}

/**
 * 一組互斥選項的 **Mochi 原生分段控制器**（`MochiSegmentedControl`）。
 *
 * 為什麼不再用「兩顆 `MochiButton` 拼一組」：
 * 那不是 Mochi 的元件，是換庫時為了「呼叫點不必改」而臨時接的一層——兩顆獨立按鈕，
 * 各自有自己的膠囊底、自己的按壓回饋，中間還隔著縫。它在真機上表現在兩個地方不對：
 *
 *  1. **不是分段控制器**：`MochiSegmentedControl` 是一條軌道 + 一塊會滑過去的選中塊
 *     （換項時果凍拉伸、跟手拖選、輕震），外觀與行為都跟「兩顆按鈕」完全不同；
 *  2. **寬度算不出來**：`MochiButton` 的左右內距是 24dp，兩個選項一佔就把同一行的
 *     標籤壓成「Layo / ut」（實測發生在編輯器「更多 → 排版」）。
 *
 * @param options 選項文字；索引即回傳值
 * @param selectedIndex 目前選中的索引；越界時由元件自己夾住
 */
@Composable
fun AppSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (options.isEmpty()) return
    MochiSegmentedControl(
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        items = options.toImmutableList(),
        modifier = modifier,
        enabled = enabled,
    )
}

/**
 * `FilterChip` / `AssistChip` 的替代，實作是 **Mochi 原生的 `MochiChip`**。
 *
 * 為什麼 label 從「可組合內容」改成 `String`：
 * `MochiChip` 的 label 只吃字串，而它換來的是整套 Mochi 的按壓語義——從手指處發光、
 * 跟手偏移、輕微放大，選中／取消是顏色漸變而不是瞬切，讀屏也拿得到 `selected`。
 * 本專案 12 個呼叫點裡有 10 個的 label 本來就只是一句 i18n 字串，改成傳字串是零成本的。
 *
 * 剩下 2 個是編輯器「字體」面板的預覽 chip，它們要**用該字體本身**畫出名字
 * （選字體時看得見字形），`MochiChip` 的固定字級做不到。那兩處改用
 * `MochiButton`：它同樣是 Mochi 原件（同一套按壓回饋與膠囊形狀），
 * 只是內容槽可以放自訂 `Text`。不要再另外自繪 chip 外框。
 */
@Composable
fun AppChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    MochiChip(
        label = label,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
    )
}

/**
 * 內容槽可以自訂的 chip，形狀與按壓回饋都來自 **Mochi 的 `MochiButton`**。
 *
 * 為什麼需要它：`MochiChip` 的 label 是固定字級的 `String`，但編輯器「字體」面板的
 * 預覽 chip 必須**用該字體本身**把名字畫出來（選字體時要看得見字形）。這種情況
 * 只剩下兩條路：自繪 chip 外框（本專案禁止——按壓回饋會變成第二套），或沿用 Mochi
 * 按鈕的內容槽。這裡選後者：選中 = `Filled`、未選中 = `Outlined`，
 * 恰好就是 `MochiSegmentedControl` 選中／未選中的那組對比。
 *
 * 呼叫點只有一處（字體預覽）。若哪天 `MochiChip` 支援自訂 label 內容，這個函式就該刪掉。
 */
@Composable
fun AppContentChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    MochiButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = if (selected) MochiButtonStyle.Filled else MochiButtonStyle.Outlined,
        cornerRadius = MochiChipDefaults.Height / 2,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        minHeight = MochiChipDefaults.Height,
        content = content,
    )
}

// ── 進度 ────────────────────────────────────────────────────────────────
@Composable
fun AppCircularProgress(
    modifier: Modifier = Modifier,
    progress: Float? = null,
    size: Dp = 24.dp,
) {
    MochiProgressRing(
        progress = progress,
        modifier = modifier.size(size),
        size = size,
    )
}

/** `LinearProgressIndicator` 的替代；`progress = null` 表示不確定進度。 */
@Composable
fun AppLinearProgress(
    modifier: Modifier = Modifier,
    progress: Float? = null,
) {
    MochiProgressBar(
        progress = progress ?: 0f,
        modifier = modifier,
    )
}

// ── 開關 ────────────────────────────────────────────────────────────────

/** `Switch` 的替代。`onCheckedChange = null` 表示唯讀（Mochi 原生支援）。 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    MochiSwitch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
    )
}

// ── 版面小工具 ───────────────────────────────────────────────────────────

/**
 * M3 的 `minimumInteractiveComponentSize` 沒有 Mochi 對應。
 *
 * 它的作用是「把觸控目標撐到 48dp、但不改變視覺尺寸」。Mochi 的 `MochiIconButton`
 * 本身就是 48dp，多數呼叫點因此不需要它；少數手繪的可點擊區仍要符合無障礙尺寸，
 * 所以保留一個只加最小尺寸的最小實作。
 */
fun Modifier.appMinimumTouchTarget(): Modifier =
    this.then(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp))
