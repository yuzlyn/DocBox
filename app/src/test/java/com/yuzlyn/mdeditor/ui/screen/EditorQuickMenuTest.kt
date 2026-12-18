package com.yuzlyn.mdeditor.ui.screen

import android.view.KeyEvent
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.ui.component.buildHCellLayout
import com.yuzlyn.mdeditor.ui.component.buildVerticalColumns
import com.yuzlyn.mdeditor.ui.component.moveCaret
import com.yuzlyn.mdeditor.ui.i18n.appStrings
import org.junit.Assert.assertEquals
import org.junit.Test

class EditorQuickMenuTest {
    private val strings = AppLanguage.ZH_TW.appStrings()

    @Test
    fun `反向選取保留內容與新選取範圍`() {
        val field = TextFieldValue("前文字後", TextRange(3, 1))
        val result = field.insertMarkup(QuickAction.LINK, strings)
        assertEquals("前[文字](https://)後", result.text)
        assertEquals(TextRange(2, 4), result.selection)
        val block = field.insertMarkup(QuickAction.EQUATION, strings)
        assertEquals("前\n\n$$\n文字\n$$\n\n後", block.text)
    }

    @Test
    fun `多行標題取代層級且不修改選區外下一行`() {
        val field = TextFieldValue("# a\nb\nc", TextRange(0, 6))
        assertEquals("### a\n### b\nc", field.prefixLines("### ").text)
        assertEquals("1. # a\n2. b\nc", field.prefixLines("1. ").text)
    }

    @Test
    fun `鍵盤依格位移動且不拆開表情或漏掉文末空欄`() {
        val grid = buildHCellLayout("😀中文稿紙格", 3)
        assertEquals(5, grid.moveCaret(KeyEvent.KEYCODE_DPAD_DOWN, 2))
        val columns = buildVerticalColumns("😀甲\n三四\n", 4)
        assertEquals(2, columns.moveCaret(KeyEvent.KEYCODE_DPAD_DOWN, 0, -1))
        assertEquals(5, columns.moveCaret(KeyEvent.KEYCODE_DPAD_LEFT, 2, -1))
        assertEquals(7, columns.moveCaret(KeyEvent.KEYCODE_DPAD_LEFT, 5, -1))
        assertEquals(2, columns.columnOf[7])
    }
}
