package com.yuzlyn.mdeditor.ui.component

import android.view.KeyEvent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

internal fun Modifier.editorRightClick(onClick: (Offset, Offset) -> Unit) = composed {
    val latest = rememberUpdatedState(onClick)
    val origin = remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { origin.value = it.positionInWindow() }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type != PointerEventType.Press || !event.buttons.isSecondaryPressed)
                        continue
                    val change = event.changes.first()
                    change.consume()
                    latest.value(origin.value + change.position, change.position)
                }
            }
        }
}

internal fun Modifier.cellNavigation(
    value: TextFieldValue,
    move: (key: Int, offset: Int) -> Int?,
    onMove: (TextFieldValue) -> Unit,
) = onPreviewKeyEvent { event ->
    val key = event.nativeKeyEvent
    if (
        key.action != KeyEvent.ACTION_DOWN ||
            key.isCtrlPressed ||
            key.isAltPressed ||
            key.isMetaPressed ||
            value.composition != null
    )
        return@onPreviewKeyEvent false
    val next = move(key.keyCode, value.selection.end) ?: return@onPreviewKeyEvent false
    val anchor = if (key.isShiftPressed) value.selection.start else next
    onMove(value.copy(selection = TextRange(anchor, next)))
    true
}

internal fun HCellLayout.moveCaret(key: Int, offset: Int): Int? {
    val position = caretPosition(offset, 1f)
    val row = position.y.toInt()
    return when (key) {
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN -> {
            val target =
                (row + if (key == KeyEvent.KEYCODE_DPAD_UP) -1 else 1).coerceIn(0, rows - 1)
            val next = offsetAt(position.x, target.toFloat(), 1f)
            if (next == rowStarts.getOrNull(target + 1)) {
                val last = atoms[atoms.binarySearchBy(next) { it.start } - 1]
                last.start + last.cells - 1
            } else next
        }
        KeyEvent.KEYCODE_MOVE_HOME -> rowStarts[row]
        KeyEvent.KEYCODE_MOVE_END -> offsetAt(columns.toFloat(), position.y, 1f)
        else -> null
    }
}

internal fun VerticalColumns.moveCaret(key: Int, offset: Int, tail: Int): Int? {
    val column = if (tail >= 0) tail else columnOf[offset]
    val row = caretRowInColumn(this, column, offset, tail)
    val cell = cellStarts[column] + row
    return when (key) {
        KeyEvent.KEYCODE_DPAD_UP -> cells[(cell - 1).coerceAtLeast(0)]
        KeyEvent.KEYCODE_DPAD_DOWN -> cells[(cell + 1).coerceAtMost(cells.lastIndex)]
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT -> {
            val step = if (key == KeyEvent.KEYCODE_DPAD_LEFT) 1 else -1
            val target = (column + step).coerceIn(0, count - 1)
            cells[cellStarts[target] + row.coerceAtMost(rowsOf(target))]
        }
        KeyEvent.KEYCODE_MOVE_HOME -> starts[column]
        KeyEvent.KEYCODE_MOVE_END -> ends[column]
        else -> null
    }
}
