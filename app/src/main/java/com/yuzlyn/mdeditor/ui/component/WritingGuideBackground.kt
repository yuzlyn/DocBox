package com.yuzlyn.mdeditor.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.settings.WritingGuide

private const val LINE_ALPHA = 0.20f
private const val GRID_ALPHA = 0.16f

@Composable
internal fun RuledBackground(
    layout: TextLayoutResult,
    centerFromBaseline: Float,
    fallbackPitch: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        if (layout.lineCount == 0 || fallbackPitch <= 0f) return@Canvas
        val lineColor = color.copy(alpha = LINE_ALPHA)
        val stroke = 1.dp.toPx()
        var center = layout.getLineBaseline(0) + centerFromBaseline
        var pitch = fallbackPitch
        var line = 1
        while (center < size.height) {
            if (line < layout.lineCount) {
                val next = layout.getLineBaseline(line) + centerFromBaseline
                pitch = (next - center).takeIf { it > 0f } ?: fallbackPitch
            }
            val boundary = center + pitch / 2f
            drawLine(lineColor, Offset(0f, boundary), Offset(size.width, boundary), stroke)
            center += pitch
            line++
        }
    }
}

internal fun DrawScope.drawVerticalGuide(
    guide: WritingGuide,
    cellWidthPx: Float,
    rowHeightPx: Float,
    color: Color,
) {
    val stroke = 1.dp.toPx()
    if (guide == WritingGuide.RULED) {
        drawLine(
            color.copy(alpha = LINE_ALPHA),
            Offset(size.width, 0f),
            Offset(size.width, size.height),
            stroke,
        )
        return
    }
    if (guide != WritingGuide.GRID || rowHeightPx <= 0f) return
    val lineColor = color.copy(alpha = GRID_ALPHA)
    val left = (size.width - cellWidthPx * CELL_PITCH_EM) / 2f
    val right = size.width - left
    val bottom = (size.height / rowHeightPx).toInt() * rowHeightPx
    var row = 0
    while (row * rowHeightPx <= bottom) {
        val edge = row * rowHeightPx
        drawLine(lineColor, Offset(left, edge), Offset(right, edge), stroke * 0.8f)
        row++
    }
    drawLine(lineColor, Offset(left, 0f), Offset(left, bottom), stroke * 0.8f)
    drawLine(lineColor, Offset(right, 0f), Offset(right, bottom), stroke * 0.8f)
}
