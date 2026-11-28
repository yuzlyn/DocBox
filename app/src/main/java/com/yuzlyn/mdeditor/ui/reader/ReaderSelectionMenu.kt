package com.yuzlyn.mdeditor.ui.reader

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.theme.Space
import kotlin.math.roundToInt

/**
 * 長按選取後的浮動選單：複製、全選、查詞。
 *
 * 為什麼是浮在選取附近而不是固定在頂端：閱讀時眼睛貼著那一段字，
 * 選單跑到螢幕另一頭，使用者得先抬頭找按鈕、再低頭確認選到哪裡。
 * 這裡貼在選取矩形的上方（放不下就放下方），並夾在系統列之間。
 *
 * 座標全部用 px 算：WebView 回報的是 CSS px（= dp），這裡再乘上 density，
 * 才能和 Compose 的像素座標對齊。用 dp 加法在多密度裝置上會差幾個 px，
 * 選單就會偏離手指按住的位置。
 */
@Composable
fun ReaderSelectionMenu(
    selection: ReaderSelection,
    /** WebView 在根容器裡的左上角（px）。 */
    origin: Offset,
    /** WebView 的大小（px）；選單只在書頁這一塊裡找位置。 */
    viewport: IntSize,
    /** 狀態列高度（px），選單不能壓到時間與電量。 */
    statusBarTop: Int,
    onCopy: () -> Unit,
    onSelectAll: () -> Unit,
    onLookUp: () -> Unit
) {
    val strings = LocalAppStrings.current
    val density = LocalDensity.current
    val scale = density.density
    var menuSize by remember { mutableStateOf(IntSize.Zero) }

    val gap = with(density) { Space.s150.toPx() }
    val selLeft = origin.x + selection.left * scale
    val selTop = origin.y + selection.top * scale
    val selRight = origin.x + selection.right * scale
    val selBottom = origin.y + selection.bottom * scale

    val maxMenuWidth = with(density) {
        (viewport.width - 2 * gap).coerceAtLeast(1f).toDp()
    }
    val left = (selLeft + selRight) / 2f - menuSize.width / 2f
    val minX = origin.x + gap
    val maxX = (origin.x + viewport.width - menuSize.width - gap).coerceAtLeast(minX)
    val x = left.coerceIn(minX, maxX)
    val above = selTop - menuSize.height - gap
    val minY = maxOf(statusBarTop + gap, origin.y + gap)
    val below = selBottom + gap
    val maxY = (origin.y + viewport.height - menuSize.height - gap).coerceAtLeast(minY)
    val y = if (above >= minY) above else below.coerceAtMost(maxY)

    Box(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .onSizeChanged { menuSize = it }
                .widthIn(max = maxMenuWidth),
            shape = RoundedCornerShape(percent = 50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = Space.s50),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReaderMenuAction(Icons.Default.ContentCopy, strings.copySelection, onCopy)
                ReaderMenuAction(Icons.Default.SelectAll, strings.selectAll, onSelectAll)
                ReaderMenuAction(Icons.Default.Search, strings.lookUp, onLookUp)
            }
        }
    }
}

/** 選單的一格：圖示 + 標籤。原生 TextButton 已帶 M3 state layer，不再疊自繪波紋。 */
@Composable
private fun ReaderMenuAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(Space.s200)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = Space.s100)
        )
    }
}
