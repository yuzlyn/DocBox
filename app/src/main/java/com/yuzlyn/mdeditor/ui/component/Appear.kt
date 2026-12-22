package com.yuzlyn.mdeditor.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import ui.feice.mochi.anim.mochiReduceMotion

internal const val APPEAR_ITEM_LIMIT = 16
internal const val APPEAR_WINDOW_MS = 180L

/** 首屏同步淡入。稍後捲入的項目直接顯示，文字與點擊位置保持固定。 */
@Composable
internal fun Appear(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val reduce = mochiReduceMotion()
    val fade = AppMotion.defaultEffects<Float>()
    val opacity = remember { Animatable(if (enabled && !reduce) 0f else 1f) }
    LaunchedEffect(reduce) {
        if (reduce) opacity.snapTo(1f) else if (opacity.value < 1f) opacity.animateTo(1f, fade)
    }
    Box(modifier.fillMaxWidth().graphicsLayer { alpha = opacity.value }) { content() }
}
