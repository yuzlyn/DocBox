package com.yuzlyn.mdeditor.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.appCardShape
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme

/** 搜尋結果與網站入口共用卡片。整張只有一個點擊區，錯誤說明不接收點擊。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchResultCard(
    title: String,
    detail: String = "",
    action: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val shape = appCardShape
    val tap =
        if (onClick == null) Modifier
        else {
            val inputMode = LocalInputModeManager.current
            val focusManager = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val resultFocus = remember { FocusRequester() }
            val interaction = remember { MutableInteractionSource() }
            Modifier.pressRipple(interactionSource = interaction, shape = shape)
                .focusRequester(resultFocus)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                    // 鍵盤模式下把焦點交給被選中的卡片，避免返回時又彈出輸入法。
                    keyboard?.hide()
                    if (inputMode.inputMode != InputMode.Keyboard || !resultFocus.requestFocus()) {
                        focusManager.clearFocus(force = true)
                    }
                    onClick()
                }
        }
    AppSurface(
        shape = shape,
        color = MochiTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().then(tap),
    ) {
        val inset = Modifier.fillMaxWidth().padding(Space.s200)
        if (action == null) {
            ResultText(
                title,
                detail,
                inset,
                maxDetailLines = if (onClick != null) 2 else Int.MAX_VALUE,
            )
        } else {
            // 大字或窄窗時，讓整個操作換到網址下方，不把兩邊的文字擠成半行。
            FlowRow(
                modifier = inset,
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(Space.s100),
            ) {
                ResultText(
                    title,
                    detail,
                    Modifier.align(Alignment.CenterVertically).padding(end = Space.s100),
                )
                Row(
                    modifier = Modifier.align(Alignment.CenterVertically),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.s100),
                ) {
                    Text(
                        action,
                        modifier = Modifier.weight(1f, fill = false),
                        style = MochiTheme.textStyles.bodyMedium,
                        color = MochiTheme.colorScheme.primary,
                    )
                    MochiIonicon(
                        AppIcons.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(Space.s200),
                        tint = MochiTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultText(
    title: String,
    detail: String,
    modifier: Modifier,
    maxDetailLines: Int = Int.MAX_VALUE,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.s100)) {
        Text(
            title,
            style = MochiTheme.textStyles.titleMedium,
            color = MochiTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (detail.isNotBlank()) {
            Text(
                detail,
                style = MochiTheme.textStyles.bodyMedium,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                maxLines = maxDetailLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
