package com.yuzlyn.mdeditor.ui.screen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.dictionary.DictionaryError
import com.yuzlyn.mdeditor.data.dictionary.DictionaryException
import com.yuzlyn.mdeditor.data.dictionary.DictionaryInfo
import com.yuzlyn.mdeditor.data.dictionary.DictionaryKind
import com.yuzlyn.mdeditor.data.dictionary.DictionarySource
import com.yuzlyn.mdeditor.data.dictionary.DictionaryStore
import com.yuzlyn.mdeditor.ui.component.ConstrainedContent
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.i18n.dictionaryError
import com.yuzlyn.mdeditor.ui.i18n.displayName
import com.yuzlyn.mdeditor.ui.i18n.label
import com.yuzlyn.mdeditor.ui.i18n.title
import com.yuzlyn.mdeditor.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 詞庫管理：看目前有哪幾本辭書、匯入新的、刪掉不要的。
 *
 * 匯入是**複製**進 App 目錄，不是留一個 SAF 授權：授權會過期，而使用者
 * 期待的是「放進來就一直都在」。複製完的檔案不再需要外部讀取權限。
 *
 * 這個頁面只做檔案管理，查詞在閱讀器的選取選單裡；兩邊共用 [DictionaryStore]，
 * 所以匯入完立刻就能查。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DictionarySettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val store = remember { DictionaryStore(context) }
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var dictionaries by remember { mutableStateOf<List<DictionaryInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var importing by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<DictionaryInfo?>(null) }
    var showFormat by remember { mutableStateOf(false) }
    var showKindPicker by remember { mutableStateOf(false) }
    // 檔案裡沒寫 kind 時就用這個；有寫則以檔案為準（見 DictionaryStore.import）。
    var importKind by remember { mutableStateOf(DictionaryKind.EN_ZH) }

    LaunchedEffect(refreshTick) {
        loading = true
        dictionaries = withContext(Dispatchers.IO) {
            runCatching { store.installed() }.getOrElse { emptyList() }
        }
        loading = false
    }

    val picker = rememberLauncherForActivityResult(
        // 多選：StarDict 辭書的索引與資料是分開的兩個檔案，一次只能選一個的話
        // 使用者根本匯不進來。單檔格式（JSON／TSV／CSV）照樣只選一個就好。
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            importing = true
            val result = withContext(Dispatchers.IO) {
                runCatching { store.import(uris, importKind) }
            }
            importing = false
            result.onSuccess { info ->
                refreshTick++
                snackbar.showSnackbar(strings.dictionaryImportedDone(info.displayName(strings)))
            }.onFailure { failure ->
                val message = (failure as? DictionaryException)?.let {
                    strings.dictionaryError(it.error, it.message)
                } ?: strings.dictionaryError(DictionaryError.UNREADABLE, null)
                snackbar.showSnackbar(message)
            }
        }
    }

    val builtins = dictionaries.filter { it.builtin }
    val imported = dictionaries.filterNot { it.builtin }

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.statusBars,
                title = { Text(strings.dictionaryManage) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.back
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.surface
    ) { innerPadding ->
        ConstrainedContent(
            maxWidth = 720.dp,
            modifier = Modifier.padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Space.s200, vertical = Space.s200),
                verticalArrangement = Arrangement.spacedBy(Space.s300)
            ) {
                Text(
                    text = strings.dictionaryImportHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = strings.dictionarySubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (loading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LoadingIndicator(modifier = Modifier.size(Space.s300))
                        Spacer(Modifier.width(Space.s200))
                        Text(
                            text = strings.dictionaryLoading,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    if (builtins.isNotEmpty()) {
                        SegmentedListGroup(
                            title = strings.dictionaryBuiltin,
                            rows = builtins.map { info ->
                                SettingsRow(
                                    icon = Icons.AutoMirrored.Filled.MenuBook,
                                    title = info.displayName(strings),
                                    subtitle = listOf(
                                        info.kind.label(strings),
                                        strings.dictionaryEntries(info.entryCount)
                                    ).joinToString(" · "),
                                    showChevron = false,
                                    // 內建辭書不能刪也不必點；列本身仍保持正常顏色。
                                    enabled = false,
                                    dimWhenDisabled = false,
                                    onClick = {}
                                )
                            }
                        )
                    }

                    SegmentedListGroup(
                        title = strings.dictionaryImported,
                        rows = buildList {
                            if (imported.isEmpty()) {
                                add(
                                    SettingsRow(
                                        icon = Icons.Default.Info,
                                        title = strings.dictionaryEmpty,
                                        showChevron = false,
                                        enabled = false,
                                        dimWhenDisabled = false,
                                        onClick = {}
                                    )
                                )
                            } else {
                                imported.forEach { info ->
                                    add(
                                        SettingsRow(
                                            icon = Icons.AutoMirrored.Filled.MenuBook,
                                            title = info.displayName(strings),
                                            subtitle = listOf(
                                                info.kind.label(strings),
                                                strings.dictionaryEntries(info.entryCount)
                                            ).joinToString(" · "),
                                            showChevron = false,
                                            // 點列不做任何事；刪除是右邊那顆獨立按鈕。
                                            enabled = false,
                                            dimWhenDisabled = false,
                                            trailing = {
                                                IconButton(onClick = { pendingDelete = info }) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = strings.delete,
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            },
                                            onClick = {}
                                        )
                                    )
                                }
                            }
                        }
                    )
                }

                Button(
                    onClick = { showKindPicker = true },
                    enabled = !importing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    if (importing) {
                        LoadingIndicator(modifier = Modifier.size(Space.s250))
                        Spacer(Modifier.width(Space.s150))
                        Text(strings.dictionaryImporting)
                    } else {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(Space.s150))
                        Text(strings.dictionaryImport)
                    }
                }

                // 內建辭書只有六本；缺的語言（德語、俄語、瑞典語…）與更完整的
                // 版本都得自己拿。按鈕只負責「用瀏覽器開啟下載頁」——App 本身
                // 不發出任何請求，下載與解壓都在 App 之外完成。
                Text(
                    text = strings.dictionarySourcesHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SegmentedListGroup(
                    title = strings.dictionarySourcesTitle,
                    rows = DictionarySource.entries.map { source ->
                        SettingsRow(
                            icon = Icons.Default.Download,
                            title = source.title(strings),
                            // 格式與條目數是語言中立的事實，直接由資料層帶過來；
                            // 「約十萬條」這種等級用同一個 dictionaryEntries 換算。
                            subtitle = buildString {
                                append(source.format)
                                if (source.entries > 0) {
                                    append(" · ")
                                    append(strings.dictionaryEntries(source.entries))
                                }
                            },
                            onClick = { runCatching { uriHandler.openUri(source.url) } }
                        )
                    }
                )

                TextButton(
                    onClick = { showFormat = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.dictionaryFormatTitle)
                }

                // CC BY-SA 要求標明出處；內建漢英／漢法的大詞庫不是我們寫的，
                // 這句話放在詞庫管理頁，使用者不必翻說明頁才看得到。
                Text(
                    text = strings.dictionaryLicenseNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Space.s100)
                )

                Spacer(Modifier.size(Space.s200))
            }
        }
    }

    if (showKindPicker) {
        AlertDialog(
            onDismissRequest = { showKindPicker = false },
            title = { Text(strings.dictionaryImportPickKind) },
            // 六個方向直接列出來；選完立刻開檔案選擇器，不再多一顆「確定」。
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    DictionaryKind.entries.forEach { kind ->
                        TextButton(
                            onClick = {
                                importKind = kind
                                showKindPicker = false
                                picker.launch(arrayOf("*/*"))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = kind.label(strings),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showKindPicker = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showFormat) {
        AlertDialog(
            onDismissRequest = { showFormat = false },
            title = { Text(strings.dictionaryFormatTitle) },
            text = {
                // 格式範例要能複製：使用者通常是拿這一段去改自己的檔案。
                SelectionContainer {
                    Text(
                        text = strings.dictionaryFormatBody,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showFormat = false }) {
                    Text(strings.done)
                }
            }
        )
    }

    pendingDelete?.let { info ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(strings.dictionaryDeleteTitle) },
            text = {
                Text(
                    text = strings.dictionaryDeleteBody(info.displayName(strings)),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        scope.launch {
                            val removed = withContext(Dispatchers.IO) { store.delete(info) }
                            refreshTick++
                            if (!removed) {
                                snackbar.showSnackbar(
                                    strings.dictionaryError(
                                        DictionaryError.STORE_FAILED,
                                        info.displayName(strings)
                                    )
                                )
                            }
                        }
                    }
                ) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

