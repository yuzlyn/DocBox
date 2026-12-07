package com.yuzlyn.mdeditor.ui.stats

import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.navigation.MochiCompactTitleScaffold
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.ui.component.ConstrainedContent
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.screen.SegmentedListGroup
import com.yuzlyn.mdeditor.ui.screen.SettingsRow
import com.yuzlyn.mdeditor.ui.theme.Space

/**
 * 統計的開關面板。
 *
 * 「全部關掉」是第一等公民：總開關一關，側欄的統計頁直接消失、也不再寫任何檔案。
 * 下面四個子開關只有在總開關開著時才有意義，關著時全部禁用（不是隱藏）——
 * 讓使用者還看得到自己先前怎麼設定的，重新打開時不必重配。
 */
@Composable
fun StatsSettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    var confirmClear by remember { mutableStateOf(false) }
    val enabled = settings.statsEnabled

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.statusBars,
                title = { Text(strings.statsSettingsTitle) },
                navigationIcon = {
                    BackNavigationIcon(onBack = onBack, description = strings.back)
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MochiTheme.colorScheme.surface,
                    scrolledContainerColor = MochiTheme.colorScheme.surfaceContainer,
                    titleContentColor = MochiTheme.colorScheme.onSurface
                )
            )
        },
        containerColor = MochiTheme.colorScheme.surface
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
                verticalArrangement = Arrangement.spacedBy(Space.s400)
            ) {
            SegmentedListGroup(
                title = strings.statsSettingsTitle,
                rows = listOf(
                    toggleRow(
                        icon = AppIcons.BarChart,
                        title = strings.statsEnabledLabel,
                        subtitle = strings.statsEnabledSummary,
                        checked = enabled,
                        enabled = true,
                        onCheckedChange = { onChange(settings.copy(statsEnabled = it)) }
                    ),
                    toggleRow(
                        icon = AppIcons.Schedule,
                        title = strings.statsTrackReading,
                        subtitle = strings.statsTrackReadingSummary,
                        checked = settings.statsTrackReading,
                        enabled = enabled,
                        onCheckedChange = { onChange(settings.copy(statsTrackReading = it)) }
                    ),
                    toggleRow(
                        icon = AppIcons.EditNote,
                        title = strings.statsTrackDocuments,
                        subtitle = strings.statsTrackDocumentsSummary,
                        checked = settings.statsTrackDocuments,
                        enabled = enabled,
                        onCheckedChange = { onChange(settings.copy(statsTrackDocuments = it)) }
                    ),
                    toggleRow(
                        icon = AppIcons.DateRange,
                        title = strings.statsShowHeatmap,
                        subtitle = "",
                        checked = settings.statsShowHeatmap,
                        enabled = enabled,
                        onCheckedChange = { onChange(settings.copy(statsShowHeatmap = it)) }
                    ),
                    toggleRow(
                        icon = AppIcons.MenuBook,
                        title = strings.statsShowRanking,
                        subtitle = "",
                        checked = settings.statsShowRanking,
                        enabled = enabled,
                        onCheckedChange = { onChange(settings.copy(statsShowRanking = it)) }
                    )
                )
            )

            SegmentedListGroup(
                title = strings.statsClearData,
                rows = listOf(
                    SettingsRow(
                        icon = AppIcons.Delete,
                        title = strings.statsClearData,
                        subtitle = strings.statsClearDataSummary,
                        showChevron = false,
                        onClick = { confirmClear = true }
                    )
                )
            )
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(strings.statsClearData) },
            text = { Text(strings.statsClearDataSummary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        onClear()
                    }
                ) {
                    Text(strings.statsClearData, color = MochiTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(strings.cancel) }
            }
        )
    }
}

/** 一行開關：整列可點，行為與右邊的 Switch 一致。 */
@Composable
private fun toggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
): SettingsRow = SettingsRow(
    icon = icon,
    title = title,
    subtitle = subtitle,
    showChevron = false,
    enabled = enabled,
    trailing = {
        Switch(
            checked = checked,
            enabled = enabled,
            // 整列統一處理 enabled 與 onCheckedChange，Switch 只顯示目前狀態。
            onCheckedChange = null
        )
    },
    onClick = { if (enabled) onCheckedChange(!checked) }
)
