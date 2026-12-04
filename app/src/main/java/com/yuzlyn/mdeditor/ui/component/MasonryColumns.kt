package com.yuzlyn.mdeditor.ui.component

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.settings.NoteLayout

/** 每列的最小可讀寬度。 */
private val MinColumnWidth = 168.dp

/** 再寬也不超過六列：卡片再窄就只剩標題讀得懂。 */
private const val MaxColumns = 6

/** 低於這個寬度（分屏、窄折疊）就退回單列，硬塞兩欄只會讓標題一直截斷。 */
private val MinTwoColumnWidth = 320.dp

/**
 * 列表模式最多並排兩列。
 *
 * 列表模式以前是一列 840dp 置中——平板橫屏時左右各留一大片空白，
 * 同一個螢幕明明放得下兩列「標籤／標題／摘要／日期」的卡片。
 * 封頂兩列而不是跟著寬度一直加：列表卡片的資訊是「一行一項」的閱讀節奏，
 * 超過兩列每行的眼睛位移就開始比往下捲還長。
 */
private const val MaxListColumns = 2

/**
 * 列表模式幾列：內容區夠寬就兩列並排，手機仍然一列。
 *
 * 門檻取 500dp 而不是 600dp：平板（840dp）扣掉 260dp 常駐側欄與左右邊距只剩約 556dp，
 * 若門檻定在 600dp，最該用上兩列的這台機器反而還是一列——那是這次要修掉的浪費。
 * 500dp 時每列約 250dp，仍放得下標題與日期，不會窄到讀不下去。
 */
private val MinTwoColumnListWidth = 500.dp

/**
 * 瀑布流欄數：用「內容區實際拿到的寬度」算，不是整窗寬。
 *
 * 為什麼不用 `StaggeredGridCells.Adaptive(180.dp)`：
 * 360dp 手機扣掉左右各 12dp 邊距只剩 336dp，Adaptive 會算出 1 欄，
 * 瀑布流就退化成單列——和 LIST 長得一模一樣，切換看起來完全沒反應。
 * 168dp 讓 336dp 剛好兩欄（336 / 168 = 2），平板再按同一個基準加欄。
 *
 * 平板有側欄時，呼叫端要先把側欄寬度扣掉再傳進來，否則會多算一欄。
 */
fun masonryColumns(availableWidth: Dp): Int {
    if (availableWidth < MinTwoColumnWidth) return 1
    return (availableWidth / MinColumnWidth).toInt().coerceIn(2, MaxColumns)
}

/** 列表模式欄數：寬螢幕兩列並排，其餘一列。 */
fun listColumns(availableWidth: Dp): Int =
    if (availableWidth >= MinTwoColumnListWidth) MaxListColumns else 1

/**
 * 目前排版對應的欄數。
 *
 * 三個地方會用到（全部筆記、筆記本、書庫）：各自寫一次 `when` 一定有一天只改到兩處，
 * 於是「筆記頁兩列、書庫一列」這種不一致就會出現。集中在這裡，入口只有一個。
 */
fun noteGridColumns(layout: NoteLayout, availableWidth: Dp): Int = when (layout) {
    NoteLayout.MASONRY -> masonryColumns(availableWidth)
    NoteLayout.LIST -> listColumns(availableWidth)
}
