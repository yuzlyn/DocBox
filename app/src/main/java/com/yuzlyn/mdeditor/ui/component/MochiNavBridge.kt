package com.yuzlyn.mdeditor.ui.component

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.MochiNavigator
import ui.feice.mochi.navigation.MochiScreenCorners
import ui.feice.mochi.navigation.rememberMochiNavigator

@Composable fun rememberAppNavigator(): MochiNavigator = rememberMochiNavigator(MochiRoutes.HOME)

/** 手機沿用實體螢幕圓角，雙欄視窗的右窗格則有直角邊界。 */
@Composable
fun AppNavHost(navigator: MochiNavigator, content: @Composable (route: String) -> Unit) {
    MochiNavHost(
        navigator = navigator,
        predictiveBack = true,
        corners = if (LocalSideBarPresent.current) MochiScreenCorners(0f, 0f, 0f, 0f) else null,
    ) { route ->
        // 下層頁仍在組合中。輸入框失焦時，避免焦點移到背景設定列並把清單捲走。
        val visible =
            if (route == navigator.current) Modifier
            else
                Modifier.clearAndSetSemantics {}
                    .focusProperties { onEnter = { cancelFocusChange() } }
                    .focusGroup()
        Box(Modifier.fillMaxSize().then(visible)) { content(route) }
    }
}
