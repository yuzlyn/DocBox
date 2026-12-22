package com.yuzlyn.mdeditor.ui.screen

import android.view.KeyEvent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import com.yuzlyn.mdeditor.ui.i18n.AppStrings
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiItem

internal enum class QuickAction {
    LINK,
    IMAGE,
    TABLE,
    CODE,
    EQUATION,
    RULE,
    DETAILS,
    TIMESTAMP,
    CUT,
    COPY,
    PASTE,
    ALL,
}

internal fun TextFieldValue.insertMarkup(action: QuickAction, strings: AppStrings): TextFieldValue {
    val start = selection.min
    val end = selection.max
    val selected = text.substring(start, end)
    fun wrap(
        before: String,
        after: String,
        placeholder: String = strings.editorText,
    ): TextFieldValue {
        val content = if (placeholder.isEmpty()) "" else selected.ifEmpty { placeholder }
        val from = start + before.length
        return TextFieldValue(
            text.replaceRange(start, end, before + content + after),
            TextRange(from, from + content.length),
        )
    }
    if (action == QuickAction.LINK) return wrap("[", "](https://)")
    val left = text.substring((start - 2).coerceAtLeast(0), start)
    val right = text.substring(end, (end + 2).coerceAtMost(text.length))
    val lead = if (left.isEmpty()) "" else "\n".repeat(2 - left.takeLastWhile { it == '\n' }.length)
    val tail = if (right.isEmpty()) "" else "\n".repeat(2 - right.takeWhile { it == '\n' }.length)
    return when (action) {
        QuickAction.TABLE -> {
            val header = (1..3).joinToString(" | ") { "${strings.editorColumn} $it" }
            wrap("$lead| $header |\n| --- | --- | --- |\n| ", " |  |  |$tail")
        }
        QuickAction.CODE -> wrap("$lead```\n", "\n```$tail", "code")
        QuickAction.EQUATION -> wrap("$lead$$\n", "\n$$$tail", "E = mc^2")
        QuickAction.RULE -> wrap("$lead---" + if (right.isEmpty()) "\n\n" else tail, "", "")
        QuickAction.DETAILS ->
            wrap(
                "$lead<details>\n<summary>${strings.editorHeading}</summary>\n\n",
                "\n\n</details>$tail",
            )
        else -> error("Not a markup action: $action")
    }
}

internal fun TextFieldValue.prefixLines(marker: String): TextFieldValue {
    val start = text.lastIndexOf('\n', selection.min - 1) + 1
    val last =
        if (!selection.collapsed && text[selection.max - 1] == '\n') selection.max - 1
        else selection.max
    val end = text.indexOf('\n', last).let { if (it < 0) text.length else it }
    val lines = text.substring(start, end).split('\n')
    val heading = marker.startsWith('#')
    val prefixes = lines.indices.map { if (marker == "1. ") "${it + 1}. " else marker }
    val remove = lines.indices.all { lines[it].startsWith(prefixes[it]) }
    val headingPrefix = Regex("^#{1,6} +")
    val updated =
        lines.mapIndexed { index, line ->
            when {
                remove -> line.removePrefix(prefixes[index])
                heading -> marker + line.replaceFirst(headingPrefix, "")
                else -> prefixes[index] + line
            }
        }
    val result = updated.joinToString("\n")
    val delta = updated.first().length - lines.first().length
    val range =
        if (selection.collapsed) TextRange((selection.start + delta).coerceAtLeast(start))
        else TextRange(start, start + result.length)
    return TextFieldValue(text.replaceRange(start, end, result), range)
}

internal fun Modifier.editorShortcuts(
    onSave: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onMenu: () -> Unit,
    onLink: () -> Unit,
    onHeading: (Int) -> Unit,
    onFormat: (FormatAction) -> Unit,
) = onPreviewKeyEvent { event ->
    val key = event.nativeKeyEvent
    if (key.action != KeyEvent.ACTION_DOWN || key.isAltPressed) return@onPreviewKeyEvent false
    when {
        key.keyCode == KeyEvent.KEYCODE_MENU ||
            (key.keyCode == KeyEvent.KEYCODE_F10 && key.isShiftPressed) -> onMenu()
        !key.isCtrlPressed && !key.isMetaPressed -> return@onPreviewKeyEvent false
        key.keyCode == KeyEvent.KEYCODE_S -> onSave()
        key.keyCode == KeyEvent.KEYCODE_Z -> if (key.isShiftPressed) onRedo() else onUndo()
        key.keyCode == KeyEvent.KEYCODE_Y -> onRedo()
        key.keyCode == KeyEvent.KEYCODE_B -> onFormat(FormatAction.BOLD)
        key.keyCode == KeyEvent.KEYCODE_I -> onFormat(FormatAction.ITALIC)
        key.keyCode == KeyEvent.KEYCODE_K -> onLink()
        key.keyCode in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_6 ->
            onHeading(key.keyCode - KeyEvent.KEYCODE_0)
        else -> return@onPreviewKeyEvent false
    }
    true
}

@Composable
internal fun EditorQuickMenu(
    anchor: Offset,
    selected: Boolean,
    onDismiss: () -> Unit,
    onAction: (QuickAction) -> Unit,
    onHeading: (Int) -> Unit,
    onFormat: (FormatAction) -> Unit,
) {
    val strings = LocalAppStrings.current
    val entries = buildList {
        fun action(label: String, command: QuickAction) {
            add(MochiItem(label, onClick = { onAction(command) }))
        }
        action(strings.link, QuickAction.LINK)
        action(strings.image, QuickAction.IMAGE)
        action(strings.table, QuickAction.TABLE)
        action(strings.codeBlock, QuickAction.CODE)
        action(strings.editorFormatMathBlock, QuickAction.EQUATION)
        action(strings.divider, QuickAction.RULE)
        action(strings.editorDetails, QuickAction.DETAILS)
        action(strings.editorTimestamp, QuickAction.TIMESTAMP)
        add(
            MochiItem(
                strings.editorHeading,
                submenu =
                    (1..6)
                        .map { level ->
                            MochiItem(
                                "${strings.editorHeading} $level",
                                onClick = { onHeading(level) },
                            )
                        }
                        .toImmutableList(),
            )
        )
        add(
            MochiItem(
                strings.format,
                submenu =
                    FormatAction.entries
                        .filter {
                            it.wrap != null || (it.prefix != null && !it.prefix.startsWith('#'))
                        }
                        .map { format ->
                            MochiItem(format.label(strings), onClick = { onFormat(format) })
                        }
                        .toImmutableList(),
            )
        )
        if (selected) {
            action(strings.cutSelection, QuickAction.CUT)
            action(strings.copySelection, QuickAction.COPY)
        }
        action(strings.pasteSelection, QuickAction.PASTE)
        action(strings.selectAll, QuickAction.ALL)
    }
    MochiDropdown(
        expanded = true,
        onExpandedChange = { if (!it) onDismiss() },
        items = entries.toImmutableList(),
        onItemClick = {},
        modifier = Modifier.absoluteOffset { anchor.round() }.size(1.dp),
        colors =
            MochiDropdownDefaults.dropdownColors(
                buttonColor = Color.Transparent,
                glowColor = Color.Transparent,
            ),
        buttonMinHeight = 1.dp,
        buttonPadding = PaddingValues(0.dp),
        buttonContent = {},
    )
}
