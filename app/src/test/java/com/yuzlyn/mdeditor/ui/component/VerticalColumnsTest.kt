package com.yuzlyn.mdeditor.ui.component

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.yuzlyn.mdeditor.data.note.TaskLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 直排的欄切分：除了「填滿就換欄」，還要守住避頭尾—— 標點不能落在欄首、前引號不能留在欄尾，而且任何情況都不能切出空欄。 */
class VerticalColumnsTest {

    private fun ranges(columns: VerticalColumns): List<IntRange> =
        columns.starts.indices.map { columns.starts[it] until columns.ends[it] }

    @Test
    fun `欄滿就換欄`() {
        val columns = buildVerticalColumns("一二三四五六七八九十", rows = 4)

        assertEquals(listOf(0 until 4, 4 until 8, 8 until 10), ranges(columns))
        assertEquals(listOf(1, 0, 0), columns.lineOf.toList())
    }

    @Test
    fun `句號不會落在欄首`() {
        val text = "一二三四。五六"
        val columns = buildVerticalColumns(text, rows = 4)

        // 照字數會斷在「四」之後，但下一欄開頭就變成「。」→ 往回退一個字。
        assertEquals(0 until 3, ranges(columns).first())
        assertEquals('四', text[columns.starts[1]])
        assertEquals('。', text[columns.starts[1] + 1])
    }

    @Test
    fun `前括號不會留在欄尾`() {
        val text = "一二三（四五"
        val columns = buildVerticalColumns(text, rows = 4)

        assertEquals(0 until 3, ranges(columns).first())
        assertEquals('（', text[columns.starts[1]])
    }

    @Test
    fun `逗號頓號引號都不落欄首`() {
        val text = "一二三，四五六、七八九」十"
        val columns = buildVerticalColumns(text, rows = 3)

        columns.starts.drop(1).forEach { start ->
            val first = text[start]
            assertTrue("第 $start 個字元是禁則字元：$first", first !in "。，、．,；：？！）］｝」』】")
        }
    }

    @Test
    fun `換行會換欄並遞增行號`() {
        val columns = buildVerticalColumns("一二三四\n五六", rows = 2)

        assertEquals(listOf(0 until 2, 2 until 4, 5 until 7), ranges(columns))
        // 第一欄是第 1 行、折行續欄不編號、換行後是第 2 行。
        assertEquals(listOf(1, 0, 2), columns.lineOf.toList())
    }

    @Test
    fun `連續標點也不會切出空欄`() {
        val columns = buildVerticalColumns("。。。一二", rows = 2)

        ranges(columns).forEach { range -> assertTrue("出現空欄：$range", range.first <= range.last) }
        assertEquals(0 until 1, ranges(columns).first())
    }

    @Test
    fun `每個字元都落在自己那一欄的範圍內`() {
        val text = "直排測試，含標點。「引號」與（括號）還有換行\n第二行文字。"
        val rows = 5
        val columns = buildVerticalColumns(text, rows)

        assertEquals(text.length, columns.columnOf.size - 1)
        for (index in text.indices) {
            val column = columns.columnOf[index]
            assertTrue("字元 $index 沒有被分欄", column in columns.starts.indices)
            if (index < columns.ends[column]) {
                assertTrue(index >= columns.starts[column])
                assertTrue("列號超出範圍：${columns.rowOf[index]}", columns.rowOf[index] < rows)
            } else {
                // 換行符掛在該欄結尾，游標停在換行後時才畫得出來。
                assertEquals(columns.ends[column], index)
                assertEquals('\n', text[index])
            }
        }
    }

    @Test
    fun `空文字也有一欄可以放游標`() {
        val columns = buildVerticalColumns("", rows = 10)

        assertEquals(1, columns.count)
        assertEquals(0, columns.columnOf[0])
    }

    @Test
    fun `emoji 只佔一格`() {
        // 😀 在 UTF-16 是兩個 char；照 char 切會變成上下兩個方塊。
        val text = "😀😀😀"
        val columns = buildVerticalColumns(text, rows = 2)

        assertEquals(2, columns.count)
        assertEquals(2, columns.rowsOf(0))
        assertEquals(1, columns.rowsOf(1))
        assertEquals("😀\n😀", columns.columnText(text, 0))
        assertEquals("😀", columns.columnText(text, 1))
    }

    @Test
    fun `游標落在代理對中間也指同一格`() {
        val text = "a😀b"
        val columns = buildVerticalColumns(text, rows = 4)

        // 0='a'、1..2='😀'（代理對）、3='b'：中間那個 offset 不該被算成新的列。
        assertEquals(columns.rowOf[0], 0)
        assertEquals(columns.rowOf[1], 1)
        assertEquals(columns.rowOf[2], 1)
        assertEquals(columns.rowOf[3], 2)
        assertEquals(columns.columnOf[1], columns.columnOf[2])
    }

    @Test
    fun `grapheme 邊界不會切開代理對`() {
        assertEquals(listOf(0, 1, 3, 4), graphemeStarts("a😀b").toList())
        assertEquals(listOf(0), graphemeStarts("").toList())
    }

    @Test
    fun `emoji 與中文混排時列數正確`() {
        val text = "一😀二😀三"
        val columns = buildVerticalColumns(text, rows = 3)

        assertEquals(2, columns.count)
        assertEquals("一\n😀\n二", columns.columnText(text, 0))
        assertEquals("😀\n三", columns.columnText(text, 1))
    }

    @Test
    fun `外部传入字格边界与自行计算的结果一致`() {
        // 键盘升降只换列数、文字没变，字格边界可以重用；这条守住「重用不会改变分栏」。
        val text = "一二😀三\n四五"
        val auto = buildVerticalColumns(text, rows = 3)
        val reused = buildVerticalColumns(text, rows = 3, cells = graphemeStarts(text))

        assertEquals(auto.starts.toList(), reused.starts.toList())
        assertEquals(auto.ends.toList(), reused.ends.toList())
        assertEquals(auto.cellStarts.toList(), reused.cellStarts.toList())
        assertEquals(auto.cellEnds.toList(), reused.cellEnds.toList())
        assertEquals(auto.lineOf.toList(), reused.lineOf.toList())
        assertEquals(auto.columnText(text, 0), reused.columnText(text, 0))
    }

    @Test
    fun `同一段文字换列数后分栏会不同`() {
        // 重排的本质：文字没动，列数一变，每一栏装的内容就变了。
        val text = "一二三四五六"
        val wide = buildVerticalColumns(text, rows = 3)
        val narrow = buildVerticalColumns(text, rows = 2)

        assertEquals(2, wide.count)
        assertEquals(3, narrow.count)
        assertEquals("一\n二\n三", wide.columnText(text, 0))
        assertEquals("一\n二", narrow.columnText(text, 0))
    }

    @Test
    fun `點字格下半部會放到該字之後`() {
        val text = "一二三"
        val columns = buildVerticalColumns(text, rows = 3)
        val height = 100f

        // 上半部＝放在這個字前面；下半部＝放在它後面（最後一個字才點得到）。
        assertEquals(0, caretOffsetForTap(columns, 0, 10f, height, text.length))
        assertEquals(1, caretOffsetForTap(columns, 0, 60f, height, text.length))
        // 第二格：上半部→「二」之前(1)，下半部→「二」之後(2)。
        assertEquals(1, caretOffsetForTap(columns, 0, 110f, height, text.length))
        assertEquals(2, caretOffsetForTap(columns, 0, 160f, height, text.length))
        // 最後一格的下半部→整欄尾端(3)，也就是「點得到最後一個字」。
        assertEquals(3, caretOffsetForTap(columns, 0, 260f, height, text.length))
    }

    @Test
    fun `含 emoji 時不會把游標放進代理對中間`() {
        val text = "😀好"
        val columns = buildVerticalColumns(text, rows = 2)
        val height = 100f

        assertEquals(0, caretOffsetForTap(columns, 0, 10f, height, text.length))
        // 點 emoji 的下半部：必須跳到「好」的起點（2），不是 1（代理對中間）。
        assertEquals(2, caretOffsetForTap(columns, 0, 60f, height, text.length))
        assertEquals(3, caretOffsetForTap(columns, 0, 160f, height, text.length))
    }

    @Test
    fun `點到欄底以下會落在欄尾`() {
        val text = "一二三四五六"
        val columns = buildVerticalColumns(text, rows = 3)

        assertEquals(3, caretOffsetForTap(columns, 0, 5000f, 100f, text.length))
    }

    @Test
    fun `點在文字下方的空白也只到欄尾`() {
        // 空白處的 row 遠大於這一欄的字數，落點不能被 +1 推出欄尾。
        val text = "一二三四五六"
        val columns = buildVerticalColumns(text, rows = 3)

        assertEquals(3, caretOffsetForTap(columns, 0, 5050f, 100f, text.length))
        assertEquals(6, caretOffsetForTap(columns, 1, 7050f, 100f, text.length))
    }

    @Test
    fun `點在最後一格的下半部算是點在行尾`() {
        val text = "一二三四五六"
        val columns = buildVerticalColumns(text, rows = 3)
        val height = 100f

        // 第三格是這一欄的最後一格：下半部＝行尾。
        val tail = caretForTap(columns, 0, 260f, height, text.length)
        assertEquals(3, tail.offset)
        assertTrue(tail.atTail)

        // 第二格的下半部只是字與字之間，不是行尾。
        val middle = caretForTap(columns, 0, 160f, height, text.length)
        assertEquals(2, middle.offset)
        assertTrue(!middle.atTail)

        // 點在欄底以下的空白，一樣算行尾。
        assertTrue(caretForTap(columns, 0, 5000f, height, text.length).atTail)
    }

    @Test
    fun `行尾的游標畫在欄尾而不是下一欄欄首`() {
        val text = "一二三四五六"
        val columns = buildVerticalColumns(text, rows = 3)
        val tap = caretForTap(columns, 0, 260f, 100f, text.length)

        val tail = tailCaretColumn(columns, tap.offset, tap.offset)
        assertEquals(0, tail)
        // 欄尾：畫在第三列（最後一格的下方）。
        assertEquals(3, caretRowInColumn(columns, 0, tap.offset, tail))
        // 下一欄這一帧不畫，否則同一個位置會同時出現兩個游標。
        assertEquals(-1, caretRowInColumn(columns, 1, tap.offset, tail))
    }

    @Test
    fun `沒有行尾提示時畫在下一欄欄首`() {
        val text = "一二三四五六"
        val columns = buildVerticalColumns(text, rows = 3)

        // offset 3 同時是第一欄的欄尾與第二欄的欄首。
        assertEquals(-1, caretRowInColumn(columns, 0, 3, -1))
        assertEquals(0, caretRowInColumn(columns, 1, 3, -1))
    }

    @Test
    fun `換行前的位置也畫得出游標`() {
        val text = "一二\n三四"
        val columns = buildVerticalColumns(text, rows = 3)

        // '\n' 掛在第一欄欄尾、不屬於第二欄；沒有人接手時要畫在第一欄的欄尾。
        assertEquals(2, columns.ends[0])
        assertEquals(-1, caretRowInColumn(columns, 1, 2, -1))
        assertEquals(2, caretRowInColumn(columns, 0, 2, -1))
    }

    @Test
    fun `行尾提示在游標移開後失效`() {
        val text = "一二三四五六"
        val columns = buildVerticalColumns(text, rows = 3)

        assertEquals(0, tailCaretColumn(columns, 3, 3))
        // 游標被輸入法搬到別的位置。
        assertEquals(-1, tailCaretColumn(columns, 4, 3))
        // 沒有提示時（點的是行首、或剛打開檔案）也畫在下一欄。
        assertEquals(-1, tailCaretColumn(columns, 3, -1))
    }

    @Test
    fun `重新分欄後行尾提示改用新的欄`() {
        val text = "一二三四五六"
        // 鍵盤收起時列數變多，同一個 offset 會落到另一欄的欄尾，甚至不再是欄尾。
        val taller = buildVerticalColumns(text, rows = 4)

        assertEquals(4, taller.ends[0])
        // 3 已經不是任何一欄的欄尾（第一欄到 4、第二欄到 6）。
        assertEquals(-1, tailCaretColumn(taller, 3, 3))
        // 4 變成第一欄的欄尾，提示跟著指到第一欄，而不是原本記下的欄號。
        assertEquals(0, tailCaretColumn(taller, 4, 4))
    }

    @Test
    fun `游標停在代理對中間會被推到字格邊界`() {
        val text = "a😀b"
        // offset 2 落在高位與低位代理之間，是非法的插入點。
        val snapped = snapSelection(TextFieldValue(text, TextRange(2)))

        assertEquals(1, snapped.selection.start)
    }

    @Test
    fun `合法游標位置不會被改動`() {
        val text = "a😀b"
        val value = TextFieldValue(text, TextRange(3))

        assertEquals(3, snapSelection(value).selection.start)
    }

    @Test
    fun `長按中文選一整個詞`() {
        val text = "滑鼠"
        val columns = buildVerticalColumns(text, rows = 10)

        // 按住詞的第二個字，也要把整個詞圈起來，而不是只選一格。
        assertEquals(0 to 2, selectionUnitAt(text, columns, 1))
    }

    @Test
    fun `沒有中文詞典時過長的詞退回單字`() {
        // 8 個字：桌面 JVM 的 BreakIterator 會整串當成一詞，超過上限就只選一格。
        // Android 的 ICU 有詞典，實際會切成「滑鼠／充電器／壞掉／了」之類的詞。
        val text = "滑鼠充電器壞掉了"
        val columns = buildVerticalColumns(text, rows = 10)

        assertEquals(2 to 3, selectionUnitAt(text, columns, 2))
    }

    @Test
    fun `長按英文選一整個詞`() {
        val text = "hello world"
        val columns = buildVerticalColumns(text, rows = 4)

        // 拉丁語系有空白分詞，整詞選取才不必逐字拖。
        assertEquals(6 to 11, selectionUnitAt(text, columns, 8))
        assertEquals(0 to 5, selectionUnitAt(text, columns, 0))
    }

    @Test
    fun `長按空白或標點只選那一格`() {
        val text = "a，b"
        val columns = buildVerticalColumns(text, rows = 4)

        // 標點（offset 1）與最後一個字母（offset 2）都只圈自己那一格。
        assertEquals(1 to 2, selectionUnitAt(text, columns, 1))
        assertEquals(2 to 3, selectionUnitAt(text, columns, 2))
    }

    @Test
    fun `長按 emoji 不會把它切成半個`() {
        val text = "a😀b"
        val columns = buildVerticalColumns(text, rows = 4)

        // 代理對佔兩個 char，選取邊界必須落在字格上（1..3），不能是 1..2。
        assertEquals(1 to 3, selectionUnitAt(text, columns, 1))
    }

    @Test
    fun `空內容沒有可選的單位`() {
        val columns = buildVerticalColumns("", rows = 4)

        assertEquals(0 to 0, selectionUnitAt("", columns, 0))
    }

    @Test
    fun `長按換行不會選中看不見的字`() {
        val columns = buildVerticalColumns("一二\n三四", rows = 3)

        // 換行沒有字格；若把它當成一個字，工具列會顯示「已選 1 字」但畫面全空。
        assertEquals(2 to 2, selectionUnitAt("一二\n三四", columns, 2))
    }

    @Test
    fun `手指進入新的一格就立刻被選進來`() {
        // 一欄四格：第 0 欄是「一二三四」，第 1 欄是「五六七八」。
        val columns = buildVerticalColumns("一二三四五六七八", rows = 4)
        val anchor = 0 to 1 // 長按選中「一」

        // 手指移到第 1 格（「二」）：立刻變成兩個字。
        // 舊版用插入點判定，要越過「二」的中線才會前進，這裡釘住「進格即選」。
        assertEquals(0 to 2, selectionRangeByCell(columns, anchor, 1))
        // 繼續往下：第 3 格（「四」）→ 選到欄尾。
        assertEquals(0 to 4, selectionRangeByCell(columns, anchor, 3))
        // 跨到下一欄的第 4 格（「五」）：範圍接著延伸，不會跳回原點。
        assertEquals(0 to 5, selectionRangeByCell(columns, anchor, 4))
        // 手指還壓在錨點那一格時維持原本的詞，不會抖成半個字。
        assertEquals(0 to 1, selectionRangeByCell(columns, anchor, 0))
    }

    @Test
    fun `往回拖只動開頭那一端`() {
        val columns = buildVerticalColumns("一二三四五六七八", rows = 4)
        val anchor = 4 to 5 // 長按選中「五」

        // 手指往上回到第 0 格（「一」）：開頭退到 0，尾巴固定。
        assertEquals(0 to 5, selectionRangeByCell(columns, anchor, 0))
        // 往下一格（「六」）：尾巴伸到 6，開頭固定。
        assertEquals(4 to 6, selectionRangeByCell(columns, anchor, 5))
    }

    @Test
    fun `按在字的下半部仍然選這一個字`() {
        val text = "一二三四五六七八"
        val columns = buildVerticalColumns(text, rows = 4)

        // 舊版用插入點當錨點：按在「二」的下半部，插入點會前進到「三」，
        // 於是長按「二」卻圈走「三」。這裡改成先取字格、再取該格的起點。
        // 第 1 格佔 y=20..40；壓在 35（下半部）仍然算「二」。
        val pressCell = cellAtPointer(columns, 0, y = 35f, cellHeight = 20f)
        assertEquals(1, pressCell)
        assertEquals(1 to 2, selectionUnitAt(text, columns, columns.cells[pressCell]))
    }

    @Test
    fun `手指落在哪一格就是哪一格`() {
        val columns = buildVerticalColumns("一二三四五六七八", rows = 4)

        // 第 0 欄：格高 20，y 落在哪一段就是哪一格。
        assertEquals(0, cellAtPointer(columns, 0, y = 0f, cellHeight = 20f))
        assertEquals(0, cellAtPointer(columns, 0, y = 19.9f, cellHeight = 20f))
        assertEquals(1, cellAtPointer(columns, 0, y = 20f, cellHeight = 20f))
        assertEquals(3, cellAtPointer(columns, 0, y = 79f, cellHeight = 20f))
        // 手指滑出欄底：夾在這一欄的最後一格，不會選到下一欄的字。
        assertEquals(3, cellAtPointer(columns, 0, y = 500f, cellHeight = 20f))

        // 第 1 欄從第 4 格開始。
        assertEquals(4, cellAtPointer(columns, 1, y = 0f, cellHeight = 20f))
        assertEquals(5, cellAtPointer(columns, 1, y = 25f, cellHeight = 20f))
        assertEquals(7, cellAtPointer(columns, 1, y = 500f, cellHeight = 20f))
    }

    @Test
    fun `手指在同一欄內不會換欄`() {
        assertEquals(2, columnAtPointer(2, 0f, 100f, 5))
        assertEquals(2, columnAtPointer(2, 99f, 100f, 5))
    }

    @Test
    fun `往左跨一個欄寬就換到下一欄`() {
        assertEquals(3, columnAtPointer(2, -1f, 100f, 5))
        assertEquals(4, columnAtPointer(2, -101f, 100f, 5))
        // 拖過頭也要夾在欄數內。
        assertEquals(4, columnAtPointer(2, -1000f, 100f, 5))
    }

    @Test
    fun `往右跨一個欄寬就回到上一欄`() {
        assertEquals(1, columnAtPointer(2, 100f, 100f, 5))
        assertEquals(0, columnAtPointer(0, 100f, 100f, 5))
    }

    @Test
    fun `選取只在相交的欄上畫底色`() {
        val text = "一二三四五六七八九"
        val columns = buildVerticalColumns(text, rows = 3)

        // 只選第 1 欄中間那一格：左右兩欄都不該有底色。
        // 舊寫法只比頭尾 offset，會讓全篇每一欄都塗上一段。
        val selection = TextRange(4, 5)
        assertEquals(null, selectedRowBounds(columns, 0, selection))
        assertEquals(1 to 2, selectedRowBounds(columns, 1, selection))
        assertEquals(null, selectedRowBounds(columns, 2, selection))
    }

    @Test
    fun `跨欄選取的每一欄只回自己的列範圍`() {
        val text = "一二三四五六七八九"
        val columns = buildVerticalColumns(text, rows = 3)

        // 從第 1 欄第 2 列選到第 2 欄第 1 列：
        // 起欄選到欄尾（1..3），末欄從欄首選到第 1 列（0..1）。
        val selection = TextRange(4, 7)
        assertEquals(1 to 3, selectedRowBounds(columns, 1, selection))
        assertEquals(0 to 1, selectedRowBounds(columns, 2, selection))
    }

    @Test
    fun `選取範圍外的下一行不會被塗色`() {
        val columns = buildVerticalColumns("一二\n三四", rows = 3)

        // 只選第一行（0..2），第二行所在的欄完全不該有底色。
        val selection = TextRange(0, 2)
        assertEquals(0 to 2, selectedRowBounds(columns, 0, selection))
        assertEquals(null, selectedRowBounds(columns, 1, selection))
    }

    @Test
    fun taskMarkersAcrossWrappedColumnsAndBlankLines() {
        val text = "序🌿\n\n    - [x] 一二三四\n一般文字\n- [ ] 尾"
        val tasks = TaskLines.parse(text)
        val columns = buildVerticalColumns(text, rows = 3)
        val markers =
            columns.starts.indices.mapNotNull { index ->
                columns.markerIn(index, tasks)?.let { (row, task, checked) ->
                    assertEquals(task.boxStart, columns.cells[columns.cellStarts[index] + row])
                    assertEquals(task.checked, checked)
                    task
                }
            }
        assertEquals(2, tasks.size)
        assertEquals(tasks, markers)
        for (offset in 0..text.length) {
            val expected = tasks.firstOrNull { offset in it.lineStart..it.lineEnd }
            assertEquals(expected, TaskLines.at(tasks, offset))
        }
    }
}
