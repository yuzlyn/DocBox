package com.yuzlyn.mdeditor.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.settings.CaretSettings
import com.yuzlyn.mdeditor.data.settings.CaretShape
import kotlinx.coroutines.delay
import ui.feice.mochi.anim.mochiReduceMotion

internal val LocalCaretSettings = compositionLocalOf { CaretSettings() }

internal fun DrawScope.drawEditorCaret(
    origin: Offset,
    cell: Size,
    color: Color,
    shape: CaretShape,
    vertical: Boolean = false,
) {
    val thickness = 1.5.dp.toPx()
    val width = cell.width.coerceAtLeast(thickness)
    val height = cell.height.coerceAtLeast(thickness)
    val left =
        if (vertical) origin.x
        else origin.x.coerceIn(0f, (size.width - thickness).coerceAtLeast(0f))
    val top = origin.y.coerceIn(0f, (size.height - thickness).coerceAtLeast(0f))
    val extent =
        Size(
            if (vertical) width else width.coerceAtMost(size.width - left),
            height.coerceAtMost(size.height - top),
        )
    if (shape == CaretShape.BAR || minOf(extent.width, extent.height) <= thickness * 2) {
        val bar = if (vertical) Size(width, thickness) else Size(thickness, extent.height)
        drawRect(color, Offset(left, top), bar)
        return
    }
    when (shape) {
        CaretShape.UNDERLINE ->
            if (vertical) {
                drawRect(
                    color,
                    Offset(left + width - thickness, top),
                    Size(thickness, extent.height),
                )
            } else {
                drawRect(
                    color,
                    Offset(left, top + extent.height - thickness),
                    Size(extent.width, thickness),
                )
            }
        CaretShape.FILLED -> drawRect(color.copy(alpha = 0.42f), Offset(left, top), extent)
        CaretShape.OUTLINE ->
            drawRect(
                color,
                Offset(left + thickness / 2, top + thickness / 2),
                Size(extent.width - thickness, extent.height - thickness),
                style = Stroke(thickness),
            )
        CaretShape.BAR -> Unit
    }
}

@Composable
internal fun rememberSmoothCaret(
    target: Offset,
    visible: Boolean,
    immediate: Boolean,
): State<Offset?> {
    val active = visible && LocalWindowInfo.current.isWindowFocused
    val caret = LocalCaretSettings.current
    val reduced = mochiReduceMotion()
    val position =
        remember(active, immediate, reduced) { Animatable(target, Offset.VectorConverter) }
    var lit by remember { mutableStateOf(true) }
    LaunchedEffect(position, target, caret) {
        lit = true
        if (!active) return@LaunchedEffect
        if (immediate || reduced || caret.duration == 0) position.snapTo(target)
        else position.animateTo(target, tween(caret.duration, easing = LinearOutSlowInEasing))
        while (caret.blink && !reduced && !immediate) {
            delay(520)
            lit = !lit
        }
    }
    return remember(position) { derivedStateOf { if (active && lit) position.value else null } }
}
