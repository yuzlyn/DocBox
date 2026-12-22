package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Dp
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.theme.MochiTheme

/** 筆記頁的收合方式。只在圖層讀取捲動量，內容的起始留白始終是完整欄高。 */
internal fun Modifier.collapseTopBar(scrollOffset: () -> Int) = graphicsLayer {
    val height = size.height.coerceAtLeast(1f)
    translationY = -scrollOffset().toFloat().coerceIn(0f, height)
    alpha = 1f + translationY / height
}

/** 短的首列捲進上內距後仍可見，用它的實際偏移避免頂欄忽然消失。 */
internal fun LazyListState.topBarOffset(): Int {
    if (firstVisibleItemIndex == 0) return firstVisibleItemScrollOffset
    val first = layoutInfo.visibleItemsInfo.firstOrNull()
    return if (first?.index == 0) -first.offset else Int.MAX_VALUE
}

/** 先量頂欄，讓兩行標題和放大字體在第一幀就有足夠空間。將欄高放進可捲動內容。 */
@Composable
internal fun ScrollingScaffold(
    scrollOffset: () -> Int,
    topBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (topInset: Dp) -> Unit,
) {
    SubcomposeLayout(modifier.fillMaxSize().background(MochiTheme.colorScheme.surface)) {
        constraints ->
        val bar =
            subcompose("bar") { Box(Modifier.collapseTopBar(scrollOffset)) { topBar() } }
                .single()
                .measure(constraints.copy(minHeight = 0))
        val top = bar.height.toDp()
        val body = subcompose("body") { Box { content(top) } }.single().measure(constraints)
        layout(body.width, body.height) {
            body.place(0, 0)
            bar.place(0, 0)
        }
    }
}

@Composable
internal fun AppScaffold(
    title: String,
    scrollOffset: () -> Int,
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable (topInset: Dp) -> Unit,
) {
    ScrollingScaffold(
        scrollOffset,
        topBar = {
            MochiTitleBar(
                title = title,
                navigationIcon = navigationIcon,
                actions = actions,
                background = MochiTheme.colorScheme.surface,
                barHeight = Space.s700,
            )
        },
        modifier = modifier,
        content = content,
    )
}
