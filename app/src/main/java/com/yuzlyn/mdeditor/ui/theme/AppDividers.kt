package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.list.MochiListCard

/**
 * 分隔線。
 *
 * Mochi 0.3.0 沒有 `HorizontalDivider` / `VerticalDivider`，也沒有等效元件；
 * 它的列表分隔線是 `MochiListCard` 內部依 `showDividers` 自己畫的。
 * 但本專案多處在**卡片外**用分隔線（設定頁分組之間、編輯器工具列、閱讀器目錄），
 * 這些位置塞不進 `MochiListCard` 的內部結構，所以保留一個最小自繪版本。
 *
 * 參數與 M3 的 `HorizontalDivider` 一致（thickness / color），呼叫端照抄名字就行，
 * 厚度預設同樣是 1dp；顏色預設 `outlineVariant`，與 M3 預設同一個角色。
 */
@Composable
fun AppDivider(
    modifier: Modifier = Modifier,
    thickness: Dp = 1.dp,
    color: Color = MochiTheme.colorScheme.outlineVariant
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(thickness)
            .background(color)
    )
}

/** 垂直分隔線，對應 M3 的 `VerticalDivider`。 */
@Composable
fun AppVerticalDivider(
    modifier: Modifier = Modifier,
    thickness: Dp = 1.dp,
    color: Color = MochiTheme.colorScheme.outlineVariant
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(thickness)
            .background(color)
    )
}
