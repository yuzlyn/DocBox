package com.yuzlyn.mdeditor.ui.screen

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.yuzlyn.mdeditor.data.book.BookOpener
import com.yuzlyn.mdeditor.data.importer.EditableDocx
import com.yuzlyn.mdeditor.data.importer.ImportFormat
import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.theme.AppAlertDialog
import com.yuzlyn.mdeditor.ui.theme.AppScaffold
import com.yuzlyn.mdeditor.ui.theme.AppTextButton
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.appScrollPadding
import com.yuzlyn.mdeditor.ui.theme.topBarOffset
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.MochiTextFieldDefaults
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurTransitions
import ui.feice.mochi.theme.MochiTheme

@Composable
internal fun WordEditorScreen(uriString: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val uri = remember(uriString) { uriString.toUri() }
    val scroll = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val toast = rememberMochiToastState()
    var title by remember { mutableStateOf("Word.docx") }
    var document by remember { mutableStateOf<EditableDocx?>(null) }
    var failed by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    val changes = remember { mutableStateMapOf<Int, String>() }
    var saved by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    val dirty = saved != changes.toMap()
    fun leave() {
        if (saving) return
        if (dirty) confirmExit = true else onBack()
    }
    BackHandler(enabled = dirty || saving) { leave() }
    LaunchedEffect(uri) {
        var temp: File? = null
        try {
            val (name, doc) =
                withContext(Dispatchers.IO) {
                    val file =
                        File.createTempFile("word-", ".docx", context.cacheDir).also { temp = it }
                    requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                        file.outputStream().use { input.copyTo(it) }
                    }
                    (BookOpener.queryDisplayName(context, uri) ?: uri.lastPathSegment) to
                        EditableDocx(file)
                }
            if (!name.isNullOrBlank()) title = name.substringBeforeLast('.') + ".docx"
            document = doc
            awaitCancellation()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: LinkageError) {
            failed = true
        } catch (_: Exception) {
            failed = true
        } finally {
            temp?.delete()
        }
    }
    val save =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument(ImportFormat.DOCX.mimeTypes.first())
        ) { target ->
            val doc = document ?: return@rememberLauncherForActivityResult
            if (target == null) return@rememberLauncherForActivityResult
            val snapshot = changes.toMap()
            saving = true
            scope.launch {
                val success =
                    withContext(Dispatchers.IO) {
                        runCatching {
                                require(target != uri)
                                requireNotNull(
                                        context.contentResolver.openOutputStream(target, "wt")
                                    )
                                    .use { doc.save(snapshot, it) }
                            }
                            .isSuccess
                    }
                if (success) saved = snapshot
                saving = false
                toast.show(if (success) strings.msgCopySaved else strings.msgCopySaveFailed)
            }
        }
    AppScaffold(
        title = if (dirty) "$title *" else title,
        scrollOffset = scroll::topBarOffset,
        navigationIcon = { BackNavigationIcon(::leave, strings.back) },
        actions = {
            AppTextButton(onClick = { save.launch(title) }, enabled = document != null && !saving) {
                Text(strings.editorSaveCopy)
            }
        },
    ) { inset ->
        MochiBlurCrossfade(document, Modifier.fillMaxSize(), MochiBlurTransitions.Subtle) { doc ->
            if (doc == null) {
                Box(
                    Modifier.fillMaxSize().padding(top = inset),
                    contentAlignment = Alignment.Center,
                ) {
                    if (failed) Text(strings.importErrWord) else MochiProgressRing(progress = null)
                }
            } else {
                LazyColumn(
                    state = scroll,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = appScrollPadding(Space.s200, top = inset + Space.s200),
                ) {
                    items(doc.paragraphs.size) { index ->
                        val original = doc.paragraphs[index]
                        MochiTextField(
                            value = changes[index] ?: original,
                            onValueChange = {
                                if (it == original) changes.remove(index) else changes[index] = it
                            },
                            modifier = Modifier.fillMaxWidth().padding(vertical = Space.s100),
                            singleLine = false,
                            maxLines = Int.MAX_VALUE,
                            clearButton = false,
                            colors = MochiTextFieldDefaults.colors(container = Color.Transparent),
                            textStyle =
                                MochiTheme.textStyles.bodyLarge.copy(
                                    color = MochiTheme.colorScheme.onSurface
                                ),
                        )
                    }
                }
            }
        }
    }
    MochiToastHost(state = toast)
    AppAlertDialog(
        visible = confirmExit,
        onDismissRequest = { confirmExit = false },
        title = strings.wordDiscard,
        confirmLabel = strings.back,
        cancelLabel = strings.cancel,
        destructive = true,
        onConfirm = {
            confirmExit = false
            onBack()
        },
    )
}
