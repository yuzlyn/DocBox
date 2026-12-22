package com.yuzlyn.mdeditor.ui.screen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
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
import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import com.yuzlyn.mdeditor.ui.component.ConstrainedContent
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.i18n.dictionaryError
import com.yuzlyn.mdeditor.ui.i18n.displayName
import com.yuzlyn.mdeditor.ui.i18n.label
import com.yuzlyn.mdeditor.ui.i18n.title
import com.yuzlyn.mdeditor.ui.theme.AppAlertDialog
import com.yuzlyn.mdeditor.ui.theme.AppFilledButton
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.AppScaffold
import com.yuzlyn.mdeditor.ui.theme.AppTextButton
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.appScrollPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme

/**
 * 詞庫管理：看目前有哪幾本辭書、匯入新的、刪掉不要的。
 *
 * 匯入是**複製**進 App 目錄，不是留一個 SAF 授權：授權會過期，而使用者 期待的是「放進來就一直都在」。複製完的檔案不再需要外部讀取權限。
 *
 * 這個頁面只做檔案管理，查詞在閱讀器的選取選單裡；兩邊共用 [DictionaryStore]， 所以匯入完立刻就能查。
 */
@Composable
fun DictionarySettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val store = remember { DictionaryStore(context) }
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val toast = rememberMochiToastState()
    MochiToastHost(state = toast)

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
        dictionaries =
            withContext(Dispatchers.IO) {
                runCatching { store.installed() }.getOrElse { emptyList() }
            }
        loading = false
    }

    val picker =
        rememberLauncherForActivityResult(
            // 多選：StarDict 辭書的索引與資料是分開的兩個檔案，一次只能選一個的話
            // 使用者根本匯不進來。單檔格式（JSON／TSV／CSV）照樣只選一個就好。
            contract = ActivityResultContracts.OpenMultipleDocuments()
        ) { uris: List<Uri> ->
            if (uris.isEmpty()) return@rememberLauncherForActivityResult
            scope.launch {
                importing = true
                val result =
                    withContext(Dispatchers.IO) { runCatching { store.import(uris, importKind) } }
                importing = false
                result
                    .onSuccess { info ->
                        refreshTick++
                        toast.show(strings.dictionaryImportedDone(info.displayName(strings)))
                    }
                    .onFailure { failure ->
                        val message =
                            (failure as? DictionaryException)?.let {
                                strings.dictionaryError(it.error, it.message)
                            } ?: strings.dictionaryError(DictionaryError.UNREADABLE, null)
                        toast.show(message)
                    }
            }
        }

    val builtins = dictionaries.filter { it.builtin }
    val imported = dictionaries.filterNot { it.builtin }

    val scroll = rememberScrollState()
    AppScaffold(
        title = strings.dictionaryManage,
        scrollOffset = { scroll.value },
        navigationIcon = { BackNavigationIcon(onBack, strings.back) },
    ) { topInset ->
        ConstrainedContent(maxWidth = 720.dp) {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .verticalScroll(scroll)
                        .padding(appScrollPadding(Space.s200, top = topInset + Space.s200)),
                verticalArrangement = Arrangement.spacedBy(Space.s300),
            ) {
                if (loading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MochiProgressRing(progress = null, modifier = Modifier.size(Space.s300))
                        Spacer(Modifier.width(Space.s200))
                        Text(
                            text = strings.dictionaryLoading,
                            style = MochiTheme.textStyles.bodyMedium,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    if (builtins.isNotEmpty()) {
                        SegmentedListGroup(
                            title = strings.dictionaryBuiltin,
                            rows =
                                builtins.map { info ->
                                    SettingsRow(
                                        icon = AppIcons.MenuBook,
                                        title = info.displayName(strings),
                                        subtitle =
                                            listOf(
                                                    info.kind.label(strings),
                                                    strings.dictionaryEntries(info.entryCount),
                                                )
                                                .joinToString(" · "),
                                        showChevron = false,
                                        // 內建辭書不能刪也不必點；列本身仍保持正常顏色。
                                        enabled = false,
                                        dimWhenDisabled = false,
                                        onClick = {},
                                    )
                                },
                        )
                    }

                    SegmentedListGroup(
                        title = strings.dictionaryImported,
                        rows =
                            buildList {
                                if (imported.isEmpty()) {
                                    add(
                                        SettingsRow(
                                            icon = AppIcons.Info,
                                            title = strings.dictionaryEmpty,
                                            showChevron = false,
                                            enabled = false,
                                            dimWhenDisabled = false,
                                            onClick = {},
                                        )
                                    )
                                } else {
                                    imported.forEach { info ->
                                        add(
                                            SettingsRow(
                                                icon = AppIcons.MenuBook,
                                                title = info.displayName(strings),
                                                subtitle =
                                                    listOf(
                                                            info.kind.label(strings),
                                                            strings.dictionaryEntries(
                                                                info.entryCount
                                                            ),
                                                        )
                                                        .joinToString(" · "),
                                                showChevron = false,
                                                // 點列不做任何事；刪除是右邊那顆獨立按鈕。
                                                enabled = false,
                                                dimWhenDisabled = false,
                                                trailing = {
                                                    MochiIconButton(
                                                        style = MochiButtonStyle.Text,
                                                        onClick = { pendingDelete = info },
                                                    ) {
                                                        MochiIonicon(
                                                            name = AppIcons.Delete,
                                                            contentDescription = strings.delete,
                                                            tint = MochiTheme.colorScheme.error,
                                                        )
                                                    }
                                                },
                                                onClick = {},
                                            )
                                        )
                                    }
                                }
                            },
                    )
                }

                AppFilledButton(
                    onClick = { showKindPicker = true },
                    enabled = !importing,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    if (importing) {
                        MochiProgressRing(progress = null, modifier = Modifier.size(Space.s250))
                        Spacer(Modifier.width(Space.s150))
                        Text(strings.dictionaryImporting)
                    } else {
                        MochiIonicon(name = AppIcons.Add, contentDescription = null)
                        Spacer(Modifier.width(Space.s150))
                        Text(strings.dictionaryImport)
                    }
                }

                // 內建辭書只有六本；缺的語言（德語、俄語、瑞典語…）與更完整的
                // 版本都得自己拿。按鈕只負責「用瀏覽器開啟下載頁」——App 本身
                // 不發出任何請求，下載與解壓都在 App 之外完成。
                SegmentedListGroup(
                    title = strings.dictionarySourcesTitle,
                    rows =
                        DictionarySource.entries.map { source ->
                            SettingsRow(
                                icon = AppIcons.Download,
                                title = source.title(strings),
                                // 格式與條目數是語言中立的事實，直接由資料層帶過來；
                                // 「約十萬條」這種等級用同一個 dictionaryEntries 換算。
                                subtitle =
                                    buildString {
                                        append(source.format)
                                        if (source.entries > 0) {
                                            append(" · ")
                                            append(strings.dictionaryEntries(source.entries))
                                        }
                                    },
                                onClick = { runCatching { uriHandler.openUri(source.url) } },
                            )
                        },
                )

                AppTextButton(onClick = { showFormat = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(strings.dictionaryFormatTitle)
                }

                // CC BY-SA 要求標明出處；內建漢英／漢法的大詞庫不是我們寫的，
                // 這句話放在詞庫管理頁，使用者不必翻說明頁才看得到。
                Text(
                    text = strings.dictionaryLicenseNote,
                    style = MochiTheme.textStyles.labelSmall,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(top = Space.s100),
                )

                Spacer(Modifier.size(Space.s200))
            }
        }
    }

    AppAlertDialog(
        visible = showKindPicker,
        onDismissRequest = { showKindPicker = false },
        title = strings.dictionaryImportPickKind,
        confirmLabel = strings.cancel,
    ) {
        DictionaryKind.entries.forEach { kind ->
            AppTextButton(
                onClick = {
                    importKind = kind
                    showKindPicker = false
                    picker.launch(arrayOf("*/*"))
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(kind.label(strings), modifier = Modifier.fillMaxWidth())
            }
        }
    }

    AppAlertDialog(
        visible = showFormat,
        onDismissRequest = { showFormat = false },
        title = strings.dictionaryFormatTitle,
        confirmLabel = strings.done,
    ) {
        SelectionContainer {
            Text(strings.dictionaryFormatBody, style = MochiTheme.textStyles.bodySmall)
        }
    }

    AppAlertDialog(
        visible = pendingDelete != null,
        onDismissRequest = { pendingDelete = null },
        title = strings.dictionaryDeleteTitle,
        message = pendingDelete?.let { strings.dictionaryDeleteBody(it.displayName(strings)) },
        confirmLabel = strings.delete,
        cancelLabel = strings.cancel,
        destructive = true,
        onConfirm = {
            val info = pendingDelete ?: return@AppAlertDialog
            scope.launch {
                val removed = withContext(Dispatchers.IO) { store.delete(info) }
                refreshTick++
                if (!removed) {
                    toast.show(
                        strings.dictionaryError(
                            DictionaryError.STORE_FAILED,
                            info.displayName(strings),
                        )
                    )
                }
            }
        },
    )
}
