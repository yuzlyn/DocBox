package com.yuzlyn.mdeditor.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import kotlin.math.max
import kotlin.math.sqrt
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import ui.feice.mochi.anim.mochiReduceMotion
import ui.feice.mochi.theme.MochiTheme

/**
 * 自繪按壓回縮與波紋。
 *
 * Material3 1.5 的 ripple 交給原生 RippleDrawable（RippleHostView）繪製， 外層 `Modifier.clip(shape)`
 * 裁不到它，按住卡片或底欄時四角會冒出方形遮罩。 這裡改成純 Compose 繪製，並在 draw 內用 shape 明確裁切， 遮罩形狀因此一定跟著元件圓角，不依賴外層 clip 是否生效。
 */
@Composable
fun Modifier.pressRipple(
    interactionSource: InteractionSource,
    shape: Shape,
    color: Color = MochiTheme.colorScheme.onSurface,
    pressedAlpha: Float = 0.1f,
    /** 回縮比例；卡片沿用較含蓄的預設。 */
    pressedScale: Float = PRESSED_SCALE,
): Modifier {
    val reduce = mochiReduceMotion()
    val scaleSpec = AppMotion.fastSpatial<Float>()
    val radiusSpec = AppMotion.defaultSpatial<Float>()
    val fade = AppMotion.fastEffects<Float>()
    val state = remember(interactionSource, reduce) { PressRippleState() }

    // drawWithContent 直接讀 Animatable 不一定會觸發重繪；把動畫值同步到
    // mutableFloatState，繪製階段訂閱的是明確的 snapshot state。
    //
    // **三條 `snapshotFlow` 合併成一條。**
    //
    // 每個帶 `pressRipple` 的元件原本會開 3 個常駐協程（alpha / radius / scale 各一），
    // 而這個 modifier 用在設定頁每一行、卡片瀑布流每一張、面板裡每一個按鈕上——
    // 一屏十幾個元件就是三十幾條常駐協程在監聽快照。
    // 滑動面板時這些協程隨重組反覆喚醒，正是「彈窗滑動卡頓」的主要來源。
    //
    // 合併後每個元件只有一條：在一個 `snapshotFlow` 裡同時讀三個值，
    // 任一個變動都只推一次快照，寫入也集中在同一幀。
    LaunchedEffect(state) {
        snapshotFlow { Triple(state.alpha.value, state.radius.value, state.scale.value) }
            .collect { (a, r, s) ->
                state.alphaDraw.floatValue = a
                state.radiusDraw.floatValue = r
                state.scaleDraw.floatValue = s
            }
    }
    LaunchedEffect(state) {
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    state.pressPosition.value = interaction.pressPosition
                    state.radius.snapTo(if (reduce) 1f else 0f)
                    state.alpha.snapTo(pressedAlpha)
                    if (!reduce) {
                        launch { state.scale.animateTo(pressedScale, scaleSpec) }
                        launch { state.radius.animateTo(1f, radiusSpec) }
                    }
                }
                is PressInteraction.Release,
                is PressInteraction.Cancel -> {
                    if (!reduce) launch { state.scale.animateTo(1f, scaleSpec) }
                    launch { state.alpha.animateTo(0f, fade) }
                }
            }
        }
    }

    return graphicsLayer {
            val scale = state.scaleDraw.floatValue
            scaleX = scale
            scaleY = scale
        }
        .drawWithContent {
            drawContent()
            val alpha = state.alphaDraw.floatValue
            if (alpha <= 0.001f || size.isEmpty()) return@drawWithContent
            val origin = state.pressPosition.value.takeIf { it != Offset.Unspecified } ?: center
            val dx = max(origin.x, size.width - origin.x)
            val dy = max(origin.y, size.height - origin.y)
            val reach = sqrt(dx * dx + dy * dy)
            // **裁切路径要缓存，不能每帧重建。**
            //
            // `shape.createOutline()` + `Path().apply { addOutline(...) }` 每帧都跑的话，
            // 每个带 `pressRipple` 的元件在按壓動畫期間都要重新走一次轮廓计算
            // （`MochiRoundedRectangle` 是连续曲率，轮廓点比普通圆角多得多）。
            // 设置页 14 行、卡片瀑布流一屏十几张，叠加起来就是使用者感觉到的「卡顿」。
            //
            // 缓存的失效条件只有两个：尺寸变了、形状换了。两者都由 `remember` 的 key 覆盖。
            val clip = state.clipPath(size, shape, layoutDirection, this)
            clipPath(clip) {
                drawCircle(
                    color = color.copy(alpha = alpha),
                    radius = reach * state.radiusDraw.floatValue,
                    center = origin,
                )
            }
        }
}

private class PressRippleState {
    val alpha = Animatable(0f)
    val radius = Animatable(0f)
    val scale = Animatable(1f)
    val alphaDraw = mutableFloatStateOf(0f)
    val radiusDraw = mutableFloatStateOf(0f)
    val scaleDraw = mutableFloatStateOf(1f)
    val pressPosition = mutableStateOf(Offset.Unspecified)

    // 上一帧算好的裁切路径，以及它对应的「尺寸 + 形状」。
    // 只在两者之一变化时重算，其余帧直接复用——见 `pressRipple` 里的说明。
    private var cachedSize: androidx.compose.ui.geometry.Size? = null
    private var cachedShape: Shape? = null
    private var cachedPath: Path? = null

    fun clipPath(
        size: androidx.compose.ui.geometry.Size,
        shape: Shape,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.graphics.drawscope.DrawScope,
    ): Path {
        val reusable = cachedPath
        if (reusable != null && cachedSize == size && cachedShape == shape) return reusable
        val path = reusable ?: Path()
        path.reset()
        path.addOutline(shape.createOutline(size, layoutDirection, density))
        cachedPath = path
        cachedSize = size
        cachedShape = shape
        return path
    }
}
