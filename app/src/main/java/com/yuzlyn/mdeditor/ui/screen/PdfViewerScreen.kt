package com.yuzlyn.mdeditor.ui.screen

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import com.yuzlyn.mdeditor.data.book.BookOpener
import com.yuzlyn.mdeditor.data.book.ReaderMode
import com.yuzlyn.mdeditor.data.book.ReadingColors
import com.yuzlyn.mdeditor.data.book.ReadingProgress
import com.yuzlyn.mdeditor.data.book.ReadingProgressStore
import com.yuzlyn.mdeditor.data.book.ReadingTheme
import com.yuzlyn.mdeditor.data.book.TocEntry
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.settings.ReaderSettings
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.reader.ReaderBars
import com.yuzlyn.mdeditor.ui.reader.ReaderBottomBar
import com.yuzlyn.mdeditor.ui.reader.ReaderLayoutSheet
import com.yuzlyn.mdeditor.ui.reader.ReaderMessage
import com.yuzlyn.mdeditor.ui.reader.ReaderThemePicker
import com.yuzlyn.mdeditor.ui.reader.ReaderToc
import com.yuzlyn.mdeditor.ui.reader.ReadingTimer
import com.yuzlyn.mdeditor.ui.reader.rememberReadingPalettes
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import com.yuzlyn.mdeditor.ui.theme.AppSheet
import com.yuzlyn.mdeditor.ui.theme.AppSheetBody
import com.yuzlyn.mdeditor.ui.theme.AppText
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.appNavigationBars
import com.yuzlyn.mdeditor.ui.viewmodel.FileViewModel
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.anim.mochiReduceMotion
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurTransitions
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme

/** 聊天軟體可能只給管線。PdfRenderer 需要可跳讀的檔案描述符。 */
internal fun openPdf(source: ParcelFileDescriptor, cacheDir: File): PdfRenderer {
    val descriptor =
        if (source.statSize >= 0) source
        else {
            ParcelFileDescriptor.AutoCloseInputStream(source).use { stream ->
                val file = File.createTempFile("pdf-", ".pdf", cacheDir)
                try {
                    file.outputStream().use { stream.copyTo(it) }
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                } finally {
                    // 已開啟的描述符仍能讀取，關閉後系統會回收空間。
                    file.delete()
                }
            }
        }
    try {
        return PdfRenderer(descriptor)
    } catch (e: Exception) {
        descriptor.close()
        throw e
    }
}

/** PDF 使用書庫的閱讀工具列與單書偏好，頁面仍由系統 PdfRenderer 按需繪製。 */
@Composable
fun PdfViewerScreen(
    uriString: String,
    onBack: () -> Unit,
    settings: ReaderSettings,
    language: AppLanguage,
    onChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onReading: (Long) -> Unit = {},
    /** 需要「匯入為筆記」時才傳；傳 null 就只閱讀，頂欄也不會出現那顆按鈕 （從筆記頂欄點進來的場景，再匯入一次只會多出一篇重複的筆記）。 */
    onImportAsNote: (suspend (Uri) -> FileViewModel.ImportNoteResult)? = null,
    onImported: (String) -> Unit = {},
    displayName: String? = null,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val uri = remember(uriString) { uriString.toUri() }

    var renderer by remember { mutableStateOf<PdfRenderer?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("PDF") }
    var importing by remember { mutableStateOf(false) }
    val toast = rememberMochiToastState()
    MochiToastHost(state = toast)
    val scope = rememberCoroutineScope()

    LaunchedEffect(uri) {
        var opened: PdfRenderer? = null
        try {
            val (pdf, name) =
                withContext(Dispatchers.IO) {
                    val source =
                        requireNotNull(context.contentResolver.openFileDescriptor(uri, "r"))
                    val pdf = openPdf(source, context.cacheDir).also { opened = it }
                    pdf to
                        (displayName
                            ?: BookOpener.queryDisplayName(context, uri)
                            ?: uri.lastPathSegment)
                }
            title = name?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "PDF"
            pageCount = pdf.pageCount
            require(pageCount > 0)
            renderer = pdf
            awaitCancellation()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = strings.pdfOpenFailed
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                opened?.let { pdf -> synchronized(pdf) { runCatching { pdf.close() } } }
            }
        }
    }

    val palettes = rememberReadingPalettes()
    val colors = palettes[settings.theme] ?: ReadingColors.PAPER
    Box(
        Modifier.fillMaxSize()
            .background(ComposeColor(0xFF000000L or (colors.background and 0xFFFFFF)))
    ) {
        val active = renderer
        when {
            error != null -> ReaderMessage(strings.pdfOpenFailed, title, onBack)
            active == null ->
                MochiProgressRing(progress = null, modifier = Modifier.align(Alignment.Center))
            else -> {
                ReadingTimer(onReading)
                PdfReader(
                    active,
                    pageCount,
                    uriString,
                    title,
                    settings,
                    language,
                    palettes,
                    onChange,
                    onBack,
                ) {
                    // 把 PDF 的文字層抽出來存成筆記；抽不到時這裡會直接說原因。
                    // 從筆記進來的檢視沒有這個回呼，按鈕就不出現。
                    val importAction = onImportAsNote
                    if (importAction != null) {
                        MochiIconButton(
                            style = MochiButtonStyle.Text,
                            enabled = !importing && error == null,
                            onClick = {
                                scope.launch {
                                    importing = true
                                    when (val result = importAction(uri)) {
                                        is FileViewModel.ImportNoteResult.Success ->
                                            onImported(result.noteId)

                                        is FileViewModel.ImportNoteResult.Failure ->
                                            toast.show(result.message)
                                    }
                                    importing = false
                                }
                            },
                        ) {
                            if (importing) {
                                MochiProgressRing(
                                    progress = null,
                                    modifier = Modifier.size(Space.s250),
                                )
                            } else {
                                MochiIonicon(
                                    name = AppIcons.NoteAdd,
                                    contentDescription = strings.pdfImportAsNote,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoxScope.PdfReader(
    renderer: PdfRenderer,
    count: Int,
    uri: String,
    title: String,
    settings: ReaderSettings,
    language: AppLanguage,
    palettes: Map<ReadingTheme, ReadingColors>,
    onChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onBack: () -> Unit,
    actions: @Composable () -> Unit,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val store = remember(context) { ReadingProgressStore(context) }
    val progressKey = remember(uri) { "pdf/$uri" }
    var page by
        rememberSaveable(uri) {
            mutableIntStateOf(store.load(progressKey)?.chapter?.coerceIn(0, count - 1) ?: 0)
        }
    var chrome by remember { mutableStateOf(false) }
    var toc by remember { mutableStateOf(false) }
    var themes by remember { mutableStateOf(false) }
    var layout by remember { mutableStateOf(false) }
    fun persist() = store.save(progressKey, ReadingProgress(page, null, 0f))
    DisposableEffect(progressKey) { onDispose { persist() } }
    LaunchedEffect(page) {
        delay(700)
        persist()
    }

    // 切換翻頁方式時沿用目前的頁碼，避免回到第一頁或上次使用該模式時的位置。
    MochiBlurCrossfade(
        targetState = settings.mode,
        modifier = Modifier.fillMaxSize(),
        transition = MochiBlurTransitions.Subtle,
    ) { mode ->
        val active = mode == settings.mode
        val paged = mode == ReaderMode.PAGED
        val reduce = mochiReduceMotion()
        val pager = rememberPagerState(initialPage = page) { count }
        val scroll = rememberLazyListState(page)
        val scope = rememberCoroutineScope()
        val turn = AppMotion.defaultSpatial<Float>()
        fun goTo(index: Int) {
            if (!active || index !in 0 until count) return
            scope.launch {
                when {
                    paged && !reduce -> pager.animateScrollToPage(index, animationSpec = turn)
                    paged -> pager.scrollToPage(index)
                    reduce -> scroll.scrollToItem(index)
                    else -> scroll.animateScrollToItem(index)
                }
            }
        }
        // 退場的捲動清單仍在組合中，只讓目前模式回寫頁碼。
        LaunchedEffect(pager, scroll, active) {
            if (!active) return@LaunchedEffect
            snapshotFlow {
                    when {
                        paged -> pager.currentPage
                        mode == ReaderMode.SCROLL_HORIZONTAL -> {
                            val layout = scroll.layoutInfo
                            val center = (layout.viewportEndOffset + layout.viewportStartOffset) / 2
                            layout.visibleItemsInfo
                                .minByOrNull { kotlin.math.abs(it.offset + it.size / 2 - center) }
                                ?.index ?: scroll.firstVisibleItemIndex
                        }
                        else -> scroll.firstVisibleItemIndex
                    }
                }
                .collect { page = it }
        }
        val rtl = settings.pdfRightToLeft
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                .windowInsetsPadding(
                    WindowInsets.navigationBarsIgnoringVisibility.union(
                        WindowInsets.appNavigationBars
                    )
                )
                .semantics {
                    onClick {
                        chrome = !chrome
                        true
                    }
                }
                .pointerInput(active, paged, rtl, reduce) {
                    if (!active) return@pointerInput
                    detectTapGestures { point ->
                        val ratio = point.x / size.width
                        val step = if (rtl) -1 else 1
                        when {
                            paged && ratio < 0.3f -> goTo(pager.currentPage - step)
                            paged && ratio > 0.7f -> goTo(pager.currentPage + step)
                            else -> chrome = !chrome
                        }
                    }
                }
                .padding(horizontal = settings.margin.dp)
        ) {
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val viewportHeight = maxHeight
            when (mode) {
                ReaderMode.PAGED ->
                    HorizontalPager(
                        state = pager,
                        reverseLayout = rtl,
                        modifier = Modifier.fillMaxSize(),
                    ) { index ->
                        PdfPage(renderer, index, width, height, Modifier.fillMaxSize())
                    }
                ReaderMode.SCROLL_VERTICAL ->
                    LazyColumn(
                        state = scroll,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(Space.s100),
                    ) {
                        items(count) { index ->
                            // 末頁也可以對齊頂端。否則前一頁縮圖改變高度時會把續讀位置推回上一頁。
                            val lastPage =
                                if (index == count - 1) Modifier.heightIn(min = viewportHeight)
                                else Modifier
                            Box(lastPage) {
                                PdfPage(renderer, index, width, null, Modifier.fillMaxWidth())
                            }
                        }
                    }
                ReaderMode.SCROLL_HORIZONTAL ->
                    LazyRow(
                        state = scroll,
                        modifier = Modifier.fillMaxSize(),
                        reverseLayout = rtl,
                        horizontalArrangement = Arrangement.spacedBy(Space.s100),
                    ) {
                        items(count) { index ->
                            PdfPage(renderer, index, width, height, Modifier.fillParentMaxSize())
                        }
                    }
            }
        }
        if (active && toc)
            AppSheet(onDismiss = { toc = false }) { state ->
                AppSheetBody(title = null, scroll = false) {
                    val entries =
                        remember(count) {
                            object : AbstractList<TocEntry>() {
                                override val size = count

                                override fun get(index: Int) = TocEntry("", index)
                            }
                        }
                    ReaderToc(
                        entries,
                        page,
                        strings.readerContents,
                        strings.pdfPage,
                        onPick = {
                            state.hide()
                            goTo(it.chapter)
                        },
                        initialIndex = page,
                    )
                }
            }
    }
    ReaderBars(
        visible = chrome,
        title = title,
        subtitle = strings.pdfPage(page + 1),
        onBack = onBack,
        actions = actions,
    ) {
        ReaderBottomBar(
            strings,
            settings,
            settings.mode,
            0,
            1,
            page + 1,
            count,
            (page + 1f) / count,
            onOpenToc = { toc = true },
            onOpenThemes = { themes = true },
            onOpenLayout = { layout = true },
        )
    }
    if (themes)
        AppSheet(onDismiss = { themes = false }) { state ->
            AppSheetBody(title = null) {
                val chinese =
                    language.resolved().let { it == AppLanguage.ZH_CN || it == AppLanguage.ZH_TW }
                ReaderThemePicker(settings.theme, palettes, chinese, strings.theme) { picked ->
                    state.hide()
                    onChange { it.copy(theme = picked) }
                }
            }
        }
    if (layout)
        AppSheet(onDismiss = { layout = false }) {
            ReaderLayoutSheet(strings, settings, pdf = true, onChange = onChange)
        }
}

@Composable
private fun PdfPage(
    renderer: PdfRenderer,
    pageIndex: Int,
    width: Int,
    height: Int?,
    modifier: Modifier,
) {
    val strings = LocalAppStrings.current
    val result by
        produceState<Result<Bitmap>?>(null, renderer, pageIndex, width to height) {
            if (width > 0 && (height == null || height > 0)) {
                value =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            renderPdfPage(
                                renderer,
                                pageIndex,
                                width.coerceAtMost(2560),
                                (height ?: 4096).coerceAtMost(4096),
                            )
                        }
                    }
            }
        }
    val image = result?.getOrNull()
    if (image == null) {
        Box(
            if (height == null) modifier.aspectRatio(1f / 1.414f) else modifier,
            contentAlignment = Alignment.Center,
        ) {
            if (result == null) MochiProgressRing(progress = null)
            else AppText(text = strings.pdfOpenFailed, color = MochiTheme.colorScheme.error)
        }
    } else {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = strings.pdfPage(pageIndex + 1),
            modifier = modifier,
            contentScale = if (height == null) ContentScale.FillWidth else ContentScale.Fit,
        )
    }
}

/** PdfRenderer 同一時間只能開一頁，而且必須關閉後才能開下一頁； 用 synchronized 序列化，避免 LazyColumn 同時組合多頁時互踩。 */
internal fun renderPdfPage(
    renderer: PdfRenderer,
    index: Int,
    width: Int,
    maxHeight: Int = Int.MAX_VALUE,
): Bitmap {
    synchronized(renderer) {
        val page = renderer.openPage(index)
        try {
            val scale = minOf(width.toFloat() / page.width, maxHeight.toFloat() / page.height)
            val bitmap =
                createBitmap(
                    (page.width * scale).toInt().coerceAtLeast(1),
                    (page.height * scale).toInt().coerceAtLeast(1),
                )
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bitmap
        } finally {
            page.close()
        }
    }
}
