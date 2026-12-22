package com.yuzlyn.mdeditor.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * 橫排的「一格一字」版面。
 *
 * 這套版面**不交給文字引擎決定位置**：文字引擎是按比例排的（中文 1em、英文 0.4em、 標點還不一定滿格），格子卻是等寬的；兩套座標系放一起，誤差一定逐字累積。
 * 直排之所以準，就是因為它自己算每一格。這裡把同一套做法搬到橫排：
 * 1. 把文字切成「原子」：一個漢字/標點/emoji 一格，一個英文單詞佔整數格；
 * 2. 自己決定每個原子落在第幾列第幾格；
 * 3. 畫的時候直接把它放在 `格號 × 格寬` 的位置，並在它佔的格子裡居中。
 *
 * 於是「字在格子中間」是擺上去的結果，不是算出來的。
 */
data class HAtom(
    val text: String,
    /** 在原始字串裡的 char 範圍。 */
    val start: Int,
    val end: Int,
    val row: Int,
    /** 這一列的第幾格（從 0 起）。 */
    val col: Int,
    /** 佔幾格（英文單詞可能佔多格）。 */
    val cells: Int,
)

class HCellLayout(
    val atoms: List<HAtom>,
    val rows: Int,
    val columns: Int,
    /** 每一列從哪個 char offset 開始；空行也記得住，游標才停得進去。 */
    val rowStarts: List<Int>,
) {
    fun caretPosition(offset: Int, cellPx: Float, rowPitch: Float = cellPx): Offset {
        val row =
            rowStarts.binarySearch(offset).let { if (it >= 0) it else (-it - 2).coerceAtLeast(0) }
        val atom =
            atoms
                .binarySearchBy(offset) { it.start }
                .let { atoms.getOrNull(if (it >= 0) it else -it - 2) }
        if (atom == null || atom.row != row) return Offset(0f, row * rowPitch)
        val within =
            if (offset >= atom.end) atom.cells
            else (offset - atom.start).coerceIn(0, atom.cells - 1)
        return Offset((atom.col + within) * cellPx, row * rowPitch)
    }

    fun offsetAt(x: Float, y: Float, cellPx: Float, rowPitch: Float = cellPx): Int {
        val row = floor(y / rowPitch).toInt().coerceIn(0, rows - 1)
        val col = (x / cellPx).roundToInt().coerceIn(0, columns)
        val start = rowStarts[row]
        val first = atoms.binarySearchBy(start) { it.start }
        if (first < 0) return start
        for (index in first until atoms.size) {
            val atom = atoms[index]
            if (atom.row != row) return atoms[index - 1].end
            if (col < atom.col + atom.cells) return atom.start + col - atom.col
        }
        return atoms.last().end
    }

    fun rangeAt(position: Offset, cellPx: Float, rowPitch: Float, wholeWord: Boolean): TextRange? {
        val row = floor(position.y / rowPitch).toInt().coerceIn(0, rows - 1)
        val column = floor(position.x / cellPx).toInt().coerceAtLeast(0)
        val first = atoms.binarySearchBy(rowStarts[row]) { it.start }
        if (first < 0) return null
        var index = first
        while (
            index < atoms.lastIndex && atoms[index + 1].row == row && atoms[index + 1].col <= column
        ) index++
        val atom = atoms[index]
        if (wholeWord || atom.cells == 1) return TextRange(atom.start, atom.end)
        val start = atom.start + (column - atom.col).coerceIn(0, atom.cells - 1)
        return TextRange(start, start + 1)
    }
}

/**
 * 切格並排成列。
 *
 * [columns] 是每一列能放幾格（由可用寬度決定）。換行只發生在原子邊界上： 中文一格一個原子，英文單詞整體換行，不會被劈成兩半。
 */
internal fun buildHCellLayout(text: String, columns: Int): HCellLayout {
    val safeColumns = columns.coerceAtLeast(1)
    val starts = graphemeStarts(text)
    val atoms = ArrayList<HAtom>(starts.size)
    val rowStarts = ArrayList<Int>()
    rowStarts.add(0)
    var row = 0
    var col = 0
    var i = 0
    while (i < starts.size - 1) {
        val from = starts[i]
        val to = starts[i + 1]
        val piece = text.substring(from, to)
        if (piece == "\n") {
            row++
            col = 0
            rowStarts.add(to)
            i++
            continue
        }
        var last = i
        if (piece.length == 1 && piece[0].isAsciiWordChar()) {
            while (last + 1 < starts.size - 1 && last - i + 1 < safeColumns) {
                val next = text.substring(starts[last + 1], starts[last + 2])
                if (next.length == 1 && next[0].isAsciiWordChar()) last++ else break
            }
        }
        val end = starts[last + 1]
        val whole = text.substring(from, end)
        val cells = last - i + 1
        if (col + cells > safeColumns) {
            row++
            col = 0
            rowStarts.add(from)
        }
        atoms.add(HAtom(whole, from, end, row, col, cells))
        col += cells
        i = last + 1
    }
    return HCellLayout(atoms, row + 1, safeColumns, rowStarts)
}

/**
 * 畫格線、字、選取與游標。
 *
 * 三個尺寸是分開的，不要混用：
 * - [cellPx]：**列距**（橫向一格多寬，比字身寬，字四周才有空隙）；
 * - [fontPx]：字身（1em）；
 * - [rowPitchPx]：**行距**，比格高多一點，行與行之間才有縫。
 */
@Composable
fun HorizontalCellText(
    layout: HCellLayout,
    cellPx: Float,
    fontPx: Float,
    style: TextStyle,
    textColor: Color,
    caretColor: Color,
    selectionColor: Color,
    guideColor: Color?,
    composing: Boolean,
    selection: TextRange,
    caretVisible: Boolean,
    rowPitchPx: Float,
    modifier: Modifier = Modifier,
    /** 外層的垂直捲動：只畫看得見的那幾列，長文捲動時不會逐格重畫。 */
    scrollState: ScrollState? = null,
    viewportHeightPx: Float = 0f,
    onTap: ((Int) -> Unit)? = null,
    onSelect: (TextRange) -> Unit = {},
    onSelectionEnd: (Offset) -> Unit = {},
) {
    // 動效 token 只能在組合期讀（MochiTheme.motionScheme 是 @Composable getter），
    // 先取成 val；協程與繪製回呼才拿得到同一份規格。
    val motionSpecFastSpatial = AppMotion.fastSpatial<Float>()

    // 點一下會短暫冒出「游標手柄」：淡入 → 停一下 → 淡出。
    // 透明度統一使用主題的 effects spring，不在排版元件內另寫時長與曲線。
    var handleTick by remember { mutableIntStateOf(0) }
    val handleAlpha = remember { Animatable(0f) }
    LaunchedEffect(handleTick) {
        if (handleTick == 0) return@LaunchedEffect
        handleAlpha.snapTo(0f)
        handleAlpha.animateTo(targetValue = 1f, animationSpec = motionSpecFastSpatial)
        delay(900)
        handleAlpha.animateTo(targetValue = 0f, animationSpec = motionSpecFastSpatial)
    }

    val ink = rememberGridInk(style)
    val target = layout.caretPosition(selection.end, cellPx, rowPitchPx)
    val cursor by rememberSmoothCaret(target, caretVisible && selection.collapsed, composing)
    val shape = LocalCaretSettings.current.shape

    val loupe = remember(layout) { SelectionLoupe() }
    val select by rememberUpdatedState(onSelect)
    val finish by rememberUpdatedState(onSelectionEnd)
    val haptic = LocalHapticFeedback.current
    Canvas(
        modifier =
            modifier
                .trackLoupe(loupe)
                .selectionLoupe(loupe, vertical = false) { scrollState?.value?.toFloat() ?: 0f }
                .then(
                    if (onTap != null) {
                        Modifier.pointerInput(layout, cellPx, rowPitchPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                val tapped =
                                    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                        val up =
                                            waitForUpOrCancellation()
                                                ?: return@withTimeoutOrNull false
                                        up.consume()
                                        handleTick++
                                        onTap(
                                            layout.offsetAt(
                                                up.position.x,
                                                up.position.y,
                                                cellPx,
                                                rowPitchPx,
                                            )
                                        )
                                        true
                                    }
                                if (tapped != null) return@awaitEachGesture
                                val anchor =
                                    layout.rangeAt(down.position, cellPx, rowPitchPx, true)
                                        ?: return@awaitEachGesture
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                loupe.start()
                                select(anchor)
                                var previous = anchor
                                while (true) {
                                    val change = awaitPointerEvent().changes.singleOrNull() ?: break
                                    if (change.id != down.id || change.isConsumed) break
                                    change.consume()
                                    if (!change.pressed) {
                                        finish(change.position)
                                        break
                                    }
                                    val focus =
                                        layout.rangeAt(change.position, cellPx, rowPitchPx, false)
                                            ?: continue
                                    val next =
                                        TextRange(
                                            minOf(anchor.min, focus.min),
                                            maxOf(anchor.max, focus.max),
                                        )
                                    if (next != previous) select(next)
                                    previous = next
                                }
                            }
                        }
                    } else {
                        Modifier
                    }
                )
    ) {
        val height = size.height
        // 只畫可見的列：讀 ScrollState 的值是在繪製階段，捲動只會重繪、不會重組。
        val firstRow =
            if (scrollState != null && viewportHeightPx > 0f) {
                (floor(scrollState.value / rowPitchPx).toInt() - 1).coerceAtLeast(0)
            } else {
                0
            }
        val firstAtom =
            layout.rowStarts.getOrNull(firstRow)?.let { start ->
                layout.atoms.binarySearchBy(start) { it.start }.let { if (it >= 0) it else -it - 1 }
            } ?: layout.atoms.size
        // 格線要鋪到畫布底端，而不是只鋪到最後一行字——空白稿紙也是紙。
        // 上限取「畫布裝得下幾列」與「可見範圍到第幾列」的較小值，長文捲動時才不會整份重畫。
        val rowsInCanvas = ceil(height / rowPitchPx).toInt()
        val lastRow =
            if (scrollState != null && viewportHeightPx > 0f) {
                (ceil((scrollState.value + viewportHeightPx) / rowPitchPx).toInt() + 1)
                    .coerceAtMost(rowsInCanvas)
            } else {
                rowsInCanvas
            }

        if (guideColor != null) {
            val path = Path()
            val right = layout.columns * cellPx
            for (row in firstRow..lastRow) {
                val top = row * rowPitchPx
                val bottom = top + cellPx
                if (bottom > height) break
                path.moveTo(0f, top)
                path.lineTo(right, top)
                path.moveTo(0f, bottom)
                path.lineTo(right, bottom)
                for (column in 0..layout.columns) {
                    val edge = column * cellPx
                    path.moveTo(edge, top)
                    path.lineTo(edge, bottom)
                }
            }
            drawPath(path, guideColor, style = Stroke(width = 0.8.dp.toPx()))
        }

        // 選取：逐字取真實位置，不會和字錯開。
        // 同時記下第一個與最後一個字的位置：作文格模式的原生手柄是透明的，
        // 沒有這兩條端點線，使用者只看得出「有底色」、看不出範圍到哪裡。
        if (selection.max > selection.min) {
            var firstLeft = Float.NaN
            var firstTop = 0f
            var lastRight = Float.NaN
            var lastBottom = 0f
            for (index in firstAtom until layout.atoms.size) {
                val atom = layout.atoms[index]
                if (atom.row > lastRow) break
                if (atom.end <= selection.min || atom.start >= selection.max) continue
                val from = (selection.min - atom.start).coerceIn(0, atom.end - atom.start)
                val to = (selection.max - atom.start).coerceIn(0, atom.end - atom.start)
                if (to <= from) continue
                val left = (atom.col + from.coerceAtMost(atom.cells)) * cellPx
                val right = (atom.col + to.coerceAtMost(atom.cells)) * cellPx
                val top = atom.row * rowPitchPx
                drawRect(
                    color = selectionColor,
                    topLeft = Offset(left, top),
                    size = Size(right - left, cellPx),
                )
                if (firstLeft.isNaN()) {
                    firstLeft = left
                    firstTop = top
                }
                lastRight = right
                lastBottom = top + cellPx
            }
            if (!firstLeft.isNaN() && !lastRight.isNaN()) {
                val stroke = 3.dp.toPx()
                drawLine(
                    color = caretColor,
                    start = Offset(firstLeft, firstTop),
                    end = Offset(firstLeft, firstTop + cellPx),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = caretColor,
                    start = Offset(lastRight, lastBottom - cellPx),
                    end = Offset(lastRight, lastBottom),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
        }

        for (index in firstAtom until layout.atoms.size) {
            val atom = layout.atoms[index]
            if (atom.row > lastRow) break
            for (slot in 0 until atom.cells) {
                val glyph = if (atom.cells == 1) atom.text else atom.text.substring(slot, slot + 1)
                ink.draw(
                    drawContext.canvas,
                    glyph,
                    (atom.col + slot + 0.5f) * cellPx,
                    atom.row * rowPitchPx + cellPx / 2f,
                    textColor,
                )
            }
        }

        val caret = cursor ?: return@Canvas
        val caretTop = caret.y + (cellPx - fontPx) / 2f
        val caretBottom = caretTop + fontPx
        drawEditorCaret(Offset(caret.x, caret.y), Size(cellPx, cellPx), caretColor, shape)

        // 游標手柄：一滴完整的水滴——尖端收在游標下端，往下是整圓的肚子。
        // 用一條連續的曲線畫（切線 + 圓弧），不是三角拼膠囊，邊緣才是順的。
        val handle = handleAlpha.value
        if (handle > 0.01f) {
            drawPath(
                path =
                    teardropPath(
                        tip = Offset(caret.x, caretBottom + 1.dp.toPx()),
                        radius = 8.dp.toPx(),
                        tipAngleDeg = -90f,
                    ),
                color = caretColor.copy(alpha = caretColor.alpha * handle),
            )
        }
    }
}

/**
 * 一滴水的形狀：尖端在 [tip]，肚子是一個半徑 [radius] 的圓。
 *
 * 尖端用「從外部點到圓的兩條切線」收邊（夾角由 asin(r/h) 決定）， 再沿圓弧繞過遠端——這樣尖端和圓身是連續的，不會像三角拼起來那樣有折角。 [tipAngleDeg] 是「圓心 →
 * 尖端」的方向：-90 表示尖端朝上（尖在水滴頂端），180 表示尖端朝左。
 */
internal fun teardropPath(tip: Offset, radius: Float, tipAngleDeg: Float): Path {
    val distance = radius * 1.35f
    val phi = Math.toRadians(tipAngleDeg.toDouble())
    val theta = Math.toRadians(Math.toDegrees(Math.asin((radius / distance).toDouble())).toDouble())
    val centerX = tip.x - (Math.cos(phi) * distance).toFloat()
    val centerY = tip.y - (Math.sin(phi) * distance).toFloat()
    val rect =
        androidx.compose.ui.geometry.Rect(
            centerX - radius,
            centerY - radius,
            centerX + radius,
            centerY + radius,
        )
    val startAngle = Math.toDegrees(phi + theta).toFloat()
    val sweep = 360f - Math.toDegrees(theta * 2).toFloat()
    return Path().apply {
        moveTo(tip.x, tip.y)
        arcTo(rect, startAngle, sweep, forceMoveTo = false)
        close()
    }
}

/** 列距（以字身為 1）：橫向一格比字身寬，字左右才有空隙。 對齊直排的欄寬感覺——直排是 1.72em 欄距，這裡取 1.3em 已經明顯鬆開， 再寬一行人放不下幾個字。 */
const val CELL_PITCH_EM = 1.3f

/** 行距（以字身為 1）：格高為 1.3em，多出來的 0.1em 就是每行下方的空隙。 */
const val ROW_PITCH_EM = 1.4f

/** 只把 ASCII 字母數字當成「可以連寫的單詞」；全角英文/中文一律各自佔一格。 */
private fun Char.isAsciiWordChar(): Boolean =
    this.code < 0x2E80 && (isLetterOrDigit() || this == '\'' || this == '-')
