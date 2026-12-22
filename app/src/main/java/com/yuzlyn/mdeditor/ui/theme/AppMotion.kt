package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import ui.feice.mochi.anim.MochiMotion
import ui.feice.mochi.anim.MochiMotionTokens
import ui.feice.mochi.anim.MochiMotions
import ui.feice.mochi.theme.MochiMotionScheme
import ui.feice.mochi.theme.MochiTheme

// 頻繁操作快速落定，導覽保留方向感。動效關閉時仍顯示最終的按壓、選取狀態。
internal val standardMotion =
    MochiMotionScheme(
        fastSpatial = MochiMotionTokens.QuickSettle,
        defaultSpatial = MochiMotionTokens.Settle,
        slowSpatial = MochiMotionTokens.Page,
        fastEffects = MochiMotionTokens.FadeOut,
        defaultEffects = MochiMotionTokens.Fade,
        slowEffects = tween(180),
        menu = MochiMotions.appleSpring("DocBox", 0.28f, 0f),
    )

internal val reducedMotion =
    MochiMotionScheme(
        fastSpatial = snap(),
        defaultSpatial = snap(),
        slowSpatial = snap(),
        fastEffects = snap(),
        defaultEffects = snap(),
        slowEffects = snap(),
        menu = MochiMotion("Reduced", snap(), snap(), snap(), snap()),
    )

/**
 * 把 Mochi 的動效 token 轉成任意型別。
 *
 * `MochiTheme.motionScheme.fastSpatial` 這些 token 的靜態型別是 `FiniteAnimationSpec<Float>`，但本專案有多處需要
 * `FiniteAnimationSpec<IntOffset>` （頁面轉場的位移）或 `AnimationSpec<Color>`（底色過場）。M3 的 `MotionScheme`
 * 原本是泛型方法（`fastSpatialSpec<T>()`），換到 Mochi 之後 token 變成屬性， 型別就固定成 `Float` 了。
 *
 * 這裡不是「另寫一套參數」：`SpringSpec` 的阻尼比與勁度是**型別無關**的兩個數， 型別參數只影響可見性閾值。所以直接讀 Mochi token 的實際數值、用同一個
 * `spring()` 重建一個目標型別的 spec，曲線一模一樣，回彈幅度與速度都不變。
 *
 * 顏色/透明度那種非彈簧的 spec 直接轉型回傳（它們本來就與型別無關）。
 */
@Suppress("UNCHECKED_CAST")
fun <T> FiniteAnimationSpec<Float>.asSpec(): FiniteAnimationSpec<T> =
    when (this) {
        is SpringSpec<*> ->
            spring<T>(
                dampingRatio = dampingRatio,
                stiffness = stiffness,
                visibilityThreshold = null,
            )
        else -> this as FiniteAnimationSpec<T>
    }

/**
 * 位置／尺寸與透明度／顏色用的動效 token，語義同 M3 的 `fastSpatialSpec()` / `defaultEffectsSpec()` 等六個。
 *
 * 六個值全部即時讀自 `MochiTheme.motionScheme`，所以換主題動效檔位時這裡自動跟著換， 不需要在各畫面散落一份硬編碼的 spring 參數。
 */
object AppMotion {
    @Suppress("UNCHECKED_CAST")
    @Composable
    fun <T> fastSpatial(): FiniteAnimationSpec<T> =
        (MochiTheme.motionScheme.fastSpatial as FiniteAnimationSpec<Float>).asSpec()

    @Suppress("UNCHECKED_CAST")
    @Composable
    fun <T> defaultSpatial(): FiniteAnimationSpec<T> =
        (MochiTheme.motionScheme.defaultSpatial as FiniteAnimationSpec<Float>).asSpec()

    @Suppress("UNCHECKED_CAST")
    @Composable
    fun <T> slowSpatial(): FiniteAnimationSpec<T> =
        (MochiTheme.motionScheme.slowSpatial as FiniteAnimationSpec<Float>).asSpec()

    @Suppress("UNCHECKED_CAST")
    @Composable
    fun <T> fastEffects(): FiniteAnimationSpec<T> =
        (MochiTheme.motionScheme.fastEffects as FiniteAnimationSpec<Float>).asSpec()

    @Suppress("UNCHECKED_CAST")
    @Composable
    fun <T> defaultEffects(): FiniteAnimationSpec<T> =
        (MochiTheme.motionScheme.defaultEffects as FiniteAnimationSpec<Float>).asSpec()

    @Suppress("UNCHECKED_CAST")
    @Composable
    fun <T> slowEffects(): FiniteAnimationSpec<T> =
        (MochiTheme.motionScheme.slowEffects as FiniteAnimationSpec<Float>).asSpec()
}
