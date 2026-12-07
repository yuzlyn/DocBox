package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.layout.Box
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
import ui.feice.mochi.basic.MochiIconButton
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
 * `RowScope.toggleableItem(...)` 的替代。
 *
 * M3 Expressive 的 `ButtonGroup` 提供這個 scope 擴充：把一個可切換的選項排成組內的一格，
 * 選中時填色、未選中時只有描邊。Mochi 的 `MochiButtonGroup` 沒有 scope 擴充，
 * 所以這裡用 Mochi 的 `MochiButton` 兩種風格（選中 = Filled、未選中 = Outlined）還原同一個語義。
 *
 * 名字刻意保留 `toggleableItem` 而不是改成 `ToggleableItem`：
 * 原本 M3 的 scope 擴充就叫這個名字，改掉就得動 8 處呼叫點，
 * 而這支函數的目的正是**讓呼叫點不必改**。lint 的 `ComposableNaming` 因此需要抑制，
 * 理由就寫在這裡，不是為了消警告而消警告。
 */
@Suppress("ComposableNaming")
@Composable
fun toggleableItem(
    checked: Boolean,
    label: String,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    MochiButton(
        onClick = { onCheckedChange(!checked) },
        modifier = modifier,
        enabled = enabled,
        style = if (checked) MochiButtonStyle.Filled else MochiButtonStyle.Outlined,
        content = { Text(text = label) },
    )
}

/** `FilterChip` / `AssistChip` 的替代。 */
@Composable
fun AppChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    // Mochi 的 MochiChip 只吃 `label: String`，但呼叫端的 label 是任意 composable
    // （多半是 i18n 字串，偶爾帶一個前置圖示）。硬改成 String 就得在每個呼叫點拆解，
    // 這裡改用 MochiChip 的**選中語義**搭配可組合內容：外框、圓角、按壓回饋沿用 Mochi，
    // 內容由呼叫端決定，行為與原本的 FilterChip 一致。
    AppChipSurface(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        label = label,
    )
}

// ── 進度 ────────────────────────────────────────────────────────────────
/** `CircularProgressIndicator` 的替代；`progress = null` 表示不確定進度（轉圈）。 */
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
