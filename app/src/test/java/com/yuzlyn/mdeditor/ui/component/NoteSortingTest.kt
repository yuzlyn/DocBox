package com.yuzlyn.mdeditor.ui.component

import com.yuzlyn.mdeditor.data.NoteModel
import com.yuzlyn.mdeditor.data.settings.NoteSort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 排序規則的守門測試。
 *
 * 這裡守的是一個具體的使用者回報：「筆記頁切換排序方式沒動畫」，追下去發現 **不只沒動畫，三個選項裡有兩個排出來一模一樣**——畫面當然不會有任何變化， 卡片沒有位移，`animateItem`
 * 也就沒有東西可以演。
 *
 * 所以測試的重點不是「排序有沒有照時間排」，而是：
 * 1. 三個選項對同一批資料必須給出**三種不同順序**（否則切換等於沒切）；
 * 2. 同分的項目要穩定（不能每次重排就自己換位，那會讓畫面一直抖）。
 */
class NoteSortingTest {

    private fun note(id: String, title: String, createdAt: Long, lastModified: Long) =
        NoteModel(
            id = id,
            title = title,
            uriString = "content://test/$id",
            content = "",
            notebookTag = "本",
            lastModified = lastModified,
            createdAt = createdAt,
        )

    /**
     * 刻意讓三種排序兩兩不同：
     * - 標題序：Alpha / Bravo / Charlie → bravo, alpha, charlie
     * - 建立序：charlie 最新
     * - 修改序：alpha 最新
     */
    private val sample =
        listOf(
            note("a", "Alpha", createdAt = 100L, lastModified = 300L),
            note("b", "bravo", createdAt = 200L, lastModified = 100L),
            note("c", "Charlie", createdAt = 300L, lastModified = 200L),
        )

    @Test
    fun customSortsByTitleIgnoringCase() {
        // 不帶 Locale 的 lowercase() 走 Locale.ROOT；
        // 大小寫混排時必須是 "bravo" 排在 "Alpha" 與 "Charlie" 之間。
        val ids = sortNotes(sample, NoteSort.CUSTOM).map { it.id }
        assertEquals(listOf("a", "b", "c"), ids)
    }

    @Test
    fun createdSortsNewestFirst() {
        val ids = sortNotes(sample, NoteSort.CREATED).map { it.id }
        assertEquals(listOf("c", "b", "a"), ids)
    }

    @Test
    fun modifiedSortsNewestFirst() {
        val ids = sortNotes(sample, NoteSort.MODIFIED).map { it.id }
        assertEquals(listOf("a", "c", "b"), ids)
    }

    /**
     * 這個才是回報的那個 bug：任何兩個選項排出來的順序不能相同。
     *
     * 以前 `CUSTOM` 直接回傳資料庫原樣，而查詢是 `ORDER BY lastModified DESC`， 於是 `CUSTOM` 與 `MODIFIED`
     * 完全一致——切換時畫面紋絲不動。
     */
    @Test
    fun everySortOptionProducesADifferentOrder() {
        val orders = NoteSort.entries.map { sortNotes(sample, it).map { note -> note.id } }
        assertEquals(
            "三個排序選項必須各自給出不同順序，否則切換時不會有任何卡片位移",
            NoteSort.entries.size,
            orders.distinct().size,
        )
        assertNotEquals(orders[0], orders[1])
        assertNotEquals(orders[0], orders[2])
        assertNotEquals(orders[1], orders[2])
    }

    /** 同分時以 id 決勝：否則穩定排序會沿用輸入順序，輸入順序並不保證。 */
    @Test
    fun tiesAreBrokenByIdSoOrderIsStable() {
        val tied =
            listOf(
                note("z", "Same", createdAt = 100L, lastModified = 100L),
                note("a", "Same", createdAt = 100L, lastModified = 100L),
                note("m", "Same", createdAt = 100L, lastModified = 100L),
            )
        val expected = listOf("a", "m", "z")
        assertEquals(expected, sortNotes(tied, NoteSort.CUSTOM).map { it.id })
        assertEquals(expected, sortNotes(tied, NoteSort.CREATED).map { it.id })
        assertEquals(expected, sortNotes(tied, NoteSort.MODIFIED).map { it.id })
        // 換一個輸入順序，結果必須一樣。
        assertEquals(expected, sortNotes(tied.reversed(), NoteSort.MODIFIED).map { it.id })
    }

    /** 空清單與單篇不能例外；這兩個分支以前會走不同的 `sortedWith` 路徑。 */
    @Test
    fun emptyAndSingleItemStaySafe() {
        NoteSort.entries.forEach { sort ->
            assertEquals(emptyList<NoteModel>(), sortNotes(emptyList(), sort))
            assertEquals(listOf("a"), sortNotes(sample.take(1), sort).map { it.id })
        }
    }
}
