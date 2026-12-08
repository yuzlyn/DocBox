package com.yuzlyn.mdeditor.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.AppSurfaceFill
import com.yuzlyn.mdeditor.ui.theme.contentColorFor
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import com.yuzlyn.mdeditor.ui.component.pressRipple
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.AppText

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

/**
 * M3 Segmented List 分組外角/內角：
 * 外角 = shapes.large、內角 = shapes.extraSmall。
 * 首行外（頂）角、內（底）角；末行內（頂）角、外（底）角；中間行上下皆內角。
 */
internal fun segmentedShape(
    index: Int,
    size: Int,
    outer: CornerSize,
    inner: CornerSize
): RoundedCornerShape {
    val top = if (index == 0) outer else inner
    val bottom = if (index == size - 1) outer else inner
    return RoundedCornerShape(
        topStart = top,
        topEnd = top,
        bottomEnd = bottom,
        bottomStart = bottom
    )
}

/** 一行設定項：雙行高 72dp，無陰影，水波紋貼合該行分段圓角。 */
@Composable
internal fun SegmentedListItem(
    shape: RoundedCornerShape,
    row: SettingsRow
) {
    val interactionSource = remember { MutableInteractionSource() }
    val contentEnabled = row.enabled || !row.dimWhenDisabled
    // M3 的 `Surface(shape = shape, …)` 會把底色裁成該行自己的分段圓角；
    // Mochi 的 AppSurface 沒有 shape 參數（它刻意只畫底色、不改尺寸），
    // 所以圓角改由 `clip(shape)` 表達。clip 放在 padding/clickable 之前，
    // 裁剪範圍與原本 Surface 的 shape 完全一致，分段之間才咬得住。
    AppSurface(shape = shape,color = MochiTheme.colorScheme.surfaceContainerLow,modifier = Modifier
            .fillMaxWidth()
            // 原生 ripple 不受外層 clip 影響，改用自繪且依分段圓角裁切的波紋。
            .then(
                if (row.enabled) {
                    Modifier.pressRipple(interactionSource = interactionSource, shape = shape)
                } else {
                    Modifier
                }
            )
            .clickable(
                enabled = row.enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = row.onClick
            )) {
        Row(
            modifier = Modifier
                // 高度由內容撐開：長標題／長副標題會換行，固定 72dp 會被裁掉。
                // 平常維持 M3 雙行高度的觀感（72dp），內容更多時自己長高。
                .heightIn(min = Space.s900)
                .padding(horizontal = Space.s250, vertical = Space.s150),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s200)
        ) {
            MochiIonicon(
name = row.icon,
                contentDescription = null,
                modifier = Modifier.size(Space.s250),
                tint = if (contentEnabled) {
                    MochiTheme.colorScheme.onSurfaceVariant
                } else {
                    MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                }
)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    style = MochiTheme.textStyles.titleMedium,
                    color = if (contentEnabled) {
                        MochiTheme.colorScheme.onSurface
                    } else {
                        MochiTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    }
                )
                if (row.subtitle.isNotBlank()) {
                    Text(
                        text = row.subtitle,
                        style = MochiTheme.textStyles.bodySmall,
                        color = if (contentEnabled) {
                            MochiTheme.colorScheme.onSurfaceVariant
                        } else {
                            MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                        }
                    )
                }
            }
            row.trailing?.invoke()
            if (row.showChevron) {
                MochiIonicon(
name = AppIcons.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(Space.s250),
                    tint = if (contentEnabled) {
                    MochiTheme.colorScheme.onSurfaceVariant
                } else {
                    MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                }
)
            }
        }
    }
}

/** 一個分組：彩色小標籤 + Segmented List（行間距 2dp，無分割線）。 */
@Composable
internal fun SegmentedListGroup(
    title: String,
    rows: List<SettingsRow>
) {
    // Mochi 的 `AppShapes` 只暴露 `Shape`（連續曲率的 `MochiRoundedRectangle`），
    // 沒有 M3 `RoundedCornerShape.topStart` 那種「單邊角」表示法，而分段列表要的正是單邊角。
    // 這裡沿用 `AppShapes` 定義的同一組數值：外角 = large 20dp、內角 = extraSmall 4dp，
    // 半徑與改版前一致，分段之間才咬得住。
    val outer = CornerSize(20.dp)
    val inner = CornerSize(4.dp)
    Column(verticalArrangement = Arrangement.spacedBy(Space.s100)) {
        Text(
            text = title,
            style = MochiTheme.textStyles.labelLarge,
            color = MochiTheme.colorScheme.primary,
            modifier = Modifier.padding(start = Space.s200)
        )
        Column(verticalArrangement = Arrangement.spacedBy(Space.s25)) {
            rows.forEachIndexed { index, row ->
                // **必須給 key。**
                //
                // `SettingsRow` 是 data class，而它的 `onClick` / `trailing` 是 lambda：
                // 每次父層重組都會產生新的函式實例，於是 `rows` 每次都「不相等」。
                // 沒有 key 時，Compose 只能按位置復用，一行的按壓狀態（水波紋、
                // `pressRipple` 的動畫值）會被鄰居的狀態污染 —— 表現就是
                // 「點設定頁按鈕會卡一下」：按下瞬間整組重新組合，
                // 波紋剛開始畫就被打斷。
                //
                // 用 `icon + title` 當 key：同一組設定裡這兩者不會重複，
                // 而且與 `onClick` 無關，所以 lambda 換新也不會讓節點重建。
                key(row.icon, row.title) {
                    SegmentedListItem(
                        shape = segmentedShape(index, rows.size, outer, inner),
                        row = row
                    )
                }
            }
        }
    }
}

/**
 * 子頁面的互斥選項：Switch + 可換行文字。
 *
 * 已選項不能再被關成「零個選項」，所以整列與 Switch 都只在未選時回應開啟。
 * Switch 只顯示狀態，實際切換與動畫統一走整列，避免雙重反饋。
 *
 * **按壓回饋必須是自繪的 `pressRipple`，不能只寫裸 `clickable`。**
 * 裸 `clickable` 用的是 Compose 的預設 indication——一整塊平的黑色矩形，而且它是
 * 依節點邊界畫的、不跟圓角；這一行在分段列表裡是 `AppSurface(shape = …)` 的圓角列，
 * 按下去就會看到一個方塊壓在圓角上。形狀用與列一致的 12dp 圓角，
 * 並且與 `clickable` 共用同一個 `InteractionSource`、`indication = null`。
 */
@Composable
internal fun SettingsRadioRow(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = MochiTheme.shapes.large
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selected) {
                    // 已選項不接受操作，也不播放空反饋（AGENTS 第 15 條）。
                    Modifier
                } else {
                    Modifier.pressRipple(interactionSource = interactionSource, shape = shape)
                }
            )
            .clickable(
                enabled = !selected,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = Space.s150),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s200)
    ) {
        Box(modifier = Modifier.weight(1f)) { label() }
        // 已選項不接受操作，也不播放空反饋；外觀仍保持選中而不是禁用灰階
        //（所以刻意不傳 enabled = false：那會把開關畫成禁用色）。
        // Mochi 的 MochiSwitch 與 M3 一樣，onCheckedChange = null 即唯讀。
        MochiSwitch(
            checked = selected,
            onCheckedChange = if (selected) null else { _ -> onClick() }
        )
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
