package com.yuzlyn.mdeditor.ui.component

import com.yuzlyn.mdeditor.data.NoteModel
import com.yuzlyn.mdeditor.data.settings.NoteSort

/**
 * 把筆記清單排成 [sort] 指定的順序。
 *
 * 抽成純函式有兩個原因，兩者都不是「為了漂亮」：
 *
 * 1. **順序必須看得出來。** 資料層的查詢是 `ORDER BY lastModified DESC`，
 *    所以 `CUSTOM` 若只是「原樣回傳」，排出來會與 `MODIFIED` 一模一樣——
 *    三個選項裡有兩個結果相同，使用者連點幾次都看不到畫面變化。
 *    這裡把 `CUSTOM` 定義成「按標題」（`sortCustom` 文案也一起改成「標題」）：
 *    那才是「我要自己找某一篇」時預期的順序。真要做成可拖曳的手動排序，
 *    需要新的資料庫欄位＋遷移＋拖拽互動，是另一個量級的改動。
 * 2. **它同時是排序動畫的前提。** 清單換順序時 `Modifier.animateItem` 只會
 *    把「位置變了」的卡片搬過去；如果新舊順序一樣，就沒有任何卡片會動，
 *    看起來就是「排序沒反應」。順序真的不同，位移才看得見。
 *
 * 第二排序鍵一律帶 `id`：只比時間時，同一秒建立的幾篇會前後跳動
 * （`sortedBy` 是穩定排序，但輸入清單本身的順序不保證），
 * 多一個 id 之後同分的項目每次都會落在相同位置。
 *
 * `lowercase()` 不帶 Locale：Kotlin 的無參數版本走 `Locale.ROOT`，
 * 不受系統語言影響。若改成 `lowercase(Locale.getDefault())`，
 * 土耳其語系的 `I` 會變成 `ı`，同一批筆記在不同語言下排序就不同。
 */
fun sortNotes(notes: List<NoteModel>, sort: NoteSort): List<NoteModel> = when (sort) {
    NoteSort.CUSTOM -> notes.sortedWith(
        compareBy({ it.title.lowercase() }, { it.id })
    )
    NoteSort.CREATED -> notes.sortedWith(
        compareByDescending<NoteModel> { it.createdAt }.thenBy { it.id }
    )
    NoteSort.MODIFIED -> notes.sortedWith(
        compareByDescending<NoteModel> { it.lastModified }.thenBy { it.id }
    )
}
