package com.yuzlyn.mdeditor.ui.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * 「被点开的那张卡片在屏幕上的位置」——笔记打开／关闭转场要用的唯一一项几何信息。
 *
 * 为什么需要它：使用者要的是「从卡片放大打开、返回时缩回**那一张**卡片」。
 * 要做到这件事，转场必须知道被点的是哪一张、它在窗口里的矩形；只看目的地
 * （`NoteEditor(noteId)`）拿不到，因为那张卡片属于上一层的瀑布流。
 *
 * 刻意只存一个 `Rect`，不存 ViewModel、不存组合对象：
 *  - 它是纯几何，进程重建后丢失也只是退回普通转场，不会崩；
 *  - 跨 NavDisplay 场景传值时不需要任何引用，避免「持有已释放图层」这类问题。
 */
class CardOpenState {
    /**
     * 本次被点开的卡片矩形（窗口坐标，像素）。
     *
     * `null` 表示「这次打开跟某张卡片无关」——例如从搜索结果、统计页、
     * 新建笔记对话框直接进编辑器。转场遇到 `null` 就退回原本的横向推入，
     * 行为与改版前完全一致。
     */
    var bounds by mutableStateOf<Rect?>(null)
        private set

    /**
     * 记下卡片的窗口矩形，打开与关闭两个方向共用同一个值。
     *
     * `null` 表示「这次打开没有卡片起点」——从搜索页、统计页打开时就是这种。
     * 不能写成「有矩形才记、没矩形就不动」：先点卡片 A 打开、返回、再从搜索页
     * 打开别的笔记时，旧的矩形还留着，那一页就会莫名其妙从 A 的位置长出来。
     * 每次打开都必须明确地覆盖成「有」或「没有」。
     */
    fun capture(rect: Rect?) {
        bounds = rect
    }
}

/**
 * 持续记录这一张卡片当前的窗口矩形。
 *
 * 为什么用 `onGloballyPositioned` 而不是在点击回调里量：卡片在瀑布流里会被滚动、
 * 被多列布局重新摆放，只有每次布局完成时读到的才是它**此刻**的位置；
 * 点击那一刻再量已经进入转场，坐标可能因为滚动而失效。
 *
 * 返回的 lambda 读「这张卡最后一次布局的位置」，交给点击回调去 `capture`——
 * 这样滚动时每张卡都在更新自己那份坐标，但**只有被点的那一张**会成为起点。
 *
 * @param onMeasured 每次布局后回调，参数是窗口矩形；调用端负责用 remember 存住。
 */
fun Modifier.trackCardBounds(onMeasured: (Rect) -> Unit): Modifier =
    this.onGloballyPositioned { coords ->
        // 离屏（被懒加载回收）会拿到零矩形，记下去会让「从卡片打开」变成
        // 「从一个点打开」——所以只在确实附着、且面积为正时更新。
        if (coords.isAttached) {
            val rect = coords.boundsInWindow()
            if (rect.width > 0f && rect.height > 0f) onMeasured(rect)
        }
    }
