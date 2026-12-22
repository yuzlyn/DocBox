package com.yuzlyn.mdeditor.ui.component

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

@Composable
internal fun rememberGridInk(style: TextStyle): GridInk {
    val typeface =
        LocalFontFamilyResolver.current
            .resolve(
                style.fontFamily,
                style.fontWeight ?: FontWeight.Normal,
                style.fontStyle ?: FontStyle.Normal,
            )
            .value as Typeface
    val size = with(LocalDensity.current) { style.fontSize.toPx() }
    return remember(typeface, size, style.fontFeatureSettings) {
        GridInk(typeface, size, style.fontFeatureSettings)
    }
}

internal class GridInk(typeface: Typeface, size: Float, features: String?) {
    private val paint =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            this.typeface = typeface
            textSize = size
            fontFeatureSettings = features
        }
    private val bounds =
        object : LruCache<String, Rect>(1024) {
            override fun create(key: String) =
                Rect().also { paint.getTextBounds(key, 0, key.length, it) }
        }
    val centerFromBaseline = bounds.get("國").exactCenterY()

    fun draw(
        canvas: Canvas,
        glyph: String,
        centerX: Float,
        centerY: Float,
        color: Color,
        strike: Boolean = false,
    ) {
        val box = bounds.get(glyph)
        if (box.isEmpty) return
        paint.color = color.toArgb()
        paint.isStrikeThruText = strike
        canvas.nativeCanvas.drawText(
            glyph,
            centerX - box.exactCenterX(),
            centerY - box.exactCenterY(),
            paint,
        )
    }
}
