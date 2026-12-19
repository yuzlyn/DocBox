package com.yuzlyn.mdeditor.ui.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.MochiButtonStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.yuzlyn.mdeditor.data.fonts.FontStore
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.noteFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.yuzlyn.mdeditor.ui.theme.AppAlertDialog

/**
 * 字型設定頁：匯入、刪除、分別指定「編輯」與「閱讀」的預設字型。
 *
 * 字型庫就是 `filesDir/fonts` 的檔案清單（見 [FontStore]），沒有第二份索引，
 * 所以刪檔就是刪字型，不會出現「列表還在、檔案沒了」的鬼狀態。
 *
 * 每一列的預覽直接用該字型渲染自己的名字 —— 選字型這件事，看比讀有用。
 */
@Composable
fun FontSettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fonts by remember { mutableStateOf(FontStore.list(context)) }
    var failed by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<FontStore.FontFile?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val imported = withContext(Dispatchers.IO) { FontStore.import(context, uri) }
            fonts = FontStore.list(context)
            failed = imported == null
        }
    }

    SettingsDetailScaffold(title = strings.font, onBack = onBack) {
        DetailSection(strings.fontLibrary) {
            if (fonts.isEmpty()) {
                Text(
                    text = strings.fontEmpty,
                    style = MochiTheme.textStyles.bodyMedium,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Space.s200, vertical = Space.s150)
                )
            }
            fonts.forEach { font ->
                val family = noteFontFamily(font.fileName)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Space.s150),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.s200)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = font.displayName,
                            style = MochiTheme.textStyles.bodyLarge.copy(
                                fontFamily = family
                            ),
                            color = MochiTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${font.fileName} · ${font.sizeBytes / 1024} KB",
                            style = MochiTheme.textStyles.bodySmall,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    MochiIconButton( style = MochiButtonStyle.Text,onClick = { pendingDelete = font },) {
                        MochiIonicon(
name = AppIcons.DeleteOutline,
                            contentDescription = strings.delete,
                            tint = MochiTheme.colorScheme.onSurfaceVariant
)
                    }
                }
            }
            val importRow = SettingsRow(
                icon = AppIcons.Add,
                title = strings.fontImport,
                subtitle = strings.fontImportHint,
                showChevron = false
            ) {
                importLauncher.launch(arrayOf(
                    "font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-opentype", "application/octet-stream"
                ))
            }
            SegmentedListGroup(null, listOf(importRow))
        }

        val options = listOf(strings.systemFont to FontStore.SYSTEM) + fonts.map { it.displayName to it.fileName }
        DetailSection(strings.fontDefaultEdit) {
            options.forEachSetting { position, (label, id) ->
                val selected = settings.noteFont.ifBlank { FontStore.SYSTEM } == id
                SettingsRadioRow(selected, { onChange(settings.copy(noteFont = id)) }, position) {
                    RadioLabel(label, selected)
                }
            }
        }
        DetailSection(strings.fontDefaultReader) {
            options.forEachSetting { position, (label, id) ->
                val selected = settings.readerFont.ifBlank { FontStore.SYSTEM } == id
                SettingsRadioRow(selected, { onChange(settings.copy(readerFont = id)) }, position) {
                    RadioLabel(label, selected)
                }
            }
        }
    }

    AppAlertDialog(
        visible = pendingDelete != null,
        onDismissRequest = { pendingDelete = null },
        title = strings.fontDeleteTitle,
        message = pendingDelete?.let { strings.fontDeleteMessage(it.displayName) },
        confirmLabel = strings.delete,
        cancelLabel = strings.cancel,
        destructive = true,
        onConfirm = {
            val font = pendingDelete ?: return@AppAlertDialog
            FontStore.delete(context, font.fileName)
            // 正在用的字型被刪掉就退回系統字型，而不是留一個指不到檔案的值。
            onChange(
                settings.copy(
                    noteFont = if (settings.noteFont == font.fileName) {
                        FontStore.SYSTEM
                    } else {
                        settings.noteFont
                    },
                    readerFont = if (settings.readerFont == font.fileName) {
                        FontStore.SYSTEM
                    } else {
                        settings.readerFont
                    }
                )
            )
            fonts = FontStore.list(context)
        }
    )

    AppAlertDialog(
        visible = failed,
        onDismissRequest = { failed = false },
        title = strings.fontImportFailed,
        confirmLabel = strings.done
    )
}
