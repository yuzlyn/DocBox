package com.yuzlyn.mdeditor.ui.component

import androidx.compose.runtime.Composable
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.MochiNavigator
import ui.feice.mochi.navigation.MochiScreenCorners
import ui.feice.mochi.navigation.rememberMochiNavigator

@Composable
fun rememberAppNavigator(): MochiNavigator = rememberMochiNavigator(MochiRoutes.HOME)

/** 手機沿用實體螢幕圓角，雙欄視窗的右窗格則有直角邊界。 */
@Composable
fun AppNavHost(
    navigator: MochiNavigator,
    content: @Composable (route: String) -> Unit
) {
    MochiNavHost(
        navigator = navigator,
        predictiveBack = true,
        corners = if (LocalSideBarPresent.current) MochiScreenCorners(0f, 0f, 0f, 0f) else null,
        content = content
    )
}
