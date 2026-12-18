package com.yuzlyn.mdeditor.ui.screen

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.yuzlyn.mdeditor.ui.component.pressRipple
import com.yuzlyn.mdeditor.ui.theme.AppText
import com.yuzlyn.mdeditor.ui.theme.Space
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListLeadingStyle
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.theme.MochiTheme

/**
 * 單一設定行：前置圖標 + 標題 + 副標題 + 尾部裝飾。
 *
 * `icon` 是 Ionicons 的名字（見 [AppIcons]）而不是 `ImageVector`：
 * Mochi 的圖示在執行期用名字解析，編譯期拿不到 `ImageVector` 常數。
 */
internal data class SettingsRow(
    val icon: String,
    val title: String,
    val subtitle: String = "",
    val trailing: (@Composable () -> Unit)? = null,
    /** 開關類型的最後一行不需要「前往」的箭頭。 */
    val showChevron: Boolean = true,
    /** 禁用時不接收點擊，也不播放按壓動畫；開關本身另有原生禁用樣式。 */
    val enabled: Boolean = true,
    /** 單選的目前項可關閉互動但保留正常選中色；真正禁用才降透明度。 */
    val dimWhenDisabled: Boolean = true,
    val onClick: () -> Unit
)

@Composable
internal fun SegmentedListGroup(title: String, rows: List<SettingsRow>) {
    MochiListSection(header = title) {
        rows.forEach { row ->
            key(row.icon, row.title) {
                MochiListRow(
                    title = row.title,
                    subtitle = row.subtitle.takeIf { it.isNotBlank() },
                    leadingStyle = MochiListLeadingStyle.Symbol,
                    leading = {
                        MochiIonicon(name = row.icon, modifier = Modifier.size(Space.s250))
                    },
                    trailing = row.trailing,
                    chevron = row.showChevron,
                    enabled = row.enabled || !row.dimWhenDisabled,
                    onClick = row.onClick.takeIf { row.enabled }
                )
            }
        }
    }
}

/** 單選狀態與設定共用一個來源，避免快速切換或返回時延遲的工作寫回舊值。 */
@Composable
internal fun SettingsRadioRow(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressRipple(interactionSource = interaction, shape = MochiTheme.shapes.large)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                interactionSource = interaction,
                indication = null,
                onClick = { if (!selected) onClick() }
            )
            .padding(vertical = Space.s150),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s200)
    ) {
        Box(modifier = Modifier.weight(1f)) { label() }
        MochiSwitch(checked = selected, onCheckedChange = null)
    }
}

/** 單選文字：選中項使用較高字重（emphasized）。 */
@Composable
internal fun RadioLabel(text: String, selected: Boolean) {
    // Mochi 的 `Text` 沒有 fontWeight，選中／未選中的字重差別改走 AppText。
    AppText(
        text = text,
        style = if (selected) {
            MochiTheme.textStyles.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
        } else {
            MochiTheme.textStyles.bodyLarge
        },
        color = MochiTheme.colorScheme.onSurface
    )
}
