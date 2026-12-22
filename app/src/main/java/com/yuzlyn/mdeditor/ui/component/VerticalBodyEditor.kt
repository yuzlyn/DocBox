package com.yuzlyn.mdeditor.ui.component

import android.content.ClipData
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuzlyn.mdeditor.data.note.TaskLine
import com.yuzlyn.mdeditor.data.note.TaskLines
import com.yuzlyn.mdeditor.data.settings.WritingGuide
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.AppTextButton
import com.yuzlyn.mdeditor.ui.theme.Space
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import ui.feice.mochi.basic.Text
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.theme.MochiTheme

/**
 * 每一欄的字元範圍，以及「字元索引 → (欄, 列)」的反查表。
 *
 * 直排的換行規則是：一欄由上往下填滿 [rows] 個字就換到左邊下一欄； 原文的 '\n' 也直接換欄，等同段落另起一行。
 *
 * 「字」的單位是 grapheme cluster（見 [graphemeStarts]），不是 UTF-16 字元： emoji 佔兩個 char，若照 char 逐個排，一個 😀
 * 會被拆成上下兩格、變成兩個方塊。
 */
internal class VerticalColumns(
    val starts: IntArray,
    val ends: IntArray,
    val columnOf: IntArray,
    val rowOf: IntArray,
    /** 每一欄要顯示的行號（1 起算）；0 表示這一欄是上一行折過來的續欄，不標號。 */
    val lineOf: IntArray,
    /** 每一欄從第幾個「字」開始、到第幾個結束（格索引，不是 char 索引）。 */
    val cellStarts: IntArray = IntArray(starts.size),
    val cellEnds: IntArray = IntArray(starts.size),
    /** 全篇的「字」邊界（char offset）；最後一個等於 text.length。 */
    val cells: IntArray = intArrayOf(0),
) {
    val count: Int
        get() = starts.size

    /** 這一欄有幾個字格（＝要畫幾列）。 */
    fun rowsOf(index: Int): Int =
        (cellEnds.getOrElse(index) { 0 } - cellStarts.getOrElse(index) { 0 }).coerceAtLeast(0)

    /**
     * 這一欄帶待辦樣式的文字。
     *
     * 與 [columnText] 同樣是「一字一行」，只是把待辦語法（`- ` 與 `[ ]`）標成透明、 把已勾選那行標成灰字加刪除線。字數與換行都沒變，所以字格與分欄完全不受影響。
     */
    fun columnAnnotated(
        text: String,
        index: Int,
        tasks: List<TaskLine>,
        checkedInk: Color,
    ): AnnotatedString {
        val from = cellStarts.getOrElse(index) { 0 }
        val to = cellEnds.getOrElse(index) { 0 }
        if (to <= from || tasks.isEmpty()) return AnnotatedString(columnText(text, index))
        // 換行必定另起一欄，所以整欄只需查一次待辦。
        val task =
            TaskLines.at(tasks, cells[from]) ?: return AnnotatedString(columnText(text, index))
        return buildAnnotatedString {
            for (cell in from until to) {
                if (cell > from) append('\n')
                val start = cells.getOrElse(cell) { text.length }.coerceIn(0, text.length)
                val end = cells.getOrElse(cell + 1) { text.length }.coerceIn(0, text.length)
                val at = length
                if (end > start) append(text, start, end)
                when {
                    start < task.boxEnd ->
                        addStyle(SpanStyle(color = Color.Transparent), at, length)
                    task.checked ->
                        addStyle(
                            SpanStyle(
                                color = checkedInk,
                                textDecoration = TextDecoration.LineThrough,
                            ),
                            at,
                            length,
                        )
                }
            }
        }
    }

    /** 這一欄裡有方框就回（列、那一行待辦、是否已勾選），沒有回 null。 */
    fun markerIn(index: Int, tasks: List<TaskLine>): Triple<Int, TaskLine, Boolean>? {
        if (tasks.isEmpty()) return null
        val from = cellStarts.getOrElse(index) { 0 }
        val to = cellEnds.getOrElse(index) { 0 }
        if (to <= from) return null
        val task = TaskLines.at(tasks, cells[from]) ?: return null
        val cell = cells.binarySearch(task.boxStart, fromIndex = from, toIndex = to)
        return if (cell >= 0) Triple(cell - from, task, task.checked) else null
    }

    /** 把第 [index] 欄的內容組成「每字一行」的字串；一個 emoji 就是一格。 */
    fun columnText(text: String, index: Int): String {
        val from = cellStarts.getOrElse(index) { 0 }
        val to = cellEnds.getOrElse(index) { 0 }
        if (to <= from) return ""
        return buildString {
            for (cell in from until to) {
                if (cell > from) append('\n')
                val cellStart = cells.getOrElse(cell) { text.length }.coerceIn(0, text.length)
                val cellEnd = cells.getOrElse(cell + 1) { text.length }.coerceIn(0, text.length)
                if (cellEnd > cellStart) append(text, cellStart, cellEnd)
            }
        }
    }
}

/** 直排字距（字送り），以字級為單位。 1.2em 只留一點呼吸感；再大就會鬆散、像逐字拆開。 */
internal const val CHAR_ADVANCE_EM = 1.2f

/** 直排列距（行送り），以字級為單位。 一定要明顯大於字距，欄才不會黏在一起；1.72em 約等於 0.7 個字的欄間。 */
internal const val COLUMN_PITCH_EM = 1.72f

/** 行首禁則：不能出現在一欄開頭的字元（收尾標點、後引號、後括號等）。 */
private const val LINE_START_FORBIDDEN = "。，、．,；：？！!?）］｝〕〉》」』】〙〗〛ーヽヾゝゞ々～…‥・%‰℃"

/** 行末禁則：不能留在欄尾的字元（前引號、前括號等）。 */
private const val LINE_END_FORBIDDEN = "（［｛〔〈《「『【〘〖〚([{"

/** 在 [index] 前面斷行是否可以；用來做避頭尾，不讓標點落在欄首。 */
internal fun canBreakBefore(text: String, index: Int): Boolean {
    if (index <= 0 || index >= text.length) return true
    if (text[index] in LINE_START_FORBIDDEN) return false
    if (text[index - 1] in LINE_END_FORBIDDEN) return false
    return true
}

/**
 * 把文字切成「字」的邊界（char offset），最後一個元素固定是 text.length。
 *
 * 用 [java.text.BreakIterator] 的字元模式：它認得代理對（emoji）、組合字、 膚色修飾與 ZWJ 串接，切出來的每一格都能獨立畫成一個字。 沒有這一步，emoji
 * 在直排裡會被拆成兩個半個代理，顯示成兩個方塊。
 */
internal fun graphemeStarts(text: String): IntArray {
    if (text.isEmpty()) return intArrayOf(0)
    val breaker = java.text.BreakIterator.getCharacterInstance()
    breaker.setText(text)
    val bounds = ArrayList<Int>(text.length)
    var index = breaker.first()
    while (index != java.text.BreakIterator.DONE) {
        if (index >= 0 && index <= text.length) bounds.add(index)
        index = breaker.next()
    }
    if (bounds.isEmpty() || bounds[0] != 0) bounds.add(0, 0)
    if (bounds.last() != text.length) bounds.add(text.length)
    return bounds.toIntArray()
}

/**
 * 量一次真正的行距（兩行的基線差），也就是字格真正的高度。
 *
 * Compose 的 `lineHeight` 只是「建議值」：字型的 ascent/descent 比它大時，每一行照字型算，
 * 行框就會比字格高一點。格線若照要求值畫，偏差會隨行數累積——直排看起來就是 游標越往下越貼字、最後壓在字身上。用同一套 style 量兩行取基線差， 畫的跟量的才會永遠一致。
 */
internal fun measuredLineAdvance(measurer: TextMeasurer, style: TextStyle): Float? {
    val layout = measurer.measure("字\n字", style = style, softWrap = false, maxLines = 2)
    if (layout.lineCount < 2) return null
    val advance = layout.getLineBaseline(1) - layout.getLineBaseline(0)
    return advance.takeIf { it.isFinite() && it > 0f }
}

/**
 * 點擊落在哪：文字位移，以及這次點擊是不是指在「行尾」。
 *
 * 直排的插入點只有一套：某一欄欄尾與下一欄欄首是同一個 offset， 但畫面上有兩個可以擺游標的位置。只有點擊的當下知道使用者指的是哪一個， 所以 [atTail] 要跟著 offset
 * 一起回傳，由呼叫端決定游標畫在哪一側。
 */
internal data class TapCaret(val offset: Int, val atTail: Boolean)

/** 點擊當下指在行尾的那個 offset；-1 表示沒有這個提示。 */
private const val NO_TAIL_CARET = -1

/** 重排前游標所在欄的螢幕位置；重排後用它把畫面滑回原處。 */
private data class ReflowAnchor(
    /** 游標那一欄在視窗內的起始 x；那一欄不在畫面上時是 null。 */
    val caretScreenX: Int?,
    /** 重排前的列數；列數沒變就不必還原。 */
    val rows: Int,
)

/**
 * 把 [index] 這一欄放到「距離視窗起始邊 [screenX]」的位置。
 *
 * `scrollToItem` 的 scrollOffset 是「往版面起點推」的量，跟 `visibleItemsInfo.offset` 反向；
 * 反向版面（reverseLayout）下這個公約很容易搞反，所以放完之後量一次實際位置再補正， 公約相反時改用反號再放一次——寧可多量一次，也不要畫面跳到別處。
 */
private suspend fun alignColumn(
    listState: LazyListState,
    index: Int,
    screenX: Int?,
    columnWidthPx: Float,
) {
    if (screenX == null) {
        listState.animateScrollToItem(index)
        return
    }
    listState.scrollToItem(index, -screenX)
    var now = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.offset
    if (now == null) {
        listState.scrollToItem(index, screenX)
        now = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.offset
    }
    when {
        now == null -> listState.scrollToItem(index, 0)
        abs(now - screenX) > columnWidthPx -> listState.scrollBy((now - screenX).toFloat())
    }
}

/**
 * 點在某一欄的 [y]（相對於文字頂端）→ 游標應該落在哪個 char offset、是不是指在行尾。
 *
 * 這裡有三個都不能省的細節：
 * 1. **用字格換算，不是用 char**。舊版是 `start + row`，在含 emoji 的欄裡 row 是列號、卻被當成字元位移，游標會正好落進代理對中間； 接下來打一個字就把那個
 *    emoji 拆成兩個半字，畫面上就是兩個問號。
 * 2. **點在字格下半部要放到該字之後**。否則點最後一個字時游標只會跑到它前面， 看起來就是「點不到最後一個字，只選到前一個」。
 * 3. **落點要夾在這一欄的字格範圍內**。點在文字下方的空白時 row 會遠大於這一欄的 字數，若只夾住字格卻沒夾住 +1，游標會衝過欄尾、跑到下一欄中間去。
 */
internal fun caretForTap(
    columns: VerticalColumns,
    column: Int,
    y: Float,
    cellHeight: Float,
    textLength: Int,
): TapCaret {
    if (columns.count == 0) return TapCaret(0, false)
    val index = column.coerceIn(0, columns.count - 1)
    val safeHeight = if (cellHeight > 0f) cellHeight else 1f
    val row = floor(y / safeHeight).toInt().coerceAtLeast(0)
    val within = y - row * safeHeight
    val startCell = columns.cellStarts.getOrElse(index) { 0 }
    val endCell = columns.cellEnds.getOrElse(index) { startCell }
    val cell = (startCell + row).coerceIn(startCell, endCell)
    val pastHalf = within > safeHeight / 2f
    val target = (cell + if (pastHalf) 1 else 0).coerceIn(startCell, endCell)
    val offset = columns.cells.getOrElse(target) { textLength }.coerceIn(0, textLength)
    // 落點在欄尾＝指在行尾（含「點在最後一個字的下半部」與「點在整欄文字下方」）。
    val atTail = endCell > startCell && target >= endCell
    return TapCaret(offset, atTail)
}

internal fun caretOffsetForTap(
    columns: VerticalColumns,
    column: Int,
    y: Float,
    cellHeight: Float,
    textLength: Int,
): Int = caretForTap(columns, column, y, cellHeight, textLength).offset

/**
 * 游標這一帧要畫在 [index] 這一欄的第幾列；-1 表示這一欄不畫游標。
 *
 * 直排的一個插入點有兩個落點：第 j 欄的欄尾（第 rowsOf(j) 列）與第 j+1 欄的欄首（第 0 列）。 平常一律畫在下一欄的欄首，只有使用者真的點在行尾時（[tailColumn]
 * == j）才畫在欄尾。 換行符掛在欄尾、不屬於下一欄，所以在沒有行尾提示時也要畫在欄尾——否則游標會整個消失。
 */
internal fun caretRowInColumn(
    columns: VerticalColumns,
    index: Int,
    caretIndex: Int,
    tailColumn: Int,
): Int {
    if (index !in 0 until columns.count) return -1
    val columnRows = columns.rowsOf(index)
    if (index == tailColumn) return columnRows
    if (tailColumn >= 0) return -1
    val start = columns.starts[index]
    val end = columns.ends[index]
    val sharedWithNext = index + 1 < columns.count && columns.starts[index + 1] == caretIndex
    val here = caretIndex in start until end || (caretIndex == end && !sharedWithNext)
    if (!here) return -1
    return columns.rowOf.getOrElse(caretIndex) { 0 }.coerceIn(0, columnRows)
}

/**
 * 「行尾提示」還算不算數，算的話是哪一欄。
 *
 * 提示只是點擊當下的意圖，所以只記住那個 offset：游標一被輸入法搬走就過期。 欄號刻意不記——鍵盤進出會重新分欄，舊欄號可能指到別的地方， 每次都用 offset
 * 現查「哪一欄的結尾正好是它」才不會畫錯。
 */
internal fun tailCaretColumn(columns: VerticalColumns, caretIndex: Int, tailOffset: Int): Int {
    if (tailOffset < 0 || tailOffset != caretIndex) return -1
    for (index in 0 until columns.count) {
        if (
            columns.cellEnds[index] > columns.cellStarts[index] && columns.ends[index] == caretIndex
        ) {
            return index
        }
    }
    return -1
}

internal fun buildVerticalColumns(
    text: String,
    rows: Int,
    // 字格邊界可以外部算好後傳進來：鍵盤升降只換列數、文字沒變，
    // 重跑一次 BreakIterator 是純浪費（那是整個分欄裡最貴的一步）。
    cells: IntArray = graphemeStarts(text),
): VerticalColumns {
    val length = text.length

    if (length == 0) {
        return VerticalColumns(
            starts = intArrayOf(0),
            ends = intArrayOf(0),
            columnOf = IntArray(1),
            rowOf = IntArray(1),
            lineOf = intArrayOf(1),
            cellStarts = intArrayOf(0),
            cellEnds = intArrayOf(0),
            cells = intArrayOf(0),
        )
    }

    val cellCount = cells.size - 1
    val capacity = cellCount / rows.coerceAtLeast(1) + 2
    val starts = ArrayList<Int>(capacity)
    val ends = ArrayList<Int>(capacity)
    val lineOf = ArrayList<Int>(capacity)
    val cellStarts = ArrayList<Int>(capacity)
    val cellEnds = ArrayList<Int>(capacity)

    val columnOf = IntArray(length + 1)
    val rowOf = IntArray(length + 1)

    var line = 1
    var startCell = 0
    var continuation = false
    var lastStartCell = 0
    var lastEndCell = 0

    while (true) {
        val startChar = cells[startCell]
        starts.add(startChar)
        cellStarts.add(startCell)
        // 只有真的換行（'\n'）才進一行；一欄填滿自動折到下一欄時仍算同一行，續欄不標號。
        lineOf.add(if (continuation) 0 else line)

        var probe = startCell
        var count = 0
        var newlineCell = -1
        while (probe < cellCount) {
            if (text[cells[probe]] == '\n') {
                newlineCell = probe
                break
            }
            if (count == rows) break
            probe++
            count++
        }

        val endedByNewline = newlineCell >= 0
        var endCell: Int
        if (endedByNewline) {
            endCell = newlineCell
        } else {
            endCell = probe
            if (endCell < cellCount) {
                // 欄滿必須軟斷：往回推到「可以斷」的位置，讓標點不落在下一欄開頭、
                // 前括號不會被留在欄尾。至少保留一個字，免得推出空欄。
                var candidate = endCell
                while (
                    candidate > startCell + 1 && !canBreakBefore(text, cells[candidate])
                ) candidate--
                endCell = candidate
            }
        }
        val endChar = cells[endCell]
        ends.add(endChar)
        cellEnds.add(endCell)

        val column = starts.lastIndex
        for (cell in startCell until endCell) {
            val from = cells[cell]
            val to = cells[cell + 1]
            val row = cell - startCell
            for (position in from until to) {
                columnOf[position] = column
                rowOf[position] = row
            }
        }
        // 換行符本身掛在這一欄結尾，游標停在換行後時才畫得出來。
        if (endCell < cellCount && text[cells[endCell]] == '\n') {
            val from = cells[endCell]
            val to = cells[endCell + 1]
            for (position in from until to) {
                columnOf[position] = column
                rowOf[position] = endCell - startCell
            }
        }

        lastStartCell = startCell
        lastEndCell = endCell

        val nextCell = if (endedByNewline) newlineCell + 1 else endCell
        if (nextCell >= cellCount && !endedByNewline) break
        if (endedByNewline) line++
        continuation = !endedByNewline
        startCell = nextCell
    }

    columnOf[length] = starts.lastIndex
    rowOf[length] = (lastEndCell - lastStartCell).coerceAtLeast(0)

    return VerticalColumns(
        starts = starts.toIntArray(),
        ends = ends.toIntArray(),
        columnOf = columnOf,
        rowOf = rowOf,
        lineOf = lineOf.toIntArray(),
        cellStarts = cellStarts.toIntArray(),
        cellEnds = cellEnds.toIntArray(),
        cells = cells,
    )
}

/**
 * 直排（縦書き）內文編輯區。
 *
 * Compose 沒有直排的輸入欄位，所以這裡自己把文字切成一欄一欄， 每欄用「一個字一行」的 [Text] 疊起來（字身保持正立），再以反轉的 [LazyRow]
 * 由右往左排列；輸入則靠一個透明的最小 [BasicTextField] 收鍵盤事件。
 *
 * 版面用「字送り／行送り」兩個比例控制（以字級為單位）：
 * - [CHAR_ADVANCE_EM]：同一欄裡字與字的間距。太大會鬆散、像逐字散開。
 * - [COLUMN_PITCH_EM]：欄與欄的間距。必須比字距寬，否則欄會擠成一團。 舊版是字距 1.5em、列距 1.3em——正好把兩者寫反，所以讀起來「字太散、行太擠」。
 */
/**
 * [offset] 落在第幾個「字格」（grapheme cluster）上。
 *
 * 選取單位、拖曳延伸都要先把 char offset 換成字格：直排一格就是一個字， 中間還有代理對（emoji）與組合字，直接拿 char 位移去加減會切在半個字上。 回傳值保證可以安全取用
 * `cells[index + 1]`（空字串除外，呼叫端要先擋掉）。
 */
internal fun cellIndexAt(columns: VerticalColumns, offset: Int): Int {
    val cells = columns.cells
    if (cells.size < 2) return 0
    val target = offset.coerceIn(0, cells.last())
    val index = cells.binarySearch(target)
    val cell = if (index >= 0) index else -index - 2
    return cell.coerceAtMost(cells.lastIndex - 1)
}

/**
 * 長按要圈起來的單位：一個詞。
 *
 * 詞界交給 [java.text.BreakIterator]：Android 的實作帶中文詞典（ICU）， 「滑鼠」「充電器」這種詞會整段回傳；拉丁語系則是空白分詞，英文單字一次選好。
 *
 * 但沒有詞典的實作（例如桌面 JVM 的測試環境）會把一整串中文當成一個詞， 長按就會變成使用者抱怨的「一大段」。所以 CJK 的詞再加一道上限： 超過 [CJK_WORD_MAX_CHARS]
 * 個字就退回按住的那一格，寧可少選，不要一次圈走一整欄。
 *
 * 空白與標點（BreakIterator 會各自切成一段）只選那一格； 換行沒有字格，直接回空範圍，讓呼叫端當成沒選到。
 */
internal fun selectionUnitAt(text: String, columns: VerticalColumns, offset: Int): Pair<Int, Int> {
    if (text.isEmpty() || columns.cells.size < 2) return 0 to 0
    val cell = cellIndexAt(columns, offset)
    val from = columns.cells[cell].coerceIn(0, text.length)
    val to = columns.cells[cell + 1].coerceIn(from, text.length)
    if (to <= from) return from to from
    // 換行沒有字格：長按在欄尾空白時若把它當成一個「字」，
    // 會出現「已選 1 字」卻整片沒有高亮的情況。直接當成沒選到。
    if (text[from] == '\n' || text[from] == '\r') return from to from
    val word = wordSegmentAt(text, from) ?: return from to to
    if (word.second <= word.first) return from to to
    if ((word.first until word.second).all { text[it].isWhitespace() }) return from to to
    val cjk = isCjkCodePoint(Character.codePointAt(text, from))
    if (cjk && graphemeCount(text, word) > CJK_WORD_MAX_CHARS) return from to to
    return word
}

/**
 * CJK 詞的長度上限（以字為單位）。
 *
 * 漢語詞大多一到四個字；超過就代表這個平台的 BreakIterator 沒有詞典、 把整串文字當成一個詞（桌面 JVM 就是如此）。上限只是保險， 正常 Android 詞典給出的詞遠小於它。
 */
private const val CJK_WORD_MAX_CHARS = 4

/** [range] 裡有幾個字格（grapheme cluster）；用來判斷 CJK 的詞是否長得不合理。 */
private fun graphemeCount(text: String, range: Pair<Int, Int>): Int {
    if (range.second <= range.first) return 0
    val slice = text.substring(range.first, range.second)
    return (graphemeStarts(slice).size - 1).coerceAtLeast(0)
}

/** 漢字、平假名、片假名、諺文：沒有空白分詞，長按時不交給詞界演算法。 */
private fun isCjkCodePoint(codePoint: Int): Boolean =
    when (Character.UnicodeScript.of(codePoint)) {
        Character.UnicodeScript.HAN,
        Character.UnicodeScript.HIRAGANA,
        Character.UnicodeScript.KATAKANA,
        Character.UnicodeScript.HANGUL -> true
        else -> false
    }

/** 含 [index] 這一個「詞」的 char 範圍；找不到回 null。 */
private fun wordSegmentAt(text: String, index: Int): Pair<Int, Int>? {
    val breaker = java.text.BreakIterator.getWordInstance()
    breaker.setText(text)
    var start = breaker.first()
    while (start != java.text.BreakIterator.DONE) {
        val end = breaker.next()
        if (end == java.text.BreakIterator.DONE) break
        if (index >= start && index < end) return start to end
        start = end
    }
    return null
}

/**
 * 手指壓在 [column] 這一欄的哪一格（全域字格索引）。
 *
 * 為什麼不直接用 [caretForTap] 的插入點：插入點是給「放游標」用的，帶了 `pastHalf` 的遲滯——要越過下一格的中點才前進一格。拖曳選取直接沿用它，就會變成
 * 「手指明明已經在下一格上，選取卻還停在原地」，每多選一個字要拖 1.5 格， 兩三個字累積下來就是明顯的「不跟手」。
 *
 * 這裡改回「落在哪一格就是哪一格」：進入新的一格立刻算數，一格一個字。 點擊放游標仍然走 [caretForTap]，那裡的半格判斷是正確的。
 */
internal fun cellAtPointer(
    columns: VerticalColumns,
    column: Int,
    y: Float,
    cellHeight: Float,
): Int {
    if (columns.count == 0) return 0
    val index = column.coerceIn(0, columns.count - 1)
    val startCell = columns.cellStarts.getOrElse(index) { 0 }
    val endCell = columns.cellEnds.getOrElse(index) { startCell }
    // 空欄（只有換行）沒有可選的字格，回它的起點讓呼叫端自然退化。
    if (endCell <= startCell) return startCell
    val height = if (cellHeight > 0f) cellHeight else 1f
    val row = floor(y / height).toInt().coerceAtLeast(0)
    return (startCell + row).coerceIn(startCell, endCell - 1)
}

/**
 * 以字格為單位的選取範圍。
 *
 * [anchor] 是長按選好的詞（char 範圍），[focusCell] 是手指現在壓著的格。 與 [selectionRange] 的差別只有一點：手指**進入**某一格就把它算進選取，
 * 不再等插入點越過中線。方向照舊——只動靠近手指的那一端。
 */
internal fun selectionRangeByCell(
    columns: VerticalColumns,
    anchor: Pair<Int, Int>,
    focusCell: Int,
): Pair<Int, Int> {
    val cells = columns.cells
    if (cells.size < 2 || anchor.second <= anchor.first) return anchor
    val lastCell = cells.lastIndex - 1
    if (lastCell < 0) return anchor
    val anchorFirst = cellIndexAt(columns, anchor.first).coerceIn(0, lastCell)
    val anchorLast =
        cellIndexAt(columns, (anchor.second - 1).coerceAtLeast(anchor.first))
            .coerceIn(anchorFirst, lastCell)
    val focus = focusCell.coerceIn(0, lastCell)
    val from =
        when {
            focus < anchorFirst -> cells[focus]
            else -> cells[anchorFirst]
        }
    val to =
        when {
            focus > anchorLast -> cells[focus + 1]
            else -> cells[anchorLast + 1]
        }
    return from.coerceAtMost(to) to from.coerceAtLeast(to)
}

/**
 * 手指在按下那一欄裡的 x，換算成實際指到的欄號。
 *
 * 欄與欄在 [LazyRow] 裡是**緊貼**的固定寬度，所以不需要查任何版面資訊： 往左跨過一個欄寬就是下一欄（文字往左讀），往右就是上一欄。 這比
 * `visibleItemsInfo.offset` 可靠——`reverseLayout = true` 時那個 offset 是從右側起算的，不是欄的左緣，拿它加 x
 * 會換不了行、手指一動還會跳欄。
 */
internal fun columnAtPointer(
    pressedColumn: Int,
    x: Float,
    cellWidth: Float,
    columnCount: Int,
): Int {
    if (columnCount <= 0) return 0
    val width = if (cellWidth > 0f) cellWidth else 1f
    val shift = floor(x / width).toInt()
    return (pressedColumn - shift).coerceIn(0, columnCount - 1)
}

/**
 * 選取範圍在 [index] 這一欄要塗哪幾列；這一欄完全不在範圍內就回 null。
 *
 * 一定要先判斷「這一欄和選取範圍有沒有交集」。只比較頭尾 offset 的話， 選取範圍**右邊（前面）的每一欄**都滿足 `max >= end`、**左邊（後面）的每一欄** 都滿足 `min
 * <= start`，結果整篇每一欄都被塗上一段——選一個字卻像整頁都選了。 舊版整欄選取剛好讓這兩個條件互相抵銷，所以這個洞一直到改成逐字選取才露出來。
 *
 * 回傳 `first until second`：first 是第一個被選到的列（含），second 是下一列（不含）。
 */
internal fun selectedRowBounds(
    columns: VerticalColumns,
    index: Int,
    selection: TextRange,
): Pair<Int, Int>? {
    if (index !in 0 until columns.count) return null
    val from = selection.min
    val to = selection.max
    if (to <= from) return null
    val start = columns.starts[index]
    val end = columns.ends[index]
    if (to <= start || from >= end) return null
    val rows = columns.rowsOf(index)
    val first = if (from <= start) 0 else columns.rowOf.getOrElse(from) { 0 }.coerceIn(0, rows)
    val last = if (to >= end) rows else columns.rowOf.getOrElse(to) { 0 }.coerceIn(0, rows)
    return if (last > first) first to last else null
}

/**
 * 吞掉系統選取工具列的替身。
 *
 * 真正接收輸入的 [BasicTextField] 只有 1dp、完全透明，它的選取工具列卻會照著 1dp 的框定位——不論選到哪一行都擠在畫面角落，和我們自己的工具列打架。 直排的選取由
 * [VerticalBodyEditor] 自己處理，這裡讓它閉嘴就好。
 */
private object SilentTextToolbar : TextToolbar {
    override val status: TextToolbarStatus
        get() = TextToolbarStatus.Hidden

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) = Unit

    override fun hide() = Unit
}

/**
 * 游標停在代理對中間時，往外推到最近的合法邊界。
 *
 * 組字（IME composition）期間不動：那時的字串本來就可能是半成品， 插手只會讓輸入法把已經組好的字退回。
 */
internal fun snapSelection(value: TextFieldValue): TextFieldValue {
    if (value.composition != null) return value
    val text = value.text
    val start = snapOffset(text, value.selection.start)
    val end = snapOffset(text, value.selection.end)
    return if (start == value.selection.start && end == value.selection.end) {
        value
    } else {
        value.copy(selection = TextRange(start, end))
    }
}

private fun snapOffset(text: String, offset: Int): Int {
    var index = offset.coerceIn(0, text.length)
    // 游標落在高位代理與低位代理之間：兩邊都不合法，退到這個字格的前面。
    while (
        index > 0 &&
            index < text.length &&
            Character.isLowSurrogate(text[index]) &&
            Character.isHighSurrogate(text[index - 1])
    ) {
        index--
    }
    return index
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun VerticalBodyEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    textStyle: TextStyle,
    focusRequester: FocusRequester,
    bottomReserve: Dp,
    modifier: Modifier = Modifier,
    showLineNumbers: Boolean = true,
    /** 書寫輔助線；直排的分隔線是豎線、格子按 1em 字身對齊。 */
    writingGuide: WritingGuide = WritingGuide.NONE,
    placeholder: String = "",
    onContextMenu: (Offset, Int) -> Unit = { _, _ -> },
    hardwareKeyboard: Boolean = false,
    accentColor: Color = MochiTheme.colorScheme.primary,
    variantColor: Color = MochiTheme.colorScheme.onSurfaceVariant,
    tasks: List<TaskLine> = remember(value.text) { TaskLines.parse(value.text) },
) {
    val strings = LocalAppStrings.current
    val clipboard = LocalClipboard.current.nativeClipboard
    val haptic = LocalHapticFeedback.current
    // 複製成功後工具列上的字樣短暫換成「已複製」，一秒多之後換回來。
    var copiedHint by remember { mutableStateOf(false) }
    LaunchedEffect(copiedHint) {
        if (copiedHint) {
            delay(1_200)
            copiedHint = false
        }
    }
    val density = LocalDensity.current
    val fontSize = if (textStyle.fontSize.isSp) textStyle.fontSize else 16.sp
    val fontSizePx = with(density) { fontSize.toPx() }
    val cellWidthPx = fontSizePx * COLUMN_PITCH_EM
    // 這是「要求」的字格高度：lineHeight 只是給 Compose 的建議值，真正的行距要看字型。
    val grid = writingGuide == WritingGuide.GRID
    val requestedCellHeightPx = fontSizePx * if (grid) CELL_PITCH_EM else CHAR_ADVANCE_EM
    val cellWidth = with(density) { cellWidthPx.toDp() }
    val lineHeight = with(density) { requestedCellHeightPx.toSp() }
    val keyboardController = LocalSoftwareKeyboardController.current
    // 焦點一直留在隱藏的輸入欄位上，收起鍵盤後再 requestFocus() 不會重新叫出 IME，
    // 所以每次點擊都遞增這個計數，由 LaunchedEffect 重新聚焦並明確把鍵盤叫出來。
    var focusTick by remember { mutableIntStateOf(0) }
    val caretColor = accentColor
    val caretShape = LocalCaretSettings.current.shape
    // 22% 在米色紙上幾乎看不出來；32% 才是「一眼看到範圍」又不會蓋住字。
    val selectionColor = accentColor.copy(alpha = 0.32f)
    // 頭尾把手用實色強調色，和橫排的 handleColor 同一個值：
    // 只有半透明底色時，分不清從哪一格開始、到哪一格結束。
    val selectionHandleColor = accentColor
    val textColor =
        if (textStyle.color != Color.Unspecified) textStyle.color
        else MochiTheme.colorScheme.onSurface

    val measurer = rememberTextMeasurer()
    val columnStyle =
        textStyle.copy(
            color = textColor,
            textAlign = TextAlign.Center,
            lineHeight = lineHeight,
            lineHeightStyle =
                LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.None,
                ),
            // 字型自帶的上下留白不關掉的話，行框會比 lineHeight 高，
            // 每一行都比字格多一點，累積起來游標就壓到字身上。
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            // 直排的標點要換成豎排字形：直角引號「」、括號、書名號在橫排是左右開口的，
            // 疊成直書後若不轉九十度，開口會朝著上下而不是引用的文字，看起來就是「躺錯方向」。
            // `vert`／`vrt2` 是 OpenType 的豎排替換，Noto／思源等 CJK 字型都帶；
            // 自訂字型沒帶也不會壞，只是維持原本的字形。
            fontFeatureSettings = "'vert' 1, 'vrt2' 1",
        )

    // 格線、游標、點擊換算全部用「量出來的行距」：只要有一邊用要求值，兩者就會越差越遠。
    // 不用 remember：字型是資產檔時是非同步載入的，載入完成後要重新量一次才不會沿用替代字型。
    // 樣本字串固定，TextMeasurer 自己有快取，重算只是一次查表。
    val cellHeightPx =
        if (grid) requestedCellHeightPx
        else measuredLineAdvance(measurer, columnStyle) ?: requestedCellHeightPx
    val ink = if (grid) rememberGridInk(columnStyle) else null
    var focused by remember { mutableStateOf(false) }
    val placeholderStyle = columnStyle.copy(color = variantColor.copy(alpha = 0.6f))
    val numberStyle =
        MochiTheme.textStyles.labelSmall.copy(
            color = variantColor.copy(alpha = 0.55f),
            fontSize = 9.sp,
            lineHeight = 11.sp,
        )

    val loupe = remember { SelectionLoupe() }
    BoxWithConstraints(
        modifier = modifier.trackLoupe(loupe).selectionLoupe(loupe, vertical = true)
    ) {
        // 直排的斷行取決於「每一欄放得下幾個字」，所以列數絕對不能跟著鍵盤變：
        // 一變就是整篇重新分欄，游標明明還停在同一個字，畫面卻跳到別的欄、別的列，
        // 看起來就是「點在一處、鍵盤一升一降游標跑去三個地方」。
        // 直排的斷行取決於「每一欄放得下幾個字」，所以鍵盤一升起、視窗變矮，
        // 整篇就得重新分欄，這是豎排的性質（相當於橫排時把視窗拉窄）。
        // 重排不可怕，可怕的是重排後畫面沒有跟著游標走——所以改列數之前先記下
        // 游標那一欄在螢幕上的位置，重排後再滑回去，眼睛才跟得上。
        var settledHeight by remember { mutableStateOf(maxHeight) }
        val gutter = 14.dp
        // 文字區離欄頂的距離＝原本的 LazyRow 上內距 + 行號帶。
        // 欄現在撐滿整個編輯區高（分隔線才鋪得到頂與底），這兩段要由欄自己留。
        val textTop = Space.s100 + gutter
        val textTopPx = with(density) { textTop.toPx() }
        val rows =
            remember(settledHeight, bottomReserve, cellHeightPx) {
                // 扣掉 LazyRow 的 contentPadding 與欄頂的行號帶，列數才不會超出可視高度。
                val available =
                    with(density) { (settledHeight - bottomReserve - Space.s100 - gutter).toPx() }
                max(1, floor(available / cellHeightPx).toInt())
            }
        val text = value.text
        // 字格邊界只跟文字有關，跟列數無關：記住它，鍵盤升降重排時就不必再跑一次
        // BreakIterator（emoji/組合字要逐字查 ICU，是分欄裡最貴的一步）。
        val graphemes = remember(text) { graphemeStarts(text) }
        // 待辦清單：狀態只存在文字裡，這裡只推導位置與樣式。
        val latestTasks = rememberUpdatedState(tasks)
        val checkedInk = textColor.copy(alpha = 0.55f)
        val columns =
            remember(text, rows, graphemes) { buildVerticalColumns(text, rows, graphemes) }
        val listState = rememberLazyListState()
        val caretIndex = value.selection.end.coerceIn(0, text.length)
        // 選取範圍的頭尾各在哪一欄：畫端點與「選了幾行」都靠它。
        // 尾端用 `max - 1`（最後一個被選到的字）而不是 `max`：max 正好落在欄界時，
        // 它屬於「下一欄的欄首」，端點會畫到沒被選中的那一欄去。
        val selection = value.selection
        val selectionStart = selection.min.coerceIn(0, text.length)
        val selectionEnd = selection.max.coerceIn(0, text.length)
        val hasSelection = selectionEnd > selectionStart
        val selectionStartColumn =
            if (!hasSelection) {
                -1
            } else {
                columns.columnOf.getOrElse(selectionStart.coerceIn(0, columns.columnOf.lastIndex)) {
                    0
                }
            }
        val selectionEndColumn =
            if (!hasSelection) {
                -1
            } else {
                columns.columnOf.getOrElse(
                    (selectionEnd - 1).coerceIn(0, columns.columnOf.lastIndex)
                ) {
                    0
                }
            }
        // 字數用 code point 算：emoji 在 UTF-16 是兩個 char，直接用長度會多算一倍。
        val selectionChars =
            if (hasSelection) {
                text.codePointCount(selectionStart, selectionEnd)
            } else {
                0
            }
        // 行號只算「真正開頭的那一欄」；折行續欄是 0，同一行不會被算成兩行。
        val selectionLines =
            if (!hasSelection) {
                0
            } else {
                var count = 0
                var lastLine = -1
                val from = min(selectionStartColumn, selectionEndColumn)
                val to = max(selectionStartColumn, selectionEndColumn)
                for (index in from..to) {
                    val line = columns.lineOf.getOrElse(index) { 0 }
                    if (line > 0 && line != lastLine) {
                        count++
                        lastLine = line
                    }
                }
                count.coerceAtLeast(1)
            }
        // 手勢處理器存活在 pointerInput 裡，key 沒變就不會重建；用這兩個轉發
        // 讓它每次都讀到最新的內容與分欄，否則「同長度的改字」之後點擊會用舊字串回寫。
        val latestValue = rememberUpdatedState(value)
        val latestColumns = rememberUpdatedState(columns)

        // 游標要畫在「行尾」還是「行首」。同一個插入點在直排裡有兩個落點
        // （上一欄的欄尾＝下一欄的欄首），只有點擊的那一刻知道使用者指的是哪一側。
        // 這裡只在 offset 仍對得上那一欄結尾時才成立：打字、刪字、重新分欄之後
        // 提示自動過期，游標不會卡在舊位置。
        var tailCaret by remember { mutableIntStateOf(NO_TAIL_CARET) }
        val tailColumn = tailCaretColumn(columns, caretIndex, tailCaret)

        // 重排前先記下「游標那一欄在哪個螢幕位置」，重排後才滑得回同一個位置。
        var reflowAnchor by remember { mutableStateOf<ReflowAnchor?>(null) }
        fun captureReflowAnchor() {
            val caretColumn =
                if (tailColumn >= 0) {
                    tailColumn
                } else {
                    columns.columnOf.getOrElse(caretIndex.coerceIn(0, columns.columnOf.lastIndex)) {
                        0
                    }
                }
            reflowAnchor =
                ReflowAnchor(
                    caretScreenX =
                        listState.layoutInfo.visibleItemsInfo
                            .firstOrNull { it.index == caretColumn }
                            ?.offset,
                    rows = rows,
                )
        }

        // 重排後短暫出現的「光標柄」：淡入 → 停一下 → 淡出。
        // 只有重排（鍵盤升降、旋轉）才觸發，打字時不跳出來干擾。
        var hintTick by remember { mutableIntStateOf(0) }
        val hintAlpha = remember { Animatable(0f) }
        // 動效 token 只能在組合期讀（MochiTheme.motionScheme 是 @Composable getter），
        // 先取成 val 給下面的協程用。
        val hintSpec = AppMotion.fastSpatial<Float>()
        LaunchedEffect(hintTick) {
            if (hintTick == 0) return@LaunchedEffect
            hintAlpha.snapTo(0f)
            hintAlpha.animateTo(targetValue = 1f, animationSpec = hintSpec)
            delay(1100)
            hintAlpha.animateTo(targetValue = 0f, animationSpec = hintSpec)
        }

        // 鍵盤升降時「排版高度」怎麼切換——決定了重排看起來是自然還是突然。
        //
        // 高度在動畫期間是一帧一帧變的。若等它停下來再重排，使用者會先看到文字被鍵盤
        // 切掉、停住，過一會兒才「啪」地跳一次，那就是延遲感。所以兩端的高度都記下來，
        // 動畫一開始就直接切到對應那一端。
        //
        // 判定只看「鍵盤可不可見」和這兩個記下來的常數，**絕不看動畫中的高度**：
        // 拿 maxHeight 跟排版高度比大小會在升起動畫中途來回誤判（排版已經切到矮的，
        // 而動畫中的高度還比它高 → 被當成在收起 → 又切回高的），一帧之内反覆切換，
        // 畫面就會一長一短地閃。
        val imeVisible = WindowInsets.isImeVisible
        var expandedHeight by remember { mutableStateOf(maxHeight) }
        var collapsedHeight by remember { mutableStateOf(maxHeight) }
        LaunchedEffect(maxHeight, imeVisible, expandedHeight, collapsedHeight) {
            val target =
                when {
                    imeVisible && collapsedHeight < expandedHeight -> collapsedHeight
                    !imeVisible && expandedHeight > collapsedHeight -> expandedHeight
                    // 兩端還沒量到（第一次升降）：等動畫停下來再切。
                    else -> {
                        delay(40)
                        maxHeight
                    }
                }
            if (target != settledHeight) {
                captureReflowAnchor()
                settledHeight = target
                hintTick++
            }
        }
        // 動畫期間不去記，停下來 2 帧之後才把兩端的高度更新成實際值。
        LaunchedEffect(maxHeight, imeVisible) {
            delay(40)
            if (imeVisible) collapsedHeight = maxHeight else expandedHeight = maxHeight
        }

        val cursorColumn = if (tailColumn >= 0) tailColumn else columns.columnOf[caretIndex]
        val cursorRow = caretRowInColumn(columns, cursorColumn, caretIndex, tailColumn)
        val cursor by
            rememberSmoothCaret(
                Offset(-cursorColumn * cellWidthPx, cursorRow * cellHeightPx),
                focused && !hasSelection,
                value.composition != null || listState.isScrollInProgress,
            )

        // 每次點擊直排內容：重新聚焦隱藏輸入框，並明確要求顯示鍵盤。
        LaunchedEffect(focusTick) {
            if (focusTick == 0) return@LaunchedEffect
            focusRequester.requestFocus()
            if (hardwareKeyboard) return@LaunchedEffect
            // 等焦點真的落到輸入框後再叫鍵盤，否則系統會忽略這次請求。
            delay(60)
            keyboardController?.show()
        }

        // 重排後先把游標那一欄滑回原來的螢幕位置，再看它有沒有跑出可視範圍。
        LaunchedEffect(caretIndex, columns, tailColumn) {
            // 選取（含拖曳）期間不要自動捲動：拖曳時 start 會跟著變，
            // 一捲動欄位就從手指底下移走，選取範圍看起來就是「亂跳」、
            // 而且手指還在原處、畫面卻已經換了一欄，跨欄也會失敗。
            val liveSelection = latestValue.value.selection
            if (liveSelection.max > liveSelection.min) return@LaunchedEffect
            val anchor = reflowAnchor
            if (anchor != null) {
                reflowAnchor = null
                if (anchor.rows != rows) {
                    val target = if (tailColumn >= 0) tailColumn else columns.columnOf[caretIndex]
                    alignColumn(listState, target, anchor.caretScreenX, cellWidthPx)
                    return@LaunchedEffect
                }
            }
            // 使用者正在拖動時不插手，免得手指還在滑、程式又把畫面拉回去。
            if (listState.isScrollInProgress) return@LaunchedEffect
            // 行尾提示生效時，游標畫在上一欄的欄尾，而不是 offset 所屬的下一欄；
            // 這時要滑進來的是上一欄，否則畫面會為了一個看不見的游標往左跳一欄。
            val target = if (tailColumn >= 0) tailColumn else columns.columnOf[caretIndex]
            val visible = listState.layoutInfo.visibleItemsInfo
            if (visible.isNotEmpty() && visible.none { it.index == target }) {
                listState.animateScrollToItem(target)
            }
        }

        // 直排從**右邊**起排：內容不滿一屏時貼著右緣，只留一個正常邊距，
        // 多出來的空白全部留在左邊——那才是「還沒寫到」的方向。
        // （置中會讓第一欄浮在畫面中間、右邊空一大片，看起來就像排版壞了。）
        val baseWidth = cellWidth * columns.count + Space.s200 * 2
        val fillsScreen = baseWidth > maxWidth
        // 最後一欄要能滑到畫面正中央，而不只是貼在左邊界：
        // 末端多留「半個視口減半個字欄」，滑到底時最後一欄正好落在中線上。
        // 這只在內容已經長到需要捲動時才有意義；短內容不必為它留白。
        val tailSpace =
            if (fillsScreen) {
                ((maxWidth - cellWidth) / 2).coerceAtLeast(Space.s200)
            } else if (writingGuide != WritingGuide.NONE) {
                // 內容不滿一屏：整張紙都要有線，字從右邊起排，左邊用空欄鋪到畫面左緣。
                // 分隔線與作文格走同一條規則——只鋪文字區的話，內容短時左半邊就是一片空白。
                (maxWidth - Space.s200 - cellWidth * columns.count).coerceAtLeast(Space.s200)
            } else {
                Space.s200
            }
        val rowWidth = (cellWidth * columns.count + Space.s200 + tailSpace).coerceAtMost(maxWidth)
        // 左邊那段留白也鋪成線：用「空欄」把線補到畫面左緣。
        // 分隔線與作文格都要填，否則內容短的時候左半邊會是一整片空白，
        // 看起來就是「紙只鋪了一半」。
        val fillerCount =
            if (writingGuide != WritingGuide.NONE) {
                floor(with(density) { tailSpace.toPx() } / cellWidthPx).toInt().coerceAtLeast(0)
            } else {
                0
            }
        val startPadding = tailSpace - with(density) { (cellWidthPx * fillerCount).toDp() }

        Box(
            modifier = Modifier.fillMaxSize(),
            // 貼右緣而不是置中：直排的第一欄就該在右邊。
            contentAlignment = Alignment.CenterEnd,
        ) {
            LazyRow(
                state = listState,
                reverseLayout = true,
                // reverseLayout 下 Compose 會把「end」當成捲動起點那一側（畫面右邊）、
                // 「start」當成末端（畫面左邊）。直排的「最後面」在左邊，
                // 所以那段留白一定要放在 start，放 end 會變成第一欄前面多出一片空白。
                // 上下不留 padding：欄要撐到整個編輯區高，分隔線才能從頂畫到底；
                // 原本那兩段內距改由欄內自己留（見下面的內層 Box）。
                contentPadding = PaddingValues(start = startPadding, end = Space.s200),
                modifier = Modifier.width(rowWidth).fillMaxHeight(),
            ) {
                items(count = columns.count) { index ->
                    val start = columns.starts[index]
                    val end = columns.ends[index]
                    val columnRows = columns.rowsOf(index)
                    // 這一欄畫游標、換算點擊，用的都是同一個節拍。
                    val rowHeightPx = cellHeightPx
                    // 欄尾與下一欄欄首是同一個 offset：預設畫在下一欄的欄首，
                    // 只有真的點在這一欄的行尾時，游標才沿著這一欄畫在欄尾。
                    val caretRow = caretRowInColumn(columns, index, caretIndex, tailColumn)
                    // 只有真的和選取範圍相交的欄才有底色；相交到哪幾列見 selectedRowBounds。
                    val selectedBounds = selectedRowBounds(columns, index, selection)
                    val fromRow = selectedBounds?.first ?: 0
                    val toRow = selectedBounds?.second ?: 0
                    val selectedRows = selectedBounds

                    Box(
                        modifier =
                            Modifier.width(cellWidth)
                                .fillMaxHeight()
                                .editorRightClick { anchor, local ->
                                    val tap =
                                        caretForTap(
                                            columns,
                                            index,
                                            local.y - textTopPx,
                                            rowHeightPx,
                                            text.length,
                                        )
                                    tailCaret =
                                        if (tap.atTail && !hasSelection) tap.offset
                                        else NO_TAIL_CARET
                                    onContextMenu(anchor, tap.offset)
                                }
                                .pointerInput(
                                    index,
                                    start,
                                    end,
                                    text.length,
                                    textTopPx,
                                    rowHeightPx,
                                    cellWidthPx,
                                ) {
                                    // 不用 detectTapGestures：它在 down 就消費事件，會擋住 LazyRow 的拖曳捲動。
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        if (down.isConsumed) return@awaitEachGesture
                                        val timeout = viewConfiguration.longPressTimeoutMillis

                                        /**
                                         * 手指 → (欄, 字格)。
                                         *
                                         * 選取走「格子」而不是「插入點」：插入點帶半格遲滯， 拖曳時會慢半拍（見 [cellAtPointer] 的說明）。
                                         */
                                        fun cellUnderPointer(position: Offset): Pair<Int, Int>? {
                                            val cols = latestColumns.value
                                            if (cols.count == 0) return null
                                            val column =
                                                columnAtPointer(
                                                    pressedColumn = index,
                                                    x = position.x,
                                                    cellWidth = cellWidthPx,
                                                    columnCount = cols.count,
                                                )
                                            return column to
                                                cellAtPointer(
                                                    columns = cols,
                                                    column = column,
                                                    y = position.y - textTopPx,
                                                    cellHeight = rowHeightPx,
                                                )
                                        }

                                        // 上一次送出去的范围。
                                        //
                                        // 為什麼不能只比 `latestValue.value.selection`：父層要等到
                                        // 下一帧重組才會把新值傳回來，拖曳時事件比重組快，
                                        // 同一個格子會被重複送好幾次。多這一個本地影子，
                                        // 沒換格就直接返回——絕大多數手指移動都是這種情況。
                                        var lastPushed: TextRange? = null

                                        fun updateSelection(range: Pair<Int, Int>) {
                                            val current = latestValue.value
                                            val from = range.first.coerceIn(0, current.text.length)
                                            val to =
                                                range.second.coerceIn(from, current.text.length)
                                            val next = TextRange(from, to)
                                            if (lastPushed == next) return
                                            lastPushed = next
                                            if (current.selection == next) return
                                            onValueChange(
                                                current.copy(selection = next, composition = null)
                                            )
                                        }

                                        // 選取兩端的把手：中心對齊欄的 x 中線，分別貼在首字上緣與
                                        // 末字下緣。按下就抓，不必先長按——這正是「拖把手微調」的手感。
                                        // 命中半徑只給 14dp：直排一個字距約 19dp，再大就會把相鄰字的
                                        // 點擊也吃掉（選一個字時，頭尾把手正好夾著那一格）。
                                        val grabSlop = with(density) { 14.dp.toPx() }
                                        val grabSelection = latestValue.value.selection
                                        val grabHasSelection = grabSelection.max > grabSelection.min
                                        val grabColumns = latestColumns.value
                                        fun handleDistance(offset: Int, atEnd: Boolean): Float {
                                            if (!grabHasSelection || grabColumns.count == 0) {
                                                return Float.MAX_VALUE
                                            }
                                            val safe =
                                                offset.coerceIn(0, grabColumns.rowOf.lastIndex)
                                            val owner = grabColumns.columnOf.getOrElse(safe) { -1 }
                                            if (owner != index) return Float.MAX_VALUE
                                            val row =
                                                grabColumns.rowOf.getOrElse(safe) { 0 } +
                                                    if (atEnd) 1 else 0
                                            return abs(
                                                down.position.y - (textTopPx + row * rowHeightPx)
                                            )
                                        }
                                        val startDistance =
                                            handleDistance(grabSelection.min, atEnd = false)
                                        val endDistance =
                                            handleDistance(
                                                (grabSelection.max - 1).coerceAtLeast(0),
                                                atEnd = true,
                                            )
                                        var longPressReady = false
                                        if (min(startDistance, endDistance) <= grabSlop) {
                                            // 手指按在把手上：先分辨「拖把手」與「按住重新選字」。
                                            // 只有真的拖動（超過 touch slop）才接管把手；
                                            // 按住不動到長按門檻就往下走一般長按——
                                            // 否則選一個短詞後想在附近重新選字，會被把手吃掉，
                                            // 按住半天沒反應，就是「不順」的來源。
                                            val slopChange =
                                                withTimeoutOrNull(timeout) {
                                                    awaitTouchSlopOrCancellation(down.id) {
                                                        change,
                                                        _ ->
                                                        change.consume()
                                                    }
                                                }
                                            if (slopChange != null) {
                                                loupe.start()
                                                // 拖把手：整段手勢只調整這一端，另一端固定不動。
                                                // 頭尾互換沒有意義，所以夾住至少留一個字。
                                                val grabStartHandle = startDistance <= endDistance
                                                val fixed =
                                                    if (grabStartHandle) {
                                                        grabSelection.max
                                                    } else {
                                                        grabSelection.min
                                                    }
                                                haptic.performHapticFeedback(
                                                    HapticFeedbackType.TextHandleMove
                                                )
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change =
                                                        event.changes.firstOrNull {
                                                            it.id == down.id
                                                        } ?: break
                                                    if (!change.pressed) break
                                                    change.consume()
                                                    val spot =
                                                        cellUnderPointer(change.position)
                                                            ?: continue
                                                    val length = latestValue.value.text.length
                                                    val cells = latestColumns.value.cells
                                                    val next =
                                                        if (grabStartHandle) {
                                                            // 拖頭端：手指壓到哪一格，就從那一格的起點開始選。
                                                            val start =
                                                                cells
                                                                    .getOrElse(spot.second) { 0 }
                                                                    .coerceIn(
                                                                        0,
                                                                        (fixed - 1).coerceAtLeast(0),
                                                                    )
                                                            min(start, fixed) to max(start, fixed)
                                                        } else {
                                                            // 拖尾端：手指壓到的那一格要**整格**被選進來，
                                                            // 所以取它的下一個邊界（cells[cell + 1]）。
                                                            val end =
                                                                cells
                                                                    .getOrElse(spot.second + 1) {
                                                                        length
                                                                    }
                                                                    .coerceIn(
                                                                        (fixed + 1).coerceAtMost(
                                                                            length
                                                                        ),
                                                                        length,
                                                                    )
                                                            min(fixed, end) to max(fixed, end)
                                                        }
                                                    updateSelection(next)
                                                }
                                                return@awaitEachGesture
                                            }
                                            // 沒拖動就放開：只是點了一下把手，保留原選取。
                                            if (
                                                SystemClock.uptimeMillis() - down.uptimeMillis <
                                                    timeout
                                            ) {
                                                return@awaitEachGesture
                                            }
                                            // 按住超過門檻：當成長按，往下選一個新詞。
                                            longPressReady = true
                                        }

                                        // 先看這段時間內會不會放開：放開＝點擊，被拖曳取消＝交還 LazyRow。
                                        // 已經在把手上按過長按門檻（longPressReady）就不再等，
                                        // 直接進下面的長按選字。
                                        val released =
                                            if (longPressReady) {
                                                null
                                            } else {
                                                withTimeoutOrNull(timeout) {
                                                    waitForUpOrCancellation()
                                                }
                                            }
                                        if (released != null) {
                                            val current = latestValue.value
                                            val tap =
                                                caretForTap(
                                                    columns = latestColumns.value,
                                                    column = index,
                                                    y = down.position.y - textTopPx,
                                                    cellHeight = rowHeightPx,
                                                    textLength = current.text.length,
                                                )
                                            // 記住「這次是點在行尾」：同一欄的欄尾與下一欄的欄首是
                                            // 同一個插入點，沒有這個提示就永遠只能看到行首的游標。
                                            // 點在方框（`[ ]` 那三格）上就是勾選／取消，不是放游標。
                                            val hit =
                                                TaskLines.at(latestTasks.value, tap.offset)
                                                    ?.takeIf {
                                                        tap.offset in it.boxStart..it.boxEnd
                                                    }
                                            if (hit != null) {
                                                val next = TaskLines.toggle(current.text, hit)
                                                onValueChange(
                                                    current.copy(
                                                        text = next,
                                                        selection =
                                                            TextRange(
                                                                current.selection.start.coerceIn(
                                                                    0,
                                                                    next.length,
                                                                )
                                                            ),
                                                        composition = null,
                                                    )
                                                )
                                                focusTick++
                                                return@awaitEachGesture
                                            }
                                            tailCaret =
                                                if (tap.atTail) tap.offset else NO_TAIL_CARET
                                            onValueChange(
                                                current.copy(
                                                    selection = TextRange(tap.offset),
                                                    composition = null,
                                                )
                                            )
                                            focusTick++
                                            // 點一下就冒出一次手柄，跟橫排一致（原本只有重排時才彈）。
                                            hintTick++
                                            return@awaitEachGesture
                                        }
                                        // 沒有放開、而且時間真的過去了才算是長按。
                                        // 不到門檻就結束＝LazyRow 已經接手這次拖曳，這裡不能插手——
                                        // 否則每一次滑動都會順手選一段、還把捲動卡住。
                                        if (
                                            !longPressReady &&
                                                SystemClock.uptimeMillis() - down.uptimeMillis <
                                                    timeout
                                        ) {
                                            return@awaitEachGesture
                                        }

                                        // 長按：只圈一個字（CJK）或一個詞（拉丁語系），不是整欄。
                                        // 一欄有十幾個字，整欄選取等於「一按就一大段」，
                                        // 想複製其中兩三個字根本做不到——這正是回報的問題。
                                        val pressValue = latestValue.value
                                        val pressColumns = latestColumns.value
                                        // 錨點用「手指壓在哪一格」決定，不用插入點：
                                        // 插入點帶半格遲滯，按在字的下半部會圈到下一個字，
                                        // 使用者會覺得「明明按這個字，選到的卻是隔壁」。
                                        val pressCell =
                                            cellAtPointer(
                                                columns = pressColumns,
                                                column = index,
                                                y = down.position.y - textTopPx,
                                                cellHeight = rowHeightPx,
                                            )
                                        val pressOffset =
                                            pressColumns.cells
                                                .getOrElse(pressCell) { 0 }
                                                .coerceIn(0, pressValue.text.length)
                                        val unit =
                                            selectionUnitAt(
                                                text = pressValue.text,
                                                columns = pressColumns,
                                                offset = pressOffset,
                                            )
                                        if (unit.second <= unit.first) return@awaitEachGesture
                                        loupe.start()
                                        // 震一下是「選取開始」唯一的觸覺回饋：直排沒有原生手柄，
                                        // 沒有這一下，使用者只會覺得畫面忽然多了一塊顏色。
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        tailCaret = NO_TAIL_CARET
                                        updateSelection(unit)
                                        // 選取期間由這裡獨佔手勢：LazyRow 不能同時把畫面拖走，
                                        // 否則手指停在原處、欄位卻已經滑開，選到的字跟眼睛看到的對不上。
                                        // 拖曳逐字延伸（x 換欄、y 換列），不是整欄跳。
                                        var lastColumn = index
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change =
                                                event.changes.firstOrNull { it.id == down.id }
                                                    ?: break
                                            if (!change.pressed) break
                                            change.consume()
                                            val spot = cellUnderPointer(change.position) ?: continue
                                            // 跨欄才給一次 tick（TextHandleMove 是系統的「選取移動」
                                            // 節拍）；逐字震會讓整段拖曳一直在抖。
                                            if (spot.first != lastColumn) {
                                                lastColumn = spot.first
                                                haptic.performHapticFeedback(
                                                    HapticFeedbackType.TextHandleMove
                                                )
                                            }
                                            // 以「手指所在的那一格」判定，不再要求越過中線：
                                            // 進入新的一格就立刻算進選取，一格一個字。
                                            updateSelection(
                                                selectionRangeByCell(
                                                    columns = latestColumns.value,
                                                    anchor = unit,
                                                    focusCell = spot.second,
                                                )
                                            )
                                        }
                                    }
                                }
                    ) {
                        // 分隔線要鋪滿整個編輯區高（含頂端行號帶與底部工具列預留），
                        // 所以畫在欄的最外層；它跟著欄一起捲動，不會和文字錯位。
                        if (writingGuide == WritingGuide.RULED) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawVerticalGuide(
                                    guide = writingGuide,
                                    cellWidthPx = fontSizePx,
                                    rowHeightPx = rowHeightPx,
                                    color = variantColor,
                                )
                            }
                        }
                        // 行號固定在欄頂；折行續欄（0）不標號，避免把同一行算成好幾行。
                        val lineNumber = columns.lineOf[index]
                        if (showLineNumbers && lineNumber > 0) {
                            Text(
                                text = lineNumber.toString(),
                                style = numberStyle,
                                maxLines = 1,
                                softWrap = false,
                                modifier =
                                    Modifier.align(Alignment.TopCenter).padding(top = Space.s100),
                            )
                        }

                        Box(
                            modifier =
                                Modifier.fillMaxSize()
                                    .padding(top = textTop, bottom = bottomReserve)
                        ) {
                            // 作文格只鋪在文字區裡：格子要跟字對齊，多畫到行號帶或
                            // 工具列底下反而多出一截沒有字的線。
                            if (writingGuide == WritingGuide.GRID) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawVerticalGuide(
                                        guide = writingGuide,
                                        cellWidthPx = fontSizePx,
                                        rowHeightPx = rowHeightPx,
                                        color = variantColor,
                                    )
                                }
                            }
                            if (selectedRows != null) {
                                // 只有選取的「全域起點」與「全域終點」收圓角；中間被欄界
                                // 切開的地方保持直角，跨欄選一段才不會變成一顆顆獨立膠囊。
                                // 舊版每一格都各自收圓角，格與格之間就露出一道道缺口，
                                // 看起來像用圓角矩形拼起來的，而不是一個選取範圍。
                                val roundsTop = selection.min in start until end
                                val roundsBottom = selection.max <= end
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    // 選取底色對齊格子的寬（1.3em）而不是整欄（1.72em）：
                                    // 整欄塗滿會把欄與欄之間的空白也染色，看不出字被選了幾格。
                                    val highlightWidth = fontSizePx * 1.3f
                                    val highlightLeft = (size.width - highlightWidth) / 2f
                                    val radius = CornerRadius(rowHeightPx * 0.25f)
                                    val topCorner = if (roundsTop) radius else CornerRadius.Zero
                                    val bottomCorner =
                                        if (roundsBottom) radius else CornerRadius.Zero
                                    // 一欄只畫一個矩形：整段選取是一個連續的底，不是逐格拼接。
                                    // drawRoundRect 的四角只能給同一個半徑，這裡要「上圓下直」
                                    // 或「上直下圓」，所以走 RoundRect + Path。
                                    val top = selectedRows.first * rowHeightPx
                                    val bottom = selectedRows.second * rowHeightPx
                                    drawPath(
                                        path =
                                            Path().apply {
                                                addRoundRect(
                                                    RoundRect(
                                                        rect =
                                                            Rect(
                                                                highlightLeft,
                                                                top,
                                                                highlightLeft + highlightWidth,
                                                                bottom,
                                                            ),
                                                        topLeft = topCorner,
                                                        topRight = topCorner,
                                                        bottomRight = bottomCorner,
                                                        bottomLeft = bottomCorner,
                                                    )
                                                )
                                            },
                                        color = selectionColor,
                                    )
                                }
                            }

                            // 這一欄是否含有某個待辦的方框；有就記下列位置與狀態。
                            val marker =
                                remember(columns, index, tasks) { columns.markerIn(index, tasks) }
                            if (text.isEmpty()) {
                                Text(
                                    text = placeholder.toCharArray().joinToString("\n"),
                                    style = placeholderStyle,
                                    softWrap = false,
                                    overflow = TextOverflow.Visible,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else if (ink != null) {
                                val task = TaskLines.at(tasks, columns.starts[index])
                                Canvas(Modifier.fillMaxSize()) {
                                    for (cell in
                                        columns.cellStarts[index] until columns.cellEnds[index]) {
                                        val offset = columns.cells[cell]
                                        if (task != null && offset < task.boxEnd) continue
                                        val checked = task?.checked == true
                                        ink.draw(
                                            drawContext.canvas,
                                            text.substring(offset, columns.cells[cell + 1]),
                                            size.width / 2f,
                                            (cell - columns.cellStarts[index] + 0.5f) * rowHeightPx,
                                            if (checked) checkedInk else textColor,
                                            checked,
                                        )
                                    }
                                }
                            } else {
                                val annotated =
                                    remember(columns, index, tasks, checkedInk) {
                                        columns.columnAnnotated(text, index, tasks, checkedInk)
                                    }
                                androidx.compose.foundation.text.BasicText(
                                    text = annotated,
                                    style = columnStyle,
                                    softWrap = false,
                                    overflow = TextOverflow.Visible,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            if (marker != null) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val box = minOf(rowHeightPx, cellWidthPx) * 0.62f
                                    val top = marker.first * rowHeightPx + (rowHeightPx - box) / 2f
                                    val left = (size.width - box) / 2f
                                    translate(left, top) {
                                        drawTaskCheck(
                                            side = box,
                                            fill =
                                                if (marker.third) accentColor
                                                else Color.Transparent,
                                            stroke =
                                                if (marker.third) accentColor else variantColor,
                                            markColor = Color.White,
                                            mark = if (marker.third) 1f else 0f,
                                            insetBorder = true,
                                        )
                                    }
                                }
                            }

                            // 有選取時不畫游標：插入點已經被選取區取代，
                            // 再畫一條閃爍的線會讓人以為還能從那裡打字（橫排也是這樣）。
                            if (caretRow >= 0 && !hasSelection) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val point = cursor ?: return@Canvas
                                    val shift = point.x + index * cellWidthPx
                                    drawEditorCaret(
                                        Offset((size.width - cellHeightPx) / 2 + shift, point.y),
                                        Size(cellHeightPx, cellHeightPx),
                                        caretColor,
                                        caretShape,
                                        vertical = true,
                                    )
                                    // 重排後短暫出現的「光標柄」（原生那種水滴氣泡）：
                                    // 豎排的光標是一條橫線，重排時它會換到別的列去，
                                    // 光靠閃爍很難一眼找到；這顆氣泡就指著它，淡入、停一下、淡出。
                                    val alpha = hintAlpha.value
                                    if (alpha > 0.01f) {
                                        // 同一滴水，轉 90 度：尖端抵住光標線右端，肚子往右。
                                        // （用 teardropPath 的切線+圓弧，邊緣才順。）
                                        val radius = 8.dp.toPx()
                                        val tipX = (size.width + cellHeightPx) / 2 + shift
                                        val centerY =
                                            point.y.coerceIn(radius * 2f, size.height - radius * 2f)
                                        drawPath(
                                            path =
                                                teardropPath(
                                                    tip = Offset(tipX, centerY),
                                                    radius = radius,
                                                    tipAngleDeg = 180f,
                                                ),
                                            color = caretColor.copy(alpha = alpha),
                                        )
                                    }
                                }
                            }

                            // 選取頭尾的把手：直排的光標是一條橫線，把手也做成橫向短條，
                            // 貼在首字上緣與末字下緣。拖曳時它跟著手指換列，就是「橫的滑動游標」；
                            // 水滴形是橫排的語言，放在直排會像一顆顆直立圓點。
                            // 畫在文字之後才壓得住字，也才抓得到（命中判定見 pointerInput）。
                            if (selectedRows != null) {
                                val showStartHandle = index == selectionStartColumn
                                val showEndHandle = index == selectionEndColumn
                                if (showStartHandle || showEndHandle) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val barWidth = fontSizePx * 1.3f
                                        val barHeight = 4.dp.toPx()
                                        val left = (size.width - barWidth) / 2f
                                        fun handle(y: Float) {
                                            drawLine(
                                                color = selectionHandleColor,
                                                start = Offset(left + barHeight / 2f, y),
                                                end = Offset(left + barWidth - barHeight / 2f, y),
                                                strokeWidth = barHeight,
                                                cap = StrokeCap.Round,
                                            )
                                        }
                                        if (showStartHandle) handle(fromRow * rowHeightPx)
                                        if (showEndHandle) handle(toRow * rowHeightPx)
                                    }
                                }
                            }
                        }
                    }
                }

                items(count = fillerCount) {
                    // 左邊沒寫到的空白也要有線，否則整張紙會缺一角。
                    // 參數與文字欄完全一致，接縫處才不會錯位。
                    Box(modifier = Modifier.width(cellWidth).fillMaxHeight()) {
                        if (writingGuide == WritingGuide.RULED) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawVerticalGuide(
                                    guide = writingGuide,
                                    cellWidthPx = fontSizePx,
                                    rowHeightPx = 1f,
                                    color = variantColor,
                                )
                            }
                        }
                        if (writingGuide == WritingGuide.GRID) {
                            Box(
                                modifier =
                                    Modifier.fillMaxSize()
                                        .padding(top = textTop, bottom = bottomReserve)
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawVerticalGuide(
                                        guide = writingGuide,
                                        cellWidthPx = fontSizePx,
                                        rowHeightPx = cellHeightPx,
                                        color = variantColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 選取工具列。固定貼在頂部：直排的選取常常橫跨好幾欄，
            // 跟著選取位置左右跑反而一直跳，找按鈕比找字還費力。
            if (!value.selection.collapsed && !loupe.active) {
                AppSurface(
                    shape = MochiCapsule,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = Space.s100),
                    color = MochiTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        // 五個動作在窄螢幕會超出寬度；工具列自己可以橫向捲，
                        // 不要讓最後一顆（貼上）被切在螢幕外。
                        modifier =
                            Modifier.horizontalScroll(rememberScrollState())
                                .padding(horizontal = Space.s100),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 先寫清楚「選了什麼」，再給動作：直排的範圍橫跨好幾欄，
                        // 只靠底色很難確認到底圈了幾行、幾個字。
                        Text(
                            text = strings.selectionSummary(selectionChars, selectionLines),
                            style = MochiTheme.textStyles.labelMedium,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = Space.s100),
                        )
                        AppTextButton(
                            onClick = {
                                val body = value.text
                                val from = value.selection.min.coerceIn(0, body.length)
                                val to = value.selection.max.coerceIn(from, body.length)
                                clipboard.setPrimaryClip(
                                    ClipData.newPlainText(null, body.substring(from, to))
                                )
                                copiedHint = true
                            }
                        ) {
                            Text(if (copiedHint) strings.copied else strings.copySelection)
                        }
                        AppTextButton(
                            onClick = {
                                val raw = value.text.toString()
                                val from = value.selection.min.coerceIn(0, raw.length)
                                val to = value.selection.max.coerceIn(from, raw.length)
                                // 先寫剪貼簿再刪；順序反過來就只剩空字串可複製。
                                clipboard.setPrimaryClip(
                                    ClipData.newPlainText(null, raw.substring(from, to))
                                )
                                onValueChange(
                                    value.copy(
                                        text = raw.removeRange(from, to),
                                        selection = TextRange(from),
                                    )
                                )
                            }
                        ) {
                            Text(strings.cutSelection)
                        }
                        AppTextButton(
                            onClick = {
                                val clip =
                                    clipboard.primaryClip
                                        ?.takeIf { it.itemCount > 0 }
                                        ?.getItemAt(0)
                                        ?.text
                                        ?.toString() ?: return@AppTextButton
                                val raw = value.text.toString()
                                val from = value.selection.min.coerceIn(0, raw.length)
                                val to = value.selection.max.coerceIn(from, raw.length)
                                val next = raw.replaceRange(from, to, clip)
                                onValueChange(
                                    value.copy(
                                        text = next,
                                        selection = TextRange(from + clip.length),
                                    )
                                )
                            }
                        ) {
                            Text(strings.pasteSelection)
                        }
                        AppTextButton(
                            onClick = {
                                onValueChange(
                                    value.copy(selection = TextRange(0, value.text.length))
                                )
                            }
                        ) {
                            Text(strings.selectAll)
                        }
                        AppTextButton(
                            onClick = {
                                // 取消＝把插入點收在選取末端，接著打字就從那裡繼續。
                                onValueChange(
                                    value.copy(selection = TextRange(value.selection.max))
                                )
                            }
                        ) {
                            Text(strings.cancel)
                        }
                    }
                }
            }
        }

        // 真正接收 IME 的欄位：尺寸趨近 0、完全透明，只負責送字與選取狀態。
        // 它的系統選取工具列要關掉：那個框只有 1dp，工具列不管選到哪一行都擠在角落，
        // 和上面那條自訂工具列重複。直排的選取由這個檔案自己處理。
        CompositionLocalProvider(LocalTextToolbar provides SilentTextToolbar) {
            BasicTextField(
                value = value,
                // IME 也會給出「停在代理對中間」的游標位置（例如快速輸入）。
                // 這裡先把它推到字格邊界，否則下一個字元會把 emoji 劈成兩個半字。
                onValueChange = { next ->
                    val snapped = snapSelection(next)
                    // 游標一旦被輸入法搬走（打字、選字），點擊當下的「行尾」提示就過期了；
                    // 留著會讓之後刪字回到同一個 offset 時，游標莫名又跑回欄尾。
                    if (snapped.selection != value.selection) tailCaret = NO_TAIL_CARET
                    onValueChange(snapped)
                },
                textStyle = textStyle,
                cursorBrush = SolidColor(Color.Unspecified),
                modifier =
                    Modifier.align(Alignment.TopEnd)
                        .size(1.dp)
                        .alpha(0f)
                        .focusRequester(focusRequester)
                        .onFocusChanged { focused = it.isFocused }
                        .cellNavigation(
                            value,
                            { key, offset ->
                                val next = columns.moveCaret(key, offset, tailColumn)
                                if (next != null) {
                                    tailCaret =
                                        if (key == KeyEvent.KEYCODE_MOVE_END) next
                                        else NO_TAIL_CARET
                                }
                                next
                            },
                            onValueChange,
                        ),
            )
        }
    }
}
