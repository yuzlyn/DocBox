package com.yuzlyn.mdeditor.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiEditMenu
import ui.feice.mochi.basic.MochiEditMenuItem

@Composable
fun ReaderSelectionMenu(
    selection: ReaderSelection,
    origin: Offset,
    onClear: () -> Unit,
    onCopy: () -> Unit,
    onSelectAll: () -> Unit,
    onLookUp: () -> Unit,
) {
    val strings = LocalAppStrings.current
    // Mochi 點選動作後也會要求收起。全選和查詞仍需保留 Range，由各動作決定何時清除。
    BackHandler(onBack = onClear)
    MochiEditMenu(
        visible = true,
        anchorBoundsInWindow = selection.bounds.translate(origin),
        items =
            persistentListOf(
                MochiEditMenuItem(strings.copySelection, onClick = onCopy),
                MochiEditMenuItem(strings.selectAll, onClick = onSelectAll),
                MochiEditMenuItem(strings.lookUp, onClick = onLookUp),
            ),
        onDismissRequest = {},
        dismissOnBack = false,
        dismissOnOutsideTap = false, // WebView 處理拖曳把手與點空白取消。
    )
}
