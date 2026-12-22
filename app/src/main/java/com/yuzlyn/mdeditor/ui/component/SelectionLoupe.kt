package com.yuzlyn.mdeditor.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.magnifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import ui.feice.mochi.anim.mochiReduceMotion

internal class SelectionLoupe {
    var active by mutableStateOf(false)
        private set

    var source by mutableStateOf(Offset.Unspecified)
        private set

    var bounds by mutableStateOf(IntSize.Zero)
    private var finger = Offset.Unspecified

    fun move(position: Offset) {
        finger = position
        if (active) source = position
    }

    fun start() {
        if (!finger.isSpecified) return
        source = finger
        active = true
    }

    fun end() {
        finger = Offset.Unspecified
        active = false
    }
}

internal fun Modifier.trackLoupe(loupe: SelectionLoupe) =
    pointerInput(loupe) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type == PointerType.Mouse) return@awaitEachGesture
            try {
                loupe.move(down.position)
                while (true) {
                    val change =
                        awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                    if (!change.pressed || change.id != down.id) break
                    loupe.move(change.position)
                }
            } finally {
                loupe.end()
            }
        }
    }

@Composable
internal fun Modifier.selectionLoupe(
    loupe: SelectionLoupe,
    vertical: Boolean,
    scrollTop: () -> Float = { 0f },
): Modifier {
    val reduced = mochiReduceMotion()
    val reveal = remember(loupe) { Animatable(0f) }
    val motion = AppMotion.fastSpatial<Float>()
    val active = loupe.active
    LaunchedEffect(active, reduced) {
        val target = if (active) 1f else 0f
        if (reduced) reveal.snapTo(target) else reveal.animateTo(target, motion)
    }
    val lens = if (vertical) DpSize(68.dp, 112.dp) else DpSize(124.dp, 64.dp)
    return onSizeChanged { loupe.bounds = it }
        .magnifier(
            sourceCenter = {
                if (active || reveal.value > 0.05f) loupe.source else Offset.Unspecified
            },
            magnifierCenter = {
                val point = loupe.source
                if (!point.isSpecified) Offset.Unspecified
                else {
                    val halfWidth = lens.width.toPx() / 2 + 4.dp.toPx()
                    val halfHeight = lens.height.toPx() / 2 + 4.dp.toPx()
                    val width = loupe.bounds.width.toFloat()
                    val height = loupe.bounds.height.toFloat()
                    val top = scrollTop()
                    val gap = 30.dp.toPx() + 12.dp.toPx() * reveal.value
                    val nearTop = point.y - top < 2 * halfHeight + gap
                    val side = vertical || nearTop
                    val left = point.x >= 2 * halfWidth + gap
                    val shift =
                        if (side && (left || width - point.x >= 2 * halfWidth + gap)) {
                            Offset((halfWidth + gap) * if (left) -1f else 1f, 0f)
                        } else {
                            Offset(0f, (halfHeight + gap) * if (nearTop) 1f else -1f)
                        }
                    Offset(
                        (point.x + shift.x).coerceIn(
                            halfWidth,
                            (width - halfWidth).coerceAtLeast(halfWidth),
                        ),
                        (point.y + shift.y).coerceIn(
                            top + halfHeight,
                            (height - halfHeight).coerceAtLeast(top + halfHeight),
                        ),
                    )
                }
            },
            zoom = 1.85f,
            size = lens,
            cornerRadius = 10.dp,
            elevation = 4.dp,
        )
}
