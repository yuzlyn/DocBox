package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.navigation.MochiCompactTitleScaffold
import ui.feice.mochi.navigation.MochiLargeTitleScaffold
import ui.feice.mochi.navigation.MochiSidebarItem
import ui.feice.mochi.theme.LocalContentColor
import ui.feice.mochi.theme.MochiTheme

/**
 * 換庫時的「一一對應表」。
 *
 * 這個檔案存在的理由：本專案有 40 個檔案、303 行 `androidx.compose.material3` import，
 * 而且要求**排版完全不變**。若每個畫面各自挑一個「看起來差不多」的 Mochi 元件，
 * 同一個角色會在 A 頁是 `MochiLargeTitleScaffold`、B 頁是 `MochiTitleBar`，
 * 最後間距、標題高度、底紙色全部不一致——那正是「排版變了」的典型成因。
 *
 * 所以規則寫在這裡，畫面只准照抄：
 *
 * | Material3                         | 這裡用                                    |
 * |-----------------------------------|-------------------------------------------|
 * | `Text`                            | `ui.feice.mochi.basic.Text`（參數同名）    |
 * | `MochiIonicon(
name = Icons.X
)`                   | `MochiIonicon(AppIcons.X)`（見 AppIcons）  |
 * | `IconButton`                      | `MochiIconButton`                         |
 * | `FilledTonalIconButton`           | `MochiIconButton(style = Tonal)`          |
 * | `Scaffold + TopAppBar`            | `MochiCompactTitleScaffold`               |
 * | `AppSurface(color = …) {{}}`              | `AppSurface(color = …)`                   |
 * | `HorizontalDivider`               | `AppDivider`                              |
 * | `VerticalDivider`                 | `AppVerticalDivider`                      |
 * | `CircularProgressIndicator`       | `MochiProgressRing(progress = null)`      |
 * | `LinearProgressIndicator`         | `MochiProgressBar`                        |
 * | `Switch`                          | `MochiSwitch`                             |
 * | `Checkbox`                        | `MochiCheckbox`                           |
 * | `RadioButton`                     | `MochiCheckbox`（Mochi 沒有 radio）        |
 * | `FilterChip` / `AssistChip`       | `MochiChip`                               |
 * | `TextButton` / `Button`           | `MochiButton(style = Text / Filled)`      |
 * | `AlertDialog`                     | `MochiDialog` / `MochiConfirmationDialog` |
 * | `ModalBottomSheet`                | `MochiSheet`                              |
 * | `SnackbarHost`                    | `MochiToastHost`                          |
 * | `NavigationDrawerItem`            | `MochiSidebarItem`                        |
 * | `OutlinedTextField`               | `MochiTextField` / `MochiListTextFieldRow` |
 * | `SingleChoiceSegmentedButtonRow`  | `MochiSegmentedControl`                   |
 * | `ButtonGroup`                     | `MochiButtonGroup`                        |
 * | `Card`                            | `MochiListCard` / `MochiListSection`      |
 * | `MaterialTheme.colorScheme.*`      | `MochiTheme.colorScheme.*`（角色同名）     |
 * | `MaterialTheme.typography.*`       | `MochiTheme.textStyles.*`（角色同名）      |
 */

/**
 * `Surface` 的替代。
 *
 * Mochi 沒有 `Surface`（全庫只有 `MochiGlassSurface`），文件要求「頁面底色直接畫在
 * `Box`/`Column` 上，不要在身體裡套卡片」。但本專案有多處 `Surface(color = …)`
 * 只是為了「給這塊一個底色 + 吃掉 contentColor 傳遞」，改成裸 `Box` 會丟掉
 * `LocalContentColor`，裡面沒指定顏色的 `Text`／圖示會變黑——深色模式下直接不可讀。
 *
 * 所以這裡提供一個**語義等價**的替身：畫底色 + 提供 `LocalContentColor`，
 * 並且**接受 `shape`**——`shape` 必須實作，不能只是忽略：
 * 原本 `Surface(shape = …)` 會同時用該形狀裁切**底色**與**內容**，
 * 少了這一步，圓形頭像會變成方塊、圓角卡片會變成直角、圓形圖章會露出方形底。
 * 這裡用 `Modifier.clip(shape)` 再 `background(color, shape)`，
 * 兩者的裁切邊界才與 M3 完全一致。
 *
 * elevation 與陰影仍然不做（本專案所有 `Surface` 的 elevation 都是 0）。
 */
@Composable
fun AppSurface(
    modifier: Modifier = Modifier,
    color: Color = MochiTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(color),
    // 預設必須是 RectangleShape（等於不裁切）：M3 的 `Surface` 預設也是矩形，
    // 這裡若圖方便給個小圓角，會讓 21 處本來就是直角的底紙全部多出圓角。
    shape: Shape = RectangleShape,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(color)
        ) {
            content()
        }
    }
}

/** 鋪滿父容器底色的 `AppSurface`，對應 `AppSurface(modifier = Modifier.fillMaxSize(),color = …) {{}}`。 */
@Composable
fun AppSurfaceFill(
    color: Color = MochiTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(color),
    content: @Composable () -> Unit
) {
    AppSurface(
        modifier = Modifier.fillMaxSize(),
        color = color,
        contentColor = contentColor,
        content = content
    )
}

/**
 * 依底色推出可讀的前景色，對應 M3 `contentColorFor` 的常用角色。
 *
 * 認不出來時一律給 `onSurface`：Mochi 的 `MochiTheme` 本身就把 `LocalContentColor`
 * 設成 `onSurface`，所以這個回退與「不特別指定」的預期一致。
 */
@Composable
fun contentColorFor(background: Color): Color {
    val scheme = MochiTheme.colorScheme
    return when (background) {
        scheme.surface -> scheme.onSurface
        scheme.primary -> scheme.onPrimary
        scheme.primaryContainer -> scheme.onPrimaryContainer
        scheme.secondary -> scheme.onSecondary
        scheme.secondaryContainer -> scheme.onSecondaryContainer
        scheme.tertiary -> scheme.onTertiary
        scheme.tertiaryContainer -> scheme.onTertiaryContainer
        scheme.error -> scheme.onError
        scheme.errorContainer -> scheme.onErrorContainer
        scheme.surfaceContainer -> scheme.onSurface
        scheme.surfaceContainerLow -> scheme.onSurface
        scheme.surfaceContainerHigh -> scheme.onSurface
        scheme.surfaceContainerHighest -> scheme.onSurface
        scheme.surfaceContainerLowest -> scheme.onSurface
        scheme.surfaceVariant -> scheme.onSurfaceVariant
        scheme.background -> scheme.onBackground
        else -> scheme.onSurface
    }
}
