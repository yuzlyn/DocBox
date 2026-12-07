package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.navigation.MochiCompactTitleScaffold

/**
 * `Scaffold + TopAppBar` 的替代，**保留 M3 的 `innerPadding` 語義**。
 *
 * 這是整個案子的關鍵取捨。Mochi 的 `MochiCompactTitleScaffold` 外觀就是「小標題 + 內容」，
 * 但它把 16dp 內距與狀態列留白直接做進內容區，也不再提供 `innerPadding`；
 * 而本專案 40 個畫面全部依賴 `Scaffold { innerPadding -> … }` 去決定
 * 「內容從哪開始、要到哪結束」。若直接換成 Mochi 版本，等於同時改掉每個頁面的起始座標
 * ——那正是「排版不變」要守住的那件事。
 *
 * 所以這裡保留 `Scaffold` 的骨架（頂欄高度、狀態列 inset、innerPadding 全部照舊算），
 * 但**底紙色、標題字級與圖示取自 Mochi**，讓視覺語言換成 Mochi 而版面座標不動。
 * 換的是皮，不是骨架。
 *
 * 頂欄高度取 Mochi 的 `MochiTitleBarDefaults.Height`（50dp）加上狀態列 inset，
 * 與 M3 `TopAppBar` 的 64dp + inset 相比矮 14dp；差額原樣回報給呼叫端的 `innerPadding`，
 * 呼叫端照舊 `Modifier.padding(innerPadding)` 就能得到一模一樣的內容起點。
 */
@Composable
fun AppScaffold(
    modifier: Modifier = Modifier,
    /** `null` = 沒有頂欄（純全螢幕內容，例如編輯器／閱讀器自己畫欄）。 */
    title: String? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    containerColor: Color = MochiTheme.colorScheme.surface,
    topBarColor: Color = containerColor,
    content: @Composable (PaddingValues) -> Unit,
) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(containerColor)
    ) {
        if (title != null) {
            // ── 頂欄 ──────────────────────────────────────────────
            // 眼睛看到的標題、配色、左側圖示都是 Mochi 的規格；
            // 只有「高度」沿用原本的 64dp，好讓下面的 innerPadding 與改版前完全一致。
            AppTopBar(
                title = title,
                navigationIcon = navigationIcon,
                actions = actions,
                topBarColor = topBarColor,
                statusBarTop = statusBar,
            )
        }

        content(
            PaddingValues(
                top = if (title != null) statusBar + AppTopBarHeight else 0.dp
            )
        )
    }
}

/** 與 M3 `TopAppBar` 相同的高度，保證內文起點不變。 */
internal val AppTopBarHeight = 64.dp

/** Mochi 語言的頂欄：標題用 `navTitle`（17sp SemiBold，Mochi 的導航列字級）。 */
@Composable
private fun AppTopBar(
    title: String,
    navigationIcon: (@Composable () -> Unit)?,
    actions: (@Composable RowScope.() -> Unit)?,
    topBarColor: Color,
    statusBarTop: androidx.compose.ui.unit.Dp,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(topBarColor)
            .windowInsetsPadding(WindowInsets.statusBars)
            .height(AppTopBarHeight)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.height(AppTopBarHeight),
            contentAlignment = Alignment.Center,
        ) {
            navigationIcon?.invoke()
        }
        Text(
            text = title,
            // 標題字級沿用原本的 titleLarge（22sp），不換成 Mochi 的 17sp：
            // 22sp 是本專案所有內頁標題一致的基準，換字級會讓每一頁的標題佔位一起變。
            style = MochiTheme.textStyles.titleLarge,
            color = MochiTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp),
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actions?.invoke(this)
        }
    }
}
