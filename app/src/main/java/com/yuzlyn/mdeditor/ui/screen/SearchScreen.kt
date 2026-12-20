package com.yuzlyn.mdeditor.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import com.yuzlyn.mdeditor.ui.theme.appScrollPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.yuzlyn.mdeditor.data.source.*
import com.yuzlyn.mdeditor.ui.library.SourceActionButton
import com.yuzlyn.mdeditor.ui.library.SourceActions
import com.yuzlyn.mdeditor.ui.library.SourceVerificationRow
import com.yuzlyn.mdeditor.ui.library.SourcePanel
import com.yuzlyn.mdeditor.ui.library.SourceDetails
import com.yuzlyn.mdeditor.ui.library.caption
import com.yuzlyn.mdeditor.ui.library.explain
import com.yuzlyn.mdeditor.ui.library.filteredSources
import com.yuzlyn.mdeditor.ui.library.sourceFilter
import ui.feice.mochi.list.MochiListRow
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.NoteModel
import com.yuzlyn.mdeditor.data.book.ShelfBook
import com.yuzlyn.mdeditor.ui.library.matchesSearch
import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import com.yuzlyn.mdeditor.ui.component.CircleIconButton
import com.yuzlyn.mdeditor.ui.component.ConstrainedContent
import com.yuzlyn.mdeditor.ui.component.SearchResultCard
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.AppScaffold
import com.yuzlyn.mdeditor.ui.theme.Space
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.MochiTextFieldDefaults
import ui.feice.mochi.basic.Text
import ui.feice.mochi.shape.MochiCapsule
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
    onBack: () -> Unit,
    onSaved: () -> Unit = {}
) = SearchPage(books = books, onOpenBook = onOpenBook, onBack = onBack, onSaved = onSaved)

@Composable
internal fun GlobalSearchScreen(
    notes: List<NoteModel>,
    books: List<ShelfBook>,
    onOpenNote: (String) -> Unit,
    onOpenBook: (ShelfBook) -> Unit,
    onBack: () -> Unit,
    onSaved: () -> Unit = {}
) = SearchPage(notes, books, onOpenNote, onOpenBook, onBack, onSaved)

@Composable
internal fun SearchPage(
    notes: List<NoteModel> = emptyList(),
    books: List<ShelfBook> = emptyList(),
    onOpenNote: ((String) -> Unit)? = null,
    onOpenBook: ((ShelfBook) -> Unit)? = null,
    onBack: () -> Unit,
    onSaved: () -> Unit = {},
    store: SourceStore = SourceStore.get(LocalContext.current),
    engine: SourceAdapter = store.engine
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
    val keyboard = LocalSoftwareKeyboardController.current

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

    // Never run an online query on typing, restoration or global IME submission.
    var sources by remember { mutableStateOf(emptyList<Source>()) }
    LaunchedEffect(store, onOpenBook != null) {
        if (onOpenBook != null) sources = store.list().filter { it.enabled }
    }
    var allowed by remember(sources) { mutableStateOf(sources.take(32).map { it.id }.toSet()) }
    val eligible = remember(sources, allowed) { sources.filter { it.id in allowed } }
    var choosing by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf<List<Hit>?>(null) }
    var request by remember(keyword, allowed) { mutableIntStateOf(0) }
    var page by remember(keyword, allowed) { mutableIntStateOf(1) }
    var outcomes by remember(keyword, allowed) { mutableStateOf(emptyList<SearchOutcome>()) }
    var previous by remember(keyword, allowed) { mutableStateOf(emptyList<Hit>()) }
    val previousIds = remember(previous) { previous.mapTo(hashSetOf()) { it.id } }
    val hits = remember(previous, outcomes) {
        (previous + outcomes.flatMap { it.books }).distinctBy { it.id }.groupBy { it.group }.values.toList()
    }
    fun searchInProgress() = request > 0 && outcomes.size < eligible.size
    val searching = searchInProgress()
    fun submit(next: Boolean = false) {
        focusManager.clearFocus()
        if (searchInProgress() || eligible.isEmpty() || keyword.isEmpty()) return
        previous = if (next) hits.flatten() else emptyList()
        page = if (next) page + 1 else 1
        outcomes = emptyList()
        request++
    }
    LaunchedEffect(keyword, allowed, request) {
        if (request > 0) engine.searchAll(eligible, keyword, page).collect { result -> outcomes = outcomes + result }
    }
    var filter by remember(choosing) { mutableStateOf("") }
    val visibleSources = filteredSources(sources, filter)
    if (choosing) SourcePanel(strings.sourceScope, if (sources.size > 32) strings.sourceTooMany else null,
        busy = false, onDismiss = { choosing = false }, initial = MochiSheetDetent.Medium) { close ->
        item {
            MochiListRow(title = strings.done, value = allowed.size.toString(), onClick = close)
            MochiListRow(title = if (allowed.isEmpty()) strings.selectAll else strings.clear,
                enabled = allowed.isNotEmpty() || visibleSources.size in 1..32, onClick = {
                allowed = if (allowed.isEmpty()) visibleSources.map { it.id }.toSet() else emptySet()
            })
        }
        sourceFilter(sources, filter) { filter = it }
        items(visibleSources, key = { it.id }) { entry ->
            MochiListRow(title = entry.name, subtitle = entry.caption(strings), checked = entry.id in allowed,
                enabled = entry.id in allowed || allowed.size < 32, onClick = {
                    allowed = if (entry.id in allowed) allowed - entry.id else allowed + entry.id
                })
        }
    }
    details?.let { group ->
        SourceDetails(group, onSaved = onSaved, onRead = { onOpenBook?.invoke(it) }, onDismiss = { details = null })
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
                        enabled = !choosing && details == null,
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
                        keyboardActions = KeyboardActions(onSearch = {
                            if (!global && onOpenBook != null) submit() else focusManager.clearFocus()
                        }),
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
                if (keyword.isEmpty()) return@ConstrainedContent
                val noteItems: LazyListScope.() -> Unit = {
                    items(noteResults, key = { "note/${it.id}" }) { note ->
                        SearchResultCard(note.title.ifBlank { strings.untitled }, note.content) {
                            onOpenNote?.invoke(note.id)
                        }
                    }
                }
                val bookItems: LazyListScope.() -> Unit = {
                    // Keep the original local matches visible above online actions, even with the IME open.
                    items(bookResults, key = { "book/${it.id}" }) { book ->
                        SearchResultCard(book.title.ifBlank { book.displayName }, book.extension) {
                            onOpenBook?.invoke(book)
                        }
                    }
                    if (sources.isNotEmpty()) item("source-actions") {
                        SourceActions {
                            SourceActionButton(strings.sourceOnline, AppIcons.Search,
                                enabled = eligible.isNotEmpty(), busy = searching) { submit() }
                            if (sources.size > 1) {
                                SourceActionButton(strings.sourceScope, AppIcons.Tune,
                                    primary = false, count = allowed.size) {
                                    keyboard?.hide()
                                    focusManager.clearFocus(force = true)
                                    choosing = true
                                }
                            }
                        }
                    }
                    if (request > 0) {
                        item("source-header") {
                            SectionTitle("${strings.sourceResults} · ${hits.size}   ${outcomes.size}/${eligible.size}")
                        }
                        items(hits, key = { "remote/${it.first().id}" }) { group ->
                            val hit = group.first()
                            val labels = group.map { it.source.name }.distinct().joinToString(" · ")
                            SearchResultCard(hit.title, listOf(hit.author, labels).filter { it.isNotEmpty() }.joinToString(" · ")) {
                                details = group
                            }
                        }
                        val showNext = if (searching) page > 1 else outcomes.any { result ->
                            val rule = result.source.config
                            (rule.contains("{{page}}") || rule.contains("{{startIndex}}")) &&
                                result.books.any { it.id !in previousIds }
                        }
                        if (showNext) item("source-next") {
                            SourceActions {
                                SourceActionButton(strings.sourceNext, AppIcons.ChevronRight, busy = searching) {
                                    submit(next = true)
                                }
                            }
                        }
                        val failures = outcomes.filter { it.failure != null }
                        if (hits.isEmpty() && outcomes.size == eligible.size && failures.isEmpty()) {
                            item { SectionTitle(strings.libraryNoMatch) }
                        }
                        items(failures, key = { "error/${it.source.id}" }) { result ->
                            val error = requireNotNull(result.failure)
                            val link = result.source.browserLink(error)
                            if (link != null) SourceVerificationRow(result.source.name, link.url, action = link.action)
                            else SearchResultCard(result.source.name, strings.explain(error))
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
                                if (bookResults.isEmpty() && sources.isEmpty()) SearchHint(strings.libraryNoMatch)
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
                        if (bookResults.isEmpty() && sources.isEmpty()) SearchHint(strings.libraryNoMatch)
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
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(Space.s150),
        contentPadding = appScrollPadding(bottom = Space.s200),
        content = content
    )
}
