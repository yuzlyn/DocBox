package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ui.feice.mochi.theme.MochiTheme

/**
 * 可組合內容的 chip 外框（`AppChip` 的實作）。
 *
 * 為什麼不直接用 `MochiChip`：它的 `label` 是 `String`，而本專案的 chip label
 * 一律是 `@Composable () -> Unit`（多半是 i18n 字串，偶爾還帶前置圖示）。
 * 為了保住「呼叫點不動」，這裡自繪外框，但**顏色與圓角全部取自 Mochi**：
 * 選中 = `secondaryContainer`／`onSecondaryContainer`，未選中 = 透明底 + `outlineVariant` 邊，
 * 與 M3 的 `FilterChip` 用同一組角色，所以換庫前後的對比關係不變。
 *
 * 高度固定 32dp、水平內距 16dp、膠囊圓角：這是 M3 FilterChip 的規格，
 * 也讓同一行裡「有 icon 的 chip」與「純文字 chip」對得齊。
 */
@Composable
fun AppChipSurface(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: @Composable () -> Unit,
) {
    val scheme = MochiTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier = modifier
            .background(
                color = if (selected) scheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                shape = shape
            )
            .border(
                width = 1.dp,
                color = if (selected) androidx.compose.ui.graphics.Color.Transparent else scheme.outlineVariant,
                shape = shape
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        label()
    }
}
