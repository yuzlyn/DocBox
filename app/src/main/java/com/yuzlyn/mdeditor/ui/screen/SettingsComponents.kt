package com.yuzlyn.mdeditor.ui.screen

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.yuzlyn.mdeditor.ui.component.CARD_PRESSED_SCALE
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import com.yuzlyn.mdeditor.ui.theme.AppText
import com.yuzlyn.mdeditor.ui.theme.LocalCatppuccin
import com.yuzlyn.mdeditor.ui.theme.Space
import ui.feice.mochi.anim.mochiReduceMotion
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListLeadingStyle
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSectionHeader
import ui.feice.mochi.shape.rememberMochiAnimatedCornerShape
import ui.feice.mochi.theme.MochiTheme

/**
 * 單一設定行：前置圖標 + 標題 + 副標題 + 尾部裝飾。
 *
 * `icon` 是 Ionicons 的名字（見 [AppIcons]）而不是 `ImageVector`： Mochi 的圖示在執行期用名字解析，編譯期拿不到 `ImageVector` 常數。
 */
internal data class SettingsRow(
    val icon: String? = null,
    val title: String,
    val subtitle: String = "",
    val trailing: (@Composable () -> Unit)? = null,
    /** 開關類型的最後一行不需要「前往」的箭頭。 */
    val showChevron: Boolean = true,
    val checked: Boolean = false,
    val preview: (@Composable () -> Unit)? = null,
    /** 禁用時不接收點擊，也不播放按壓動畫；開關本身另有原生禁用樣式。 */
    val enabled: Boolean = true,
    /** 單選的目前項可關閉互動但保留正常選中色；真正禁用才降透明度。 */
    val dimWhenDisabled: Boolean = true,
    val onClick: () -> Unit,
)

internal data class SettingPosition(val first: Boolean = true, val last: Boolean = true)

@Composable
internal fun <T> List<T>.ForEachSetting(content: @Composable (SettingPosition, T) -> Unit) {
    forEachIndexed { index, item -> content(SettingPosition(index == 0, index == lastIndex), item) }
}

/** 互動由列內的按鈕或步進器處理，外層沿用設定分組的底色和圓角。 */
@Composable
internal fun Modifier.settingSurface(position: SettingPosition): Modifier =
    settingSurface(remember { MutableInteractionSource() }, position, enabled = false)

/** 點擊區保持固定。每列的底色、狀態層與內容在同一個 Mochi 圓角圖層內變形。 */
@Composable
private fun Modifier.settingSurface(
    interaction: MutableInteractionSource,
    position: SettingPosition,
    enabled: Boolean,
): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val reduce = mochiReduceMotion()
    val deform = enabled && pressed && !reduce
    val top = if (deform || position.first) Space.s200 else Space.s50
    val bottom = if (deform || position.last) Space.s200 else Space.s50
    val shape = rememberMochiAnimatedCornerShape(top, top, bottom, bottom, AppMotion.fastSpatial())
    val scale by
        animateFloatAsState(
            if (deform) CARD_PRESSED_SCALE else 1f,
            AppMotion.fastSpatial(),
            label = "settingPress",
        )
    val colors = MochiListDefaults.colors()
    val scheme = MochiTheme.colorScheme
    val base =
        when {
            LocalCatppuccin.current -> scheme.surfaceContainerLow
            scheme.isDark -> scheme.surfaceContainerHigh
            else -> scheme.surfaceContainer
        }
    val surface by
        animateColorAsState(
            if (enabled && (pressed || focused)) colors.highlight.compositeOver(base) else base,
            AppMotion.fastEffects(),
            label = "settingSurface",
        )
    return graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(shape)
        .background(surface)
        .heightIn(min = Space.s700)
}

@Composable
internal fun SegmentedListGroup(title: String?, rows: List<SettingsRow>) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.s25)) {
        if (!title.isNullOrBlank()) MochiListSectionHeader(title)
        rows.ForEachSetting { position, row ->
            key(row.icon, row.title) { SegmentedSettingRow(position, row) }
        }
    }
}

@Composable
internal fun SegmentedSettingRow(
    position: SettingPosition,
    row: SettingsRow,
    switchState: Boolean? = null,
    destructive: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val tap =
        (when {
                !row.enabled -> Modifier
                switchState != null ->
                    Modifier.toggleable(
                        switchState,
                        interaction,
                        indication = null,
                        role = Role.Switch,
                    ) {
                        row.onClick()
                    }
                else ->
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClick = row.onClick,
                    )
            })
            .semantics { if (row.checked) selected = true }
            .settingSurface(interaction, position, row.enabled)
    MochiListRow(
        title = row.title,
        modifier = tap,
        subtitle = row.subtitle.takeIf { it.isNotBlank() },
        leadingStyle = MochiListLeadingStyle.Symbol,
        leading =
            row.preview
                ?: if (row.icon == null) null
                else {
                    { MochiIonicon(name = row.icon, modifier = Modifier.size(Space.s250)) }
                },
        trailing = row.trailing,
        chevron = row.showChevron,
        checked = row.checked,
        destructive = destructive,
        enabled = row.enabled || !row.dimWhenDisabled,
    )
}

internal fun toggleRow(
    icon: String?,
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    allowOff: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
): SettingsRow {
    val interactive = enabled && (!checked || allowOff)
    return SettingsRow(
        icon = icon,
        title = title,
        showChevron = false,
        enabled = interactive,
        dimWhenDisabled = !enabled,
        trailing = {
            MochiSwitch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange.takeIf { interactive },
            )
        },
        onClick = { if (interactive) onCheckedChange(!checked) },
    )
}

/** 單選狀態與設定共用一個來源，避免快速切換或返回時延遲的工作寫回舊值。 */
@Composable
internal fun SettingsRadioRow(
    selected: Boolean,
    onClick: () -> Unit,
    position: SettingPosition = SettingPosition(),
    label: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    interactionSource = interaction,
                    indication = null,
                    onClick = { if (!selected) onClick() },
                )
                .settingSurface(interaction, position, !selected)
                .padding(horizontal = Space.s200, vertical = Space.s100),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s200),
    ) {
        Box(modifier = Modifier.weight(1f)) { label() }
        MochiSwitch(
            checked = selected,
            onCheckedChange = if (selected) null else { checked -> if (checked) onClick() },
        )
    }
}

/** 單選文字：選中項使用較高字重（emphasized）。 */
@Composable
internal fun RadioLabel(text: String, selected: Boolean) {
    // Mochi 的 `Text` 沒有 fontWeight，選中／未選中的字重差別改走 AppText。
    AppText(
        text = text,
        style =
            if (selected) {
                MochiTheme.textStyles.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
            } else {
                MochiTheme.textStyles.bodyLarge
            },
        color = MochiTheme.colorScheme.onSurface,
    )
}
