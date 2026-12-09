package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntOffset
import ui.feice.mochi.theme.MochiTheme

/**
 * 把 Mochi 的動效 token 轉成任意型別。
 *
 * `MochiTheme.motionScheme.fastSpatial` 這些 token 的靜態型別是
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

/**
 * 位置／尺寸與透明度／顏色用的動效 token，語義同 M3 的
 * `fastSpatialSpec()` / `defaultEffectsSpec()` 等六個。
 *
 * 六個值全部即時讀自 `MochiTheme.motionScheme`，所以換主題動效檔位時這裡自動跟著換，
 * 不需要在各畫面散落一份硬編碼的 spring 參數。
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

    /**
     * 清單項目換位（`Modifier.animateItem(placementSpec = …)`）專用。
     *
     * 這一條**刻意不從 `MochiTheme.motionScheme` 取**，而是用 Mochi 自己為
     * 延遲清單準備的那一組：`MochiLazyItemDefaults.placement`。它的實際值是
     * `spring(dampingRatio = 1.0f, stiffness = 1500f)`——**臨界阻尼，不過衝**。
     *
     * 為什麼不能借用 `defaultSpatial`：它是 `spring(dampingRatio = 0.8f, stiffness = 380f)`。
     * 兩個數都不適合換位：
     *
     * - **勁度 380 太軟。** 換位動輒跨好幾列（幾百 dp），軟彈簧要花很久才走完，
     *   途中那張卡會長時間壓在別的卡上面。實機上看到的就是「兩張筆記上下黏成
     *   一塊，過一會才分開」——其實是位移還沒走完，兩張卡在這段時間內重疊。
     *   `1500` 快得多，重疊的時間短到眼睛只讀成「換位」。
     * - **阻尼比 0.8 會過衝。** 位移越大，過衝量越大，卡片會先飛過目標再彈回來，
     *   在已經很擠的網格裡就是撞到隔壁那一張。
     *
     * 換位是「清單重新排版」的結果，不是使用者操作的回饋，本來就不該有回彈；
     * Mochi 壓成臨界阻尼正是這個意思。它仍然是 spatial spring（作用在位置、
     * 走 `IntOffset`），符合「位移用 spatial、顏色用 effects」的分工。
     *
     * **目前只有筆記本清單在用**（那一頁沒有排序，換位只發生在增刪）。
     * 筆記頁與書庫頁的「排序」是整份清單換順序，位移無論多快都會讓兩張卡在途中
     * 重疊，所以那兩頁顯式傳 `placementSpec = null`，排序的重播交給
     * 「重建整塊內容 + `Appear` 進場」那一套（見 `docs/CONVENTIONS.md`）。
     *
     * **數值是照抄 Mochi 的 `MochiLazyItemDefaults`，不是自己調的。**
     * 它在 0.3.0 是 `internal`（成員在 Kotlin 端不可見，實測
     * `Unresolved reference: fadeIn/placement` 會編譯失敗），所以拿不到那個物件，
     * 只能把它的值原樣搬過來：
     * `placement = spring(dampingRatio = 1f, stiffness = 1500f)`。
     * Mochi 哪天把這個物件開放（改成 public），應直接讀它，不要留第二份。
     */
    val placement: FiniteAnimationSpec<IntOffset>
        get() = spring(dampingRatio = 1f, stiffness = 1500f)
}
