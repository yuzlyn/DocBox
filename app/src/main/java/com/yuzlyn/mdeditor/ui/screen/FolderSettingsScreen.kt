package com.yuzlyn.mdeditor.ui.screen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.runtime.*
import androidx.core.net.toUri
import com.yuzlyn.mdeditor.data.book.ShelfFolder
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.library.LibraryShelf
import com.yuzlyn.mdeditor.ui.theme.AppAlertDialog
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.icons.MochiIonicon

@Composable
internal fun FolderSettingsScreen(
    shelf: LibraryShelf,
    notesUri: String?,
    selectNotes: (Uri, () -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    val s = LocalAppStrings.current
    val library = shelf.library
    val scope = rememberCoroutineScope()
    val toast = rememberMochiToastState()
    val busy = shelf.scanning
    var pending by remember { mutableStateOf<ShelfFolder?>(null) }
    LaunchedEffect(shelf) { shelf.reloadAfterScan() }
    val counts = remember(shelf.books) { shelf.books.groupingBy { it.folderId }.eachCount() }
    fun <T> scan(action: suspend () -> T, message: (T) -> String) {
        if (busy) return
        shelf.scan {
            val result =
                try {
                    Result.success(action())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                } finally {
                    shelf.reloadAfterScan()
                }
            scope.launch { toast.show(result.fold(message) { s.libraryScanFailed }) }
        }
    }
    val notes =
        rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
            if (uri != null)
                selectNotes(uri) { scope.launch { toast.show(s.msgNoPersistablePermission) } }
        }
    val books =
        rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
            if (uri != null)
                scan({ shelf.addFolder(uri, s.libraryFolderFallback) }) { folder ->
                    if (library.canRead(folder))
                        s.libraryFolderBooks(shelf.books.count { it.folderId == folder.id })
                    else s.libraryFolderDenied
                }
        }
    SettingsDetailScaffold(s.manageFolders, onBack) {
        DetailSection(s.notesFolder) {
            SegmentedListGroup(
                null,
                listOf(
                    SettingsRow(
                        AppIcons.SdCard,
                        if (notesUri == null) s.chooseFolder else s.changeFolder,
                        notesUri?.toUri()?.lastPathSegment.orEmpty(),
                        enabled = !busy,
                    ) {
                        notes.launch(notesUri?.toUri())
                    }
                ),
            )
        }
        DetailSection(s.booksFolder) {
            val rows =
                shelf.folders.map { folder ->
                    val readable = remember(folder, busy) { library.canRead(folder) }
                    val name = folder.name.ifBlank { s.libraryFolderFallback }
                    SettingsRow(
                        AppIcons.FolderOpen,
                        name,
                        if (readable)
                            "${s.libraryFolderBooks(counts[folder.id] ?: 0)} · ${s.libraryScan}"
                        else s.libraryFolderDenied,
                        enabled = !busy,
                        showChevron = false,
                        trailing = {
                            MochiIconButton(
                                style = MochiButtonStyle.Text,
                                enabled = !busy,
                                onClick = { pending = folder },
                            ) {
                                MochiIonicon(
                                    name = AppIcons.DeleteOutline,
                                    contentDescription = "${s.delete} $name",
                                )
                            }
                        },
                    ) {
                        if (!readable) books.launch(folder.uri)
                        else
                            scan({ shelf.scanFolder(folder) }) { added ->
                                if (added == 0) s.libraryScanNothing else s.librarySyncAdded(added)
                            }
                    }
                }
            SegmentedListGroup(
                null,
                rows +
                    SettingsRow(
                        AppIcons.CreateNewFolder,
                        if (busy) "${s.libraryScan}…" else s.libraryNewFolder,
                        enabled = !busy,
                    ) {
                        books.launch(null)
                    },
            )
        }
    }
    MochiToastHost(state = toast)
    AppAlertDialog(
        visible = pending != null,
        onDismissRequest = { pending = null },
        title = pending?.name.orEmpty(),
        message = s.libraryRemoveFolderHint,
        confirmLabel = s.delete,
        cancelLabel = s.cancel,
        destructive = true,
        onConfirm = {
            val folder = pending ?: return@AppAlertDialog
            library.removeFolder(folder, keepPermission = folder.treeUri == notesUri)
            shelf.reload()
        },
    )
}
