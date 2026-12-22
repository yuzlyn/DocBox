package com.yuzlyn.mdeditor.ui.screen

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import com.yuzlyn.mdeditor.data.book.BookOpener
import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.AppScaffold
import com.yuzlyn.mdeditor.ui.theme.AppText
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.appScrollPadding
import com.yuzlyn.mdeditor.ui.theme.topBarOffset
import com.yuzlyn.mdeditor.ui.viewmodel.FileViewModel
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

/**
 * PDF 唯讀檢視。
 *
 * 用系統內建的 [PdfRenderer] 逐頁點陣化：不用引入第三方套件， 也不必把整份文件一次載進記憶體——[LazyColumn] 只會渲染可見的幾頁。 PDF 無法在 App
 * 內編輯，這裡只提供閱讀。
 */
@Composable
fun PdfViewerScreen(
    uriString: String,
    onBack: () -> Unit,
    /** 需要「匯入為筆記」時才傳；傳 null 就只閱讀，頂欄也不會出現那顆按鈕 （從筆記頂欄點進來的場景，再匯入一次只會多出一篇重複的筆記）。 */
    onImportAsNote: (suspend (Uri) -> FileViewModel.ImportNoteResult)? = null,
    onImported: (String) -> Unit = {},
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
                    pdf to (BookOpener.queryDisplayName(context, uri) ?: uri.lastPathSegment)
                }
            title = name?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "PDF"
            pageCount = pdf.pageCount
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

    val scroll = rememberLazyListState()
    AppScaffold(
        title = title,
        scrollOffset = scroll::topBarOffset,
        navigationIcon = { BackNavigationIcon(onBack, strings.back) },
        actions = {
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
                        MochiProgressRing(progress = null, modifier = Modifier.size(Space.s250))
                    } else {
                        MochiIonicon(
                            name = AppIcons.NoteAdd,
                            contentDescription = strings.pdfImportAsNote,
                        )
                    }
                }
            }
        },
    ) { topInset ->
        MochiBlurCrossfade(renderer, Modifier.fillMaxSize(), MochiBlurTransitions.Subtle) {
            activeRenderer ->
            when {
                error != null ->
                    Box(
                        modifier =
                            Modifier.fillMaxSize().padding(top = topInset).padding(Space.s300),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppText(
                            text = error ?: "",
                            style = MochiTheme.textStyles.bodyLarge,
                            color = MochiTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                    }

                activeRenderer == null ->
                    Box(
                        modifier = Modifier.fillMaxSize().padding(top = topInset),
                        contentAlignment = Alignment.Center,
                    ) {
                        MochiProgressRing(progress = null)
                    }

                else ->
                    LazyColumn(
                        state = scroll,
                        modifier =
                            Modifier.fillMaxSize()
                                .background(MochiTheme.colorScheme.surfaceContainerLow),
                        contentPadding = appScrollPadding(Space.s150, top = topInset + Space.s150),
                        verticalArrangement = Arrangement.spacedBy(Space.s150),
                    ) {
                        items(count = pageCount) { index ->
                            // 寬螢幕以 960dp 為閱讀上限；量置中後的實際頁寬，
                            // 不再用整個螢幕寬度決定點陣圖尺寸。
                            var targetWidth by remember { mutableIntStateOf(0) }
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                Box(
                                    modifier =
                                        Modifier.widthIn(max = 960.dp)
                                            .fillMaxWidth()
                                            .onSizeChanged { targetWidth = it.width }
                                ) {
                                    PdfPage(
                                        renderer = activeRenderer,
                                        pageIndex = index,
                                        targetWidth = targetWidth,
                                    )
                                }
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun PdfPage(renderer: PdfRenderer, pageIndex: Int, targetWidth: Int) {
    val strings = LocalAppStrings.current
    val bitmap by
        produceState<Bitmap?>(initialValue = null, renderer, pageIndex, targetWidth) {
            // 首次佈局前還沒有頁寬；量到寬度後 key 改變，會重新啟動這段渲染。
            if (targetWidth > 0) {
                value =
                    withContext(Dispatchers.IO) {
                        runCatching { renderPage(renderer, pageIndex, targetWidth) }.getOrNull()
                    }
            }
        }

    val image = bitmap
    if (image == null) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .aspectRatio(1f / 1.414f)
                    .background(MochiTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            MochiProgressRing(progress = null)
        }
    } else {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = strings.pdfPage(pageIndex + 1),
            modifier = Modifier.fillMaxWidth().background(ComposeColor.White),
            contentScale = ContentScale.FillWidth,
        )
    }
}

/** PdfRenderer 同一時間只能開一頁，而且必須關閉後才能開下一頁； 用 synchronized 序列化，避免 LazyColumn 同時組合多頁時互踩。 */
private fun renderPage(renderer: PdfRenderer, index: Int, width: Int): Bitmap {
    synchronized(renderer) {
        val page = renderer.openPage(index)
        try {
            val height = (width * page.height.toFloat() / page.width).toInt().coerceAtLeast(1)
            val bitmap = createBitmap(width, height)
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bitmap
        } finally {
            page.close()
        }
    }
}
