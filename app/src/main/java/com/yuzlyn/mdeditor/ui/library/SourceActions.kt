package com.yuzlyn.mdeditor.ui.library

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.yuzlyn.mdeditor.ui.theme.Space
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiCounterText
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.LocalContentColor
import ui.feice.mochi.theme.LocalTextStyle

/** 同組按鈕依最長的文案等寬等高。依實際字級和可用寬度換行，保留每一顆的獨立按壓動畫。 */
@Composable
internal fun SourceActions(
    modifier: Modifier = Modifier,
    alignStart: Boolean = false,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier.fillMaxWidth()) { buttons, constraints ->
        val gap = Space.s100.roundToPx()
        val available = constraints.maxWidth
        val natural =
            buttons.maxOf { it.maxIntrinsicWidth(Constraints.Infinity) }.coerceAtMost(available)
        val gaps = gap * (buttons.size - 1)
        val slot = (available - gaps) / buttons.size
        // 先讓 Mochi 收窄內距、長標籤換行。每顆不足約八個全形字寬才改直排。
        val stacked = natural > slot && slot < 16.sp.toPx() * 8
        val width = if (stacked) natural else minOf(natural, slot)
        val height =
            buttons.maxOf { it.maxIntrinsicHeight(width) }.coerceAtLeast(Space.s600.roundToPx())
        val groupWidth = if (stacked) width else width * buttons.size + gaps
        val start = if (alignStart) 0 else (available - groupWidth) / 2
        val items = buttons.map { it.measure(Constraints.fixed(width, height)) }
        layout(available, if (stacked) height * items.size + gaps else height) {
            items.forEachIndexed { index, item ->
                if (stacked) item.placeRelative(start, index * (height + gap))
                else item.placeRelative(start + index * (width + gap), 0)
            }
        }
    }
}

@Composable
internal fun SourceActionButton(
    label: String,
    icon: String,
    primary: Boolean = true,
    enabled: Boolean = true,
    busy: Boolean = false,
    count: Int? = null,
    onClick: () -> Unit,
) {
    MochiButton(
        cornerRadius = Space.s125,
        onClick = onClick,
        enabled = enabled && !busy,
        style = if (primary) MochiButtonStyle.Filled else MochiButtonStyle.Tonal,
    ) {
        if (busy)
            MochiProgressRing(progress = null, size = Space.s250, color = LocalContentColor.current)
        else MochiIonicon(icon, contentDescription = null, modifier = Modifier.size(Space.s250))
        Text(label, maxLines = 4, style = LocalTextStyle.current.copy(textAlign = TextAlign.Center))
        if (count != null) MochiCounterText(value = count.toLong())
    }
}
