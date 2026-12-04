package com.yuzlyn.mdeditor.ui.component

import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.settings.NoteLayout
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 瀑布流欄數的守門測試。
 *
 * 這些數字不是隨便挑的：上一版用 `StaggeredGridCells.Adaptive(180.dp)`，
 * 360dp 手機扣掉左右 12dp 內邊距後只剩 336dp，只算出一列，
 * 瀑布流退化成單列、和列表長得一模一樣，排版切換看起來就完全失效。
 * 這裡把「手機必須兩列」釘死，避免有人再把基準改大。
 */
class MasonryColumnsTest {

    @Test
    fun phone360KeepsTwoColumns() {
        // 360dp 視窗 - 左右各 12dp。
        assertEquals(2, masonryColumns(336.dp))
    }

    @Test
    fun narrowSplitScreenFallsBackToSingleColumn() {
        // 分屏只剩 280dp 時硬塞兩欄，標題會被截到看不懂。
        assertEquals(1, masonryColumns(280.dp))
    }

    @Test
    fun widerScreensAddColumns() {
        assertEquals(2, masonryColumns(411.dp - 24.dp))
        assertEquals(3, masonryColumns(600.dp - 24.dp))
        assertEquals(4, masonryColumns(840.dp - 24.dp))
    }

    @Test
    fun columnCountIsCapped() {
        assertEquals(6, masonryColumns(1600.dp))
    }

    @Test
    fun listModeIsSingleColumnOnPhone() {
        // 360dp 手機扣掉左右各 12dp：列表模式仍是一列，硬塞兩列每行只剩 160dp。
        assertEquals(1, listColumns(336.dp))
        assertEquals(1, listColumns(499.dp))
    }

    @Test
    fun listModeGoesTwoColumnsOnWideContent() {
        // 840dp 平板扣掉 260dp 常駐側欄與左右邊距 = 556dp：
        // 這是最該並排的那台機器，門檻不能再高。
        assertEquals(2, listColumns(556.dp))
        assertEquals(2, listColumns(740.dp))
    }

    @Test
    fun listModeNeverGoesBeyondTwoColumns() {
        // 列表卡片的閱讀節奏是一行一項，再寬也停在兩列。
        assertEquals(2, listColumns(1600.dp))
    }

    @Test
    fun gridColumnsFollowLayout() {
        assertEquals(2, noteGridColumns(NoteLayout.MASONRY, 336.dp))
        assertEquals(1, noteGridColumns(NoteLayout.LIST, 336.dp))
        assertEquals(2, noteGridColumns(NoteLayout.LIST, 556.dp))
    }
}
