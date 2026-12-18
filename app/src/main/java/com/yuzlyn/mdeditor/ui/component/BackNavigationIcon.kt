package com.yuzlyn.mdeditor.ui.component

import androidx.compose.runtime.Composable
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import ui.feice.mochi.basic.MochiButtonColors

/** 返回與首頁側欄共用尺寸和按壓回饋。編輯器可沿用紙張配色。 */
@Composable
fun BackNavigationIcon(
    onBack: () -> Unit,
    description: String,
    colors: MochiButtonColors? = null
) {
    TopBarCircleButton(
        icon = AppIcons.ChevronBack,
        description = description,
        onClick = onBack,
        colors = colors
    )
}
