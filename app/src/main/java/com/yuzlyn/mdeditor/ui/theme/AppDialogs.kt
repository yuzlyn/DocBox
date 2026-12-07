package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.MochiToastState

/**
 * `AlertDialog` 的替代。
 *
 * Mochi 有 `MochiDialog`，但它的 API 是 iOS 式「標題 + 訊息 + 一排膠囊按鈕」，
 * 而本專案的 `AlertDialog` 呼叫點有兩種完全不同的用法：
 *   1. 真的確認框（標題 + 文字 + 確定/取消）；
 *   2. **把自訂內容塞進對話框**（例如筆記開合浮層、字典查詢結果）——
 *      這種 `text = { Column { … } }` 塞了一整組自繪 UI，`MochiDialog` 的
 *      `content` 雖然也能放，但它會自己排標題與按鈕列，版面一定會被改寫。
 *
 * 為了讓第二種用法原樣通過，這裡用 Compose 的 `Dialog`（不是 material3 的）
 * 自繪外框：圓角、底紙、標題字級全部取自 Mochi，內容與按鈕由呼叫端決定。
 * 這樣兩種用法的呼叫形狀都保持不變。
 */
@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
) {
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(
                    color = MochiTheme.colorScheme.surfaceContainerHigh,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
                )
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            title?.invoke()
            text?.invoke()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
    }
}

/** 對話框底紙：Mochi 的 `surfaceContainerHigh`（比 surface 亮一階，與 MochiDialog 一致）。 */

/**
 * `SnackbarHostState` 的替代。
 *
 * 本專案的用法統一：`snackbarHostState.showSnackbar(message)` 放在協程裡，
 * 訊息顯示在 `SnackbarHost`。Mochi 的對應是 `MochiToastHost(MochiToastState)`，
 * 所以這裡把「host 狀態」包成一個同形狀的物件，`showSnackbar` 直接轉給 Mochi 的 toast。
 *
 * `showSnackbar` 原本是 suspend 且回傳 `SnackbarResult`；這裡保留 suspend
 * 與回傳值，讓呼叫端的 `LaunchedEffect { … }` 不必改寫。
 */
class AppSnackbarHostState internal constructor(
    internal val toast: ui.feice.mochi.basic.MochiToastState
) {
    suspend fun showSnackbar(
        message: String,
        actionLabel: String? = null,
        withDismissAction: Boolean = false,
        duration: Any? = null,
    ): AppSnackbarResult {
        toast.show(title = message)
        return AppSnackbarResult.Dismissed
    }
}

/** 對應 M3 的 `SnackbarResult`。 */
enum class AppSnackbarResult {
    Dismissed,
    ActionPerformed
}

/** 建立 `AppSnackbarHostState`。 */
@Composable
fun rememberAppSnackbarHostState(): AppSnackbarHostState {
    val toast = ui.feice.mochi.basic.rememberMochiToastState()
    return androidx.compose.runtime.remember(toast) { AppSnackbarHostState(toast) }
}

/** 顯示提示的 host。原本 `SnackbarHost(state)` 的呼叫點直接換成這個。 */
@Composable
fun AppSnackbarHost(
    hostState: AppSnackbarHostState,
    modifier: Modifier = Modifier,
) {
    ui.feice.mochi.basic.MochiToastHost(state = hostState.toast, modifier = modifier)
}
