package com.yuzlyn.mdeditor.ui.library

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

internal enum class BookSort { RECENT, TITLE, ADDED }

internal fun ShelfBook.matchesSearch(keyword: String): Boolean =
    title.contains(keyword, ignoreCase = true) || displayName.contains(keyword, ignoreCase = true)

/** 書庫、側欄篩選與獨立搜尋頁共用同一份書目及排序。 */
internal class LibraryShelf(val library: BookLibrary, sortState: MutableState<BookSort>) {
    val covers = BookCoverCache(library)
    var sort by sortState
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

    fun onlineChanged() {
        covers.invalidateOnline()
        reload()
    }

    fun recordOpened(book: ShelfBook) {
        library.touch(book)
        reload()
    }
}

@Composable
internal fun rememberLibraryShelf(library: BookLibrary): LibraryShelf {
    val sort = rememberSaveable { mutableStateOf(BookSort.RECENT) }
    return remember(library) { LibraryShelf(library, sort) }
}
