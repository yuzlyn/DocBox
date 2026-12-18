package com.yuzlyn.mdeditor.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.delay
import ui.feice.mochi.anim.mochiReduceMotion

@Composable
internal fun rememberSmoothCaret(target: Offset, visible: Boolean, immediate: Boolean): State<Offset?> {
    val active = visible && LocalWindowInfo.current.isWindowFocused
    val reduced = mochiReduceMotion()
    val position = remember(active, immediate, reduced) { Animatable(target, Offset.VectorConverter) }
    var lit by remember { mutableStateOf(true) }
    LaunchedEffect(position, target) {
        lit = true
        if (!active) return@LaunchedEffect
        if (immediate || reduced) position.snapTo(target)
        else position.animateTo(target, tween(110, easing = LinearOutSlowInEasing))
        while (!reduced) {
            delay(520)
            lit = !lit
        }
    }
    return remember(position) { derivedStateOf { if (active && lit) position.value else null } }
}
