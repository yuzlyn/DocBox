package com.yuzlyn.mdeditor.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.NoteModel
import com.yuzlyn.mdeditor.data.book.ShelfBook
import com.yuzlyn.mdeditor.ui.library.matchesSearch
import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import com.yuzlyn.mdeditor.ui.component.CircleIconButton
import com.yuzlyn.mdeditor.ui.component.ConstrainedContent
import com.yuzlyn.mdeditor.ui.component.pressRipple
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.AppScaffold
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.Space
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.MochiTextFieldDefaults
import ui.feice.mochi.basic.Text
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

@Composable
fun SearchScreen(
    notes: List<NoteModel>,
    onOpenNote: (String) -> Unit,
    onBack: () -> Unit
) = SearchPage(notes = notes, onOpenNote = onOpenNote, onBack = onBack)

@Composable
internal fun LibrarySearchScreen(
    books: List<ShelfBook>,
    onOpenBook: (ShelfBook) -> Unit,
    onBack: () -> Unit
) = SearchPage(books = books, onOpenBook = onOpenBook, onBack = onBack)

@Composable
internal fun GlobalSearchScreen(
    notes: List<NoteModel>,
    books: List<ShelfBook>,
    onOpenNote: (String) -> Unit,
    onOpenBook: (ShelfBook) -> Unit,
    onBack: () -> Unit
) = SearchPage(notes, books, onOpenNote, onOpenBook, onBack)

@Composable
private fun SearchPage(
    notes: List<NoteModel> = emptyList(),
    books: List<ShelfBook> = emptyList(),
    onOpenNote: ((String) -> Unit)? = null,
    onOpenBook: ((ShelfBook) -> Unit)? = null,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val global = onOpenNote != null && onOpenBook != null
    val placeholder = when {
        global -> strings.searchEverything
        onOpenBook != null -> strings.bookSearch
        else -> strings.searchNotes
    }
    var query by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    var inputSession by remember { mutableIntStateOf(0) }
    LaunchedEffect(inputSession) {
        // 等上一幀的輸入連線關閉，再把焦點交給空白欄位，避免注音組字被送進新欄位。
        if (inputSession > 0) withFrameNanos { }
        focusRequester.requestFocus()
    }

    val keyword = query.trim()
    val noteResults = remember(notes, keyword) {
        if (keyword.isEmpty()) emptyList() else notes.filter {
            it.title.contains(keyword, ignoreCase = true) || it.content.contains(keyword, ignoreCase = true)
        }
    }
    val bookResults = remember(books, keyword) {
        if (keyword.isEmpty()) emptyList() else books.filter { it.matchesSearch(keyword) }
    }

    AppScaffold {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // 左側位置與首頁相同。右側只保留輸入框，聚焦與清除文字都不改變欄寬。
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = Space.s700),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(Space.s700), contentAlignment = Alignment.Center) {
                    BackNavigationIcon(onBack, strings.back)
                }
                // 清除時結束舊的組字工作階段，忽略注音輸入法稍後送回的舊文字。
                val session = inputSession
                key(session) {
                    MochiTextField(
                        value = query,
                        onValueChange = { if (session == inputSession) query = it },
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = Space.s50, end = Space.s150)
                            // 鍵盤模式下略過外層可點擊的膠囊，將焦點直接交給內層輸入框。
                            .focusRequester(focusRequester)
                            .focusProperties { canFocus = false },
                        placeholder = placeholder,
                        shape = MochiCapsule,
                        textStyle = MochiTheme.textStyles.bodyLarge,
                        colors = MochiTextFieldDefaults.colors(
                            container = MochiTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                            placeholder = MochiTheme.colorScheme.onSurfaceVariant
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        clearButton = false,
                        trailing = {
                            Box(Modifier.size(Space.s400), contentAlignment = Alignment.Center) {
                                if (query.isNotEmpty()) {
                                    CircleIconButton(AppIcons.Close, strings.clear) {
                                        focusManager.clearFocus(force = true)
                                        inputSession++
                                        query = ""
                                    }
                                }
                            }
                        }
                    )
                }
            }
            ConstrainedContent(
                maxWidth = if (global) 1120.dp else 720.dp,
                modifier = Modifier.imePadding().padding(horizontal = Space.s200).padding(top = Space.s100)
            ) {
                if (keyword.isEmpty()) {
                    SearchHint(placeholder)
                    return@ConstrainedContent
                }
                val noteItems: LazyListScope.() -> Unit = {
                    items(noteResults, key = { "note/${it.id}" }) { note ->
                        SearchResult(note.title.ifBlank { strings.untitled }, note.content) {
                            onOpenNote?.invoke(note.id)
                        }
                    }
                }
                val bookItems: LazyListScope.() -> Unit = {
                    items(bookResults, key = { "book/${it.id}" }) { book ->
                        SearchResult(book.title.ifBlank { book.displayName }, book.extension) {
                            onOpenBook?.invoke(book)
                        }
                    }
                }
                val noteHeader = "${strings.notesSection} · ${noteResults.size}"
                val bookHeader = "${strings.statsRankingBooks} · ${bookResults.size}"
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    if (global && maxWidth >= 640.dp) {
                        // 兩欄各自捲動，很多筆記命中時也能直接點到第一本書。
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.s250)) {
                            Column(Modifier.weight(1f)) {
                                SectionTitle(noteHeader)
                                if (noteResults.isEmpty()) SearchHint(strings.noMatchNotes)
                                else SearchList(noteItems)
                            }
                            Column(Modifier.weight(1f)) {
                                SectionTitle(bookHeader)
                                if (bookResults.isEmpty()) SearchHint(strings.libraryNoMatch)
                                else SearchList(bookItems)
                            }
                        }
                    } else if (global) {
                        SearchList {
                            item { SectionTitle(noteHeader) }
                            noteItems()
                            item { SectionTitle(bookHeader) }
                            bookItems()
                        }
                    } else if (onOpenBook != null) {
                        if (bookResults.isEmpty()) SearchHint(strings.libraryNoMatch)
                        else SearchList(bookItems)
                    } else {
                        if (noteResults.isEmpty()) SearchHint(strings.noMatchNotes)
                        else SearchList(noteItems)
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchHint(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, style = MochiTheme.textStyles.bodyLarge, color = MochiTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(horizontal = Space.s100, vertical = Space.s150),
        style = MochiTheme.textStyles.titleMedium,
        color = MochiTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SearchList(content: LazyListScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(Space.s150),
        contentPadding = PaddingValues(bottom = Space.s200),
        content = content
    )
}

@Composable
private fun SearchResult(title: String, detail: String, onClick: () -> Unit) {
    val inputMode = LocalInputModeManager.current
    val focusManager = LocalFocusManager.current
    val resultFocus = remember { FocusRequester() }
    val shape = MochiRoundedRectangle(Space.s200)
    val interaction = remember { MutableInteractionSource() }
    AppSurface(
        shape = shape,
        color = MochiTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
            .pressRipple(interactionSource = interaction, shape = shape)
            .focusRequester(resultFocus)
            .clickable(interactionSource = interaction, indication = null) {
                // 鍵盤模式會自動補回焦點，交給選中的卡片可避免焦點跳回輸入框。
                if (inputMode.inputMode == InputMode.Keyboard) resultFocus.requestFocus()
                else focusManager.clearFocus()
                onClick()
            }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Space.s200),
            verticalArrangement = Arrangement.spacedBy(Space.s100)
        ) {
            Text(
                text = title,
                style = MochiTheme.textStyles.titleMedium,
                color = MochiTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (detail.isNotBlank()) {
                Text(
                    text = detail,
                    style = MochiTheme.textStyles.bodyMedium,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
