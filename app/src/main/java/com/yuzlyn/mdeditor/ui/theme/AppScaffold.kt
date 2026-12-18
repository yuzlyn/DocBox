package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.theme.MochiTheme

/** 頂欄自己處理狀態列，正文只預留一次相同高度。無頂欄的沉浸頁自行處理安全區。 */
@Composable
fun AppScaffold(
    modifier: Modifier = Modifier,
    title: String? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    containerColor: Color = MochiTheme.colorScheme.surface,
    topBarColor: Color = containerColor,
    content: @Composable (PaddingValues) -> Unit,
) {
    Box(modifier.fillMaxSize().background(containerColor)) {
        val top = if (title == null) 0.dp else {
            WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + Space.s700
        }
        content(PaddingValues(top = top))
        if (title != null) {
            MochiTitleBar(
                title = title,
                navigationIcon = navigationIcon,
                actions = actions,
                background = topBarColor,
                barHeight = Space.s700,
            )
        }
    }
}
