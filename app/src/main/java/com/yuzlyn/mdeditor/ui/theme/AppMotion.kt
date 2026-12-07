package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import ui.feice.mochi.theme.MochiTheme

/**
 * 把 Mochi 的動效 token 轉成任意型別。
 *
 * `AppMotion.fastSpatial<Float>()` 這些 token 的靜態型別是
 * `FiniteAnimationSpec<Float>`，但本專案有多處需要 `FiniteAnimationSpec<IntOffset>`
 * （頁面轉場的位移）或 `AnimationSpec<Color>`（底色過場）。M3 的 `MotionScheme`
 * 原本是泛型方法（`fastSpatialSpec<T>()`），換到 Mochi 之後 token 變成屬性，
 * 型別就固定成 `Float` 了。
 *
 * 這裡不是「另寫一套參數」：`SpringSpec` 的阻尼比與勁度是**型別無關**的兩個數，
 * 型別參數只影響可見性閾值。所以直接讀 Mochi token 的實際數值、用同一個 `spring()`
 * 重建一個目標型別的 spec，曲線一模一樣，回彈幅度與速度都不變。
 *
 * 顏色/透明度那種非彈簧的 spec 直接轉型回傳（它們本來就與型別無關）。
 */
@Suppress("UNCHECKED_CAST")
fun <T> FiniteAnimationSpec<Float>.asSpec(): FiniteAnimationSpec<T> =
    when (this) {
        is SpringSpec<*> -> spring<T>(
            dampingRatio = dampingRatio,
            stiffness = stiffness,
            visibilityThreshold = null,
        )
        else -> this as FiniteAnimationSpec<T>
    }

/** 位置／尺寸用的快彈簧，語義同 M3 的 `fastSpatialSpec()`。 */
object AppMotion {
    fun <T> fastSpatial(): FiniteAnimationSpec<T> =
        AppMotion.fastSpatial<Float>().asSpec()

    fun <T> defaultSpatial(): FiniteAnimationSpec<T> =
        AppMotion.defaultSpatial<Float>().asSpec()

    fun <T> slowSpatial(): FiniteAnimationSpec<T> =
        AppMotion.slowSpatial<Float>().asSpec()

    fun <T> fastEffects(): FiniteAnimationSpec<T> =
        AppMotion.fastEffects<Float>().asSpec()

    fun <T> defaultEffects(): FiniteAnimationSpec<T> =
        AppMotion.defaultEffects<Float>().asSpec()

    fun <T> slowEffects(): FiniteAnimationSpec<T> =
        AppMotion.slowEffects<Float>().asSpec()
}
