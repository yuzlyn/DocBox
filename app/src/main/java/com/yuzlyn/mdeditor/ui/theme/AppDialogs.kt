package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiDialogDefaults
import ui.feice.mochi.basic.MochiDialogScrollContent
import ui.feice.mochi.basic.MochiDialogScrollContentDefaults
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.theme.MochiTheme

/** 關閉時保留上一筆文案，讓 Mochi 播完收合動畫。動作只使用當下的資料。 */
@Composable
internal fun AppAlertDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    confirmLabel: String,
    message: String? = null,
    cancelLabel: String? = null,
    destructive: Boolean = false,
    onConfirm: () -> Unit = {},
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    var lastTitle by remember { mutableStateOf(title) }
    var lastMessage by remember { mutableStateOf(message) }
    if (visible)
        SideEffect {
            lastTitle = title
            lastMessage = message
        }
    val actions = buildList {
        if (cancelLabel != null) add(MochiDialogAction(cancelLabel, MochiDialogActionRole.Cancel))
        val role =
            if (destructive) MochiDialogActionRole.Destructive else MochiDialogActionRole.Primary
        add(MochiDialogAction(confirmLabel, role, onClick = onConfirm))
    }
    MochiDialog(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title = "",
        actions = actions.toImmutableList(),
        dismissOnOutsideTap = true,
    ) {
        // 矮視窗、鍵盤與大字級下，標題和表單一起捲動，操作列維持可見。
        val insets = WindowInsets.systemBars.union(WindowInsets.ime).asPaddingValues()
        val windowHeight =
            with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
        val available =
            windowHeight -
                insets.calculateTopPadding() -
                insets.calculateBottomPadding() -
                MochiDialogDefaults.ButtonHeight -
                MochiDialogDefaults.ButtonInset * 2 -
                32.dp
        MochiDialogScrollContent(
            maxHeight = available.coerceIn(32.dp, MochiDialogScrollContentDefaults.MaxHeight)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s150)) {
                Text(if (visible) title else lastTitle, style = MochiTheme.textStyles.navTitle)
                (if (visible) message else lastMessage)?.let {
                    Text(it, style = MochiTheme.textStyles.bodyLarge)
                }
                content?.invoke(this)
            }
        }
    }
}

/** 一般面板進入組合即開啟。編輯器需反轉收合動畫，由呼叫端控制自己的 state。 */
@Composable
internal fun AppSheet(
    onDismiss: () -> Unit,
    initial: MochiSheetDetent = MochiSheetDetent.Medium,
    controlledState: MochiSheetState? = null,
    content: @Composable ColumnScope.(MochiSheetState) -> Unit,
) {
    val state = controlledState ?: rememberMochiSheetState(initial = initial)
    if (controlledState == null) LaunchedEffect(state) { state.show() }
    // 鍵盤升降與停靠位置由 Mochi 統一處理，內容只需避開導覽列。
    MochiSheet(state = state, hideNavigationBar = false, onDismiss = onDismiss) { content(state) }
}

/**
 * `MochiSheet` 的面板本體：標題 + 內容，**自動避讓面板上方的圓角與抓握條**。
 *
 * 為什麼需要這一層：`MochiSheet` 的面板頂部圓角固定上限 48dp（半屏浮起時左右與上方各留 8dp，圓角取 `min(螢幕圓角 − 邊距, 48dp)`），而抓握條畫在 y =
 * 6…11dp 且**不佔排版**。 面板本體的內容 `ColumnScope` 沒有任何內縮， 所以「第一行寫 `padding(horizontal = 24.dp)`」的舊寫法會讓標題落在
 * (24, 0)——那個點到圓心 (48,48) 的距離是 53.7dp > 48dp，**整個標題的左半被圓角裁掉**， 而且還壓在抓握條底下。
 *
 * 內縮量取庫自己的同心公式：面板圓角 − 44dp（頂欄按鈕的一半），下限 12dp。 48dp 圓角時就是 26dp——按鈕的圓與面板的圓心同一個，內容也因此退到圓角內側。 26dp 在
 * 48dp 圓角下餘裕 16.9dp。
 *
 * 用法：
 *
 * ```
 * AppSheet(onDismiss = …) {
 *     AppSheetBody(title = strings.sortTitle) {
 *         // 內容：不要再自己 navigationBarsPadding（此處統一補足）、
 *         // 也不要再套 verticalScroll（這個函式已經套了）
 *     }
 * }
 * ```
 *
 * @param scroll `false` 用於內容自己就是 `LazyColumn` 的面板——`LazyColumn` 外面再包 `verticalScroll` 會直接拋
 *   `IllegalStateException`（無限高度約束）。此時清單自行套用 `appScrollPadding`。
 */
@Composable
fun AppSheetBody(
    title: String?,
    modifier: Modifier = Modifier,
    scroll: Boolean = true,
    titleStyle: TextStyle = MochiTheme.textStyles.titleLarge,
    spacing: Dp = Space.s150,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MochiTheme.colorScheme
    val scrolling = if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier =
                Modifier.widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .then(scrolling)
                    // 頂部留 48dp：面板圓角上限就是 48dp，抓握條佔掉最上面 11dp。
                    // 這個值不需要跟著半屏／全屏變——全屏那一檔圓角只會更小（貼到狀態列下方），
                    // 留 48dp 一定夠，且不會因為拖動換檔而讓內容跳位。
                    .padding(horizontal = AppSheetInset)
                    .padding(top = Space.s600)
                    .then(
                        if (scroll) Modifier.padding(appScrollPadding(bottom = Space.s300))
                        else Modifier
                    ),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            if (title != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = titleStyle,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    trailing?.invoke()
                }
            }
            content()
        }
    }
}

/**
 * 面板內容的左右內縮。
 *
 * 取庫的同心公式（面板圓角 − 44dp 的頂欄按鈕一半，下限 12dp）在 48dp 圓角下的結果 26dp。 形狀是**圓角**而不是硬內距的替代品：真正的保證來自 `MochiSheet`
 * 自己對面板輪廓的 `clip`，這裡只是讓內容不要貼著圓角走。
 */
private val AppSheetInset: Dp = 26.dp
