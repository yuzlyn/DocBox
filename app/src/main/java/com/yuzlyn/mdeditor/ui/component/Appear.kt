package com.yuzlyn.mdeditor.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import kotlinx.coroutines.delay

/** 進場錯開的步進；設定頁、說明頁、清單頁共用同一支。 */
internal const val APPEAR_STEP_MS = 32L

/**
 * 進場動效覆蓋的卡片數。
 *
 * 一屏的卡片量（手機 2 欄約 8 張、平板 4 欄約 16 張）都在這個範圍內；
 * 再多的話延遲會累積成「等半天才浮出來」，所以只播前這些張。
 */
internal const val APPEAR_ITEM_LIMIT = 16

/**
 * 進場動效的觀察窗。
 *
 * 超過這段時間才被組合出來的卡片（捲動、切換排序）直接顯示，不再重播。
 * 比最晚的起步時間（[APPEAR_MAX_STEPS] × [APPEAR_STEP_MS]）再多留一段彈簧時間。
 */
internal const val APPEAR_WINDOW_MS = 900L

/**
 * 錯開步數的上限。
 *
 * 卡片一多，第 30 張要等 1.3 秒才起步，看起來像壞掉。超過這個步數的一律同時起步，
 * 總時長因此封頂在 192ms + 一段彈簧。
 */
private const val APPEAR_MAX_STEPS = 6

/**
 * 進場動效：元素依 [index] 錯開起步，用帶回彈的 spatial spring 由下往上浮。
 *
 * 錯開的步進（預設 32ms）與上浮距離（24dp）是設計值——M3 有彈簧 token，
 * 但沒有規定列表要怎麼錯開，這兩項屬於本專案的排版決定。
 *
 * 三條視覺屬性共用同一個進度：[translationY] 與 [scale] 走 `fastSpatial` 彈簧，
 * 透明度夾在 0..1。透明度和位移共用進度是效能考量（一屏 16 張卡就少 16 條彈簧），
 * 夾住之後回彈只表現在位置與尺寸上，不會出現「先變透明再彈回來」的閃爍。
 *
 * 0.94→1 的尺寸變化來自 designbookmark 的 Expand card：卡片是「長出來」的，
 * 不是單純淡入；位移與尺寸用同一條曲線，兩者才不會各彈各的。
 *
 * @param enabled 給延遲列表用：只有「頁面剛進來那一屏」要播。清單是懶載入的，
 *   之後捲進來的項目若也重播，每滑一段就浮一次，比沒有動效更糟。
 *   這個值只在第一次組合時讀，之後改它不會補播或中斷。
 * @param modifier 套在外層 Box 上，用來把 `animateItem` 一起掛上去。
 */
@Composable
internal fun Appear(
    index: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    stepMillis: Long = APPEAR_STEP_MS,
    offset: Dp = 24.dp,
    content: @Composable () -> Unit
) {
    // `MochiTheme.motionScheme` 是 @Composable getter，只能在組合期讀；
    // 先取成 val，LaunchedEffect 的協程才拿得到同一份規格。
    val appearSpec: FiniteAnimationSpec<Float> = AppMotion.fastSpatial<Float>()
    val progress = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (!enabled) return@LaunchedEffect
        val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        if (scale == 0f) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        delay((index.coerceIn(0, APPEAR_MAX_STEPS) * stepMillis * scale).toLong())
        progress.animateTo(
            targetValue = 1f,
            // fast 對應「小元件」：卡片進場要跟手，等 default 的慢彈簧會讓錯開
            // 累積成一段拖尾；回彈幅度也只夠讓眼睛讀到「浮上來」。
            animationSpec = appearSpec
        )
    }
    // **這個元件只負責「進場」，排序重播是靠呼叫端把整塊內容重建。**
    //
    // 換排序時呼叫端用 `key(世代) { … }` 換掉整塊內容（連同 `enabled` 的來源
    // `notesEntrance` 一起），於是這裡的 `remember` 與那個 900ms 觀察窗全部重來
    // ——與「重新進這一頁」走的是完全同一條路徑。這樣排序的觀感必然等於進頁，
    // 不需要任何 `replayKey` 之類的第二套機制。
    //
    // **進場的位移與縮放只能是「最終位置的下方、比 1 小」，方向不可反。**
    // 由上往下掉（起點在最終位置之上）會衝出卡片自己的格子，在瀑布流裡
    // 直接蓋到隔壁那張，也會穿過頂欄——這兩點都是實機回報過的。
    // 現在這個方向（+offset → 0、0.94 → 1）讓動畫過程永遠不會超過最終狀態，
    // 所以重播期間任何一張卡都不可能壓到鄰居。
    //
    // **`enabled == false` 時必須完全沒有動畫殘留。**
    // `remember { Animatable(if (enabled) 0f else 1f) }` 只在**第一次組合**時讀
    // `enabled`；之後捲進來的項目若也從 0 開始播，`translationY` 會大於 0，
    // 在 8dp 行距的瀑布流裡每一張都壓住下鄰。這道保險讓進度直接算成 1。
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val p = if (enabled) progress.value.coerceIn(0f, 1f) else 1f
                alpha = p
                translationY = (1f - p) * offset.toPx()
                val grow = 0.94f + 0.06f * p
                scaleX = grow
                scaleY = grow
            }
    ) {
        content()
    }
}
