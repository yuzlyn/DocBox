package com.yuzlyn.mdeditor.ui.library

import android.icu.text.Collator
import android.icu.text.RuleBasedCollator
import android.net.Uri
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.yuzlyn.mdeditor.data.book.BookLibrary
import com.yuzlyn.mdeditor.data.book.ShelfBook
import com.yuzlyn.mdeditor.data.book.ShelfFolder
import com.yuzlyn.mdeditor.data.settings.NoteLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class BookSort {
    RECENT,
    TITLE,
    ADDED,
}

internal fun ShelfBook.matchesSearch(keyword: String): Boolean =
    title.contains(keyword, ignoreCase = true) || displayName.contains(keyword, ignoreCase = true)

/** 轉場中的兩頁各自保留書目和捲動位置，掃描更新不會改變頁面識別。 */
internal data class ShelfPage(
    val folder: ShelfFolder?,
    val books: List<ShelfBook>,
    val folders: List<ShelfFolder>,
    private val masonry: LazyStaggeredGridState,
    private val list: LazyStaggeredGridState,
) {
    fun gridFor(layout: NoteLayout) = if (layout == NoteLayout.MASONRY) masonry else list
}

/** 書庫、側欄篩選與獨立搜尋頁共用同一份書目及排序。 */
internal class LibraryShelf(
    val library: BookLibrary,
    private val scope: CoroutineScope,
    sortState: MutableState<BookSort>,
    folderSortState: MutableState<BookSort>,
    private val homeMasonry: LazyStaggeredGridState,
    private val homeList: LazyStaggeredGridState,
    private val folderMasonry: LazyStaggeredGridState,
    private val folderList: LazyStaggeredGridState,
) {
    val covers = BookCoverCache(library)
    private var homeSort by sortState
    private var folderSort by folderSortState

    fun sortFor(folderId: String?) = if (folderId == null) homeSort else folderSort

    // 依卷號排序，例如 2.pdf 在 10.pdf 前面。
    private val titles =
        Collator.getInstance().apply {
            if (this is RuleBasedCollator) numericCollation = true
            strength = Collator.SECONDARY
        }
    private var entries by mutableStateOf<List<ShelfBook>>(emptyList())

    private fun sorted(items: List<ShelfBook>, order: BookSort) =
        when (order) {
            BookSort.RECENT -> items
            BookSort.TITLE -> items.sortedWith(compareBy(titles) { it.title })
            BookSort.ADDED -> items.sortedByDescending { it.addedAt }
        }

    // 搜尋與設定仍使用完整書目。來源登記遺失的書留在首頁。
    val books by derivedStateOf { sorted(entries, homeSort) }
    val folderNames by derivedStateOf { folders.associate { it.id to it.name } }

    fun pageFor(folderId: String?): ShelfPage {
        return if (folderId == null) {
            ShelfPage(
                null,
                books.filterNot { it.folderId in folderNames },
                if (homeSort == BookSort.TITLE) folders.sortedWith(compareBy(titles) { it.name })
                else folders.sortedByDescending { it.addedAt },
                homeMasonry,
                homeList,
            )
        } else {
            ShelfPage(
                folders.firstOrNull { it.id == folderId },
                sorted(entries.filter { it.folderId == folderId }, folderSort),
                emptyList(),
                folderMasonry,
                folderList,
            )
        }
    }

    var folders by mutableStateOf<List<ShelfFolder>>(emptyList())
        private set

    fun reload() {
        folders = library.folders()
        entries = library.books()
    }

    var scanning by mutableStateOf(false)
        private set

    // 跟隨書架宿主，進閱讀器或從資料夾設定返回時仍能完成掃描。
    fun scan(action: suspend () -> Unit) {
        if (scanning) return
        scanning = true
        scope.launch {
            try {
                action()
            } finally {
                scanning = false
            }
        }
    }

    suspend fun addFolder(uri: Uri, fallback: String): ShelfFolder =
        library.addFolder(
            uri,
            fallback,
            onRegistered = {
                folders = library.folders()
                homeMasonry.requestScrollToItem(0)
                homeList.requestScrollToItem(0)
            },
            onPdfsReady = ::publishPdfs,
        )

    suspend fun scanFolder(folder: ShelfFolder) =
        library.scanFolder(folder, onPdfsReady = ::publishPdfs)

    private suspend fun publishPdfs() = withContext(Dispatchers.Main) { reloadAfterScan() }

    suspend fun reloadAfterScan() {
        val (updatedFolders, updatedBooks) =
            withContext(Dispatchers.IO) { library.folders() to library.books() }
        folders = updatedFolders
        entries = updatedBooks
    }

    fun resetFolderScroll() {
        folderMasonry.requestScrollToItem(0)
        folderList.requestScrollToItem(0)
    }

    fun sortBy(page: ShelfPage, option: BookSort) {
        reload()
        if (page.folder == null) homeSort = option else folderSort = option
        page.gridFor(NoteLayout.MASONRY).requestScrollToItem(0)
        page.gridFor(NoteLayout.LIST).requestScrollToItem(0)
    }

    fun onlineChanged() {
        covers.invalidateOnline()
        reload()
    }

    // 最近開啟即時落盤。保留這次瀏覽的順序，Mochi 返回時仍能找到原卡。
    fun recordOpened(book: ShelfBook) {
        if (book.documentUri == null) library.touch(book)
        else scope.launch(Dispatchers.IO) { library.touch(book) }
    }
}

@Composable
internal fun rememberLibraryShelf(library: BookLibrary): LibraryShelf {
    val scope = rememberCoroutineScope()
    val sort = rememberSaveable { mutableStateOf(BookSort.RECENT) }
    // 再推入字型或詞典頁時，導航宿主會移除書庫的組合。捲動狀態與書目一起留在宿主外。
    val masonry = rememberLazyStaggeredGridState()
    val list = rememberLazyStaggeredGridState()
    val folderSort = rememberSaveable { mutableStateOf(BookSort.TITLE) }
    val folderMasonry = rememberLazyStaggeredGridState()
    val folderList = rememberLazyStaggeredGridState()
    return remember(library) {
        LibraryShelf(library, scope, sort, folderSort, masonry, list, folderMasonry, folderList)
    }
}
