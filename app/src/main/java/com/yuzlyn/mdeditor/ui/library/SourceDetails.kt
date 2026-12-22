package com.yuzlyn.mdeditor.ui.library

import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.yuzlyn.mdeditor.data.book.BookLibrary
import com.yuzlyn.mdeditor.data.book.ReadingProgress
import com.yuzlyn.mdeditor.data.book.ReadingProgressStore
import com.yuzlyn.mdeditor.data.book.ShelfBook
import com.yuzlyn.mdeditor.data.source.*
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import kotlinx.coroutines.*
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.theme.MochiTheme

@Composable
internal fun SourceDetails(
    hits: List<Hit>,
    existing: Listing? = null,
    onSaved: () -> Unit,
    onRead: (ShelfBook) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val store = SourceStore.get(context)
    val s = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    var hit by remember { mutableStateOf(hits.first()) }
    var listing by remember { mutableStateOf(existing) }
    var saved by remember { mutableStateOf(existing != null) }
    var revision by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf<Job?>(null) }
    var pending by remember { mutableStateOf<ShelfBook?>(null) }
    var selected by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(hit, revision) {
        if (existing != null && revision == 0) return@LaunchedEffect
        busy = true
        message = null
        try {
            val fresh = withContext(Dispatchers.IO) { store.engine.details(hit) }
            listing = fresh
            saved = BookLibrary(context).books().any { it.id == "web-${hit.id}" }
            if (saved && revision > 0) {
                OnlineBooks.prepare(context, fresh, true)
                onSaved()
            }
        } catch (e: Exception) {
            message = s.explain(e.asSourceError())
        } finally {
            busy = false
        }
    }
    val book = listing
    val download = downloading
    val index = selected
    SourcePanel(
        hit.title,
        message,
        busy,
        onDismiss = {
            onDismiss()
            pending?.let(onRead)
        },
    ) { close ->
        fun prepare(
            save: Boolean,
            read: Boolean,
            downloadRange: IntRange? = null,
            volume: Hit? = null,
        ) {
            if (busy || downloading != null || book == null) return
            busy = downloadRange == null
            message = null
            val job =
                scope.launch {
                    try {
                        val entry =
                            OnlineBooks.prepare(
                                context,
                                volume?.let { Listing(it, emptyList()) } ?: book,
                                save,
                            )
                        if (save) {
                            saved = true
                            onSaved()
                        }
                        if (downloadRange != null) {
                            val online =
                                withContext(Dispatchers.IO) { OnlineBooks.open(context, hit.id) }
                            val count = downloadRange.count()
                            online.download(downloadRange) { done ->
                                withContext(Dispatchers.Main) { message = "$done / $count" }
                            }
                            onSaved()
                            message = s.sourceDownloaded
                        } else if (read) {
                            if (index != null)
                                ReadingProgressStore(context)
                                    .save(entry.id, ReadingProgress(index, null, 0f))
                            pending = entry
                            close()
                        } else message = s.sourceSaved
                    } catch (e: Exception) {
                        message = s.explain(e.asSourceError())
                    } finally {
                        busy = false
                        downloading = null
                    }
                }
            if (downloadRange != null) downloading = job
        }
        if (download != null) {
            item { MochiListRow(title = s.cancel, onClick = { download.cancel() }) }
        } else if (book != null && index != null) {
            item {
                MochiListRow(
                    title = s.back,
                    subtitle = book.chapters[index].title,
                    onClick = { selected = null },
                )
                MochiListRow(title = s.sourceRead, onClick = { prepare(false, true) })
                MochiListRow(
                    title = s.downloadUpdate,
                    onClick = { prepare(true, false, index..index) },
                )
            }
        } else {
            item {
                if (hit.author.isNotBlank())
                    Text(hit.author, style = MochiTheme.textStyles.bodyMedium)
                if (book != null && book.hit.summary.isNotBlank())
                    Text(book.hit.summary, style = MochiTheme.textStyles.bodyMedium, maxLines = 5)
                hits.forEach { option ->
                    val sameSource = hits.count { it.source.id == option.source.id } > 1
                    val edition = if (sameSource) " · ${option.url.toUri().lastPathSegment}" else ""
                    MochiListRow(
                        title = option.source.name,
                        subtitle = option.source.host + edition,
                        checked = hit == option,
                        onClick =
                            if (hit == option) null
                            else
                                ({
                                    listing = null
                                    hit = option
                                }),
                    )
                }
                if (book == null) MochiListRow(title = s.sourceRetry, onClick = { revision++ })
                else if (book.hit.fileFormat.isNotBlank()) {
                    MochiListRow(
                        title = s.downloadUpdate,
                        value = book.hit.fileFormat.uppercase(),
                        onClick = { prepare(true, true) },
                    )
                } else if (book.volumes.isEmpty()) {
                    MochiListRow(title = s.sourceRead, onClick = { prepare(false, true) })
                    if (!saved)
                        MochiListRow(title = s.sourceSave, onClick = { prepare(true, false) })
                    if (saved && hit.source.enabled)
                        MochiListRow(title = s.sourceRefresh, onClick = { revision++ })
                    MochiListRow(
                        title = s.downloadUpdate,
                        value = book.chapters.size.toString(),
                        onClick = { prepare(true, false, book.chapters.indices) },
                    )
                }
            }
            if (book != null)
                itemsIndexed(book.volumes, key = { _, volume -> volume.id }) { _, volume ->
                    MochiListRow(
                        title = volume.title,
                        subtitle = volume.fileFormat.uppercase(),
                        value = s.downloadUpdate,
                        onClick = { prepare(true, true, volume = volume) },
                    )
                }
            if (book != null)
                itemsIndexed(book.chapters, key = { _, chapter -> chapter.url }) { n, chapter ->
                    MochiListRow(title = chapter.title, chevron = true, onClick = { selected = n })
                }
        }
    }
}
