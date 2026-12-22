package com.yuzlyn.mdeditor.ui.library

import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.yuzlyn.mdeditor.data.book.BookLibrary
import com.yuzlyn.mdeditor.data.book.ShelfBook
import java.util.Locale

internal enum class BookSort {
    RECENT,
    TITLE,
    ADDED,
}

internal fun ShelfBook.matchesSearch(keyword: String): Boolean =
    title.contains(keyword, ignoreCase = true) || displayName.contains(keyword, ignoreCase = true)

/** 書庫、側欄篩選與獨立搜尋頁共用同一份書目及排序。 */
internal class LibraryShelf(
    val library: BookLibrary,
    sortState: MutableState<BookSort>,
    val masonryState: LazyStaggeredGridState,
    val listState: LazyStaggeredGridState,
) {
    val covers = BookCoverCache(library)
    var sort by sortState
        private set

    private var entries by mutableStateOf<List<ShelfBook>>(emptyList())
    val books by derivedStateOf {
        when (sort) {
            BookSort.RECENT -> entries // BookLibrary.books() 已按最近開啟或加入時間排序。
            BookSort.TITLE -> entries.sortedBy { it.title.lowercase(Locale.getDefault()) }
            BookSort.ADDED -> entries.sortedByDescending { it.addedAt }
        }
    }

    fun reload() {
        entries = library.books()
    }

    fun sortBy(option: BookSort) {
        reload()
        sort = option
        masonryState.requestScrollToItem(0)
        listState.requestScrollToItem(0)
    }

    fun onlineChanged() {
        covers.invalidateOnline()
        reload()
    }

    // 最近開啟即時落盤。保留這次瀏覽的順序，Mochi 返回時仍能找到原卡。
    fun recordOpened(book: ShelfBook) {
        library.touch(book)
    }
}

@Composable
internal fun rememberLibraryShelf(library: BookLibrary): LibraryShelf {
    val sort = rememberSaveable { mutableStateOf(BookSort.RECENT) }
    // 再推入字型或詞典頁時，導航宿主會移除書庫的組合。捲動狀態與書目一起留在宿主外。
    val masonry = rememberLazyStaggeredGridState()
    val list = rememberLazyStaggeredGridState()
    return remember(library) { LibraryShelf(library, sort, masonry, list) }
}
