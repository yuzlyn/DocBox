package com.yuzlyn.mdeditor.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import com.yuzlyn.mdeditor.ui.component.ConstrainedContent
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.screen.SegmentedListGroup
import com.yuzlyn.mdeditor.ui.screen.SettingsRow
import com.yuzlyn.mdeditor.ui.screen.toggleRow
import com.yuzlyn.mdeditor.ui.theme.AppAlertDialog
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.AppScaffold
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.appScrollPadding
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults

/**
 * 統計的開關面板。
 *
 * 「全部關掉」是第一等公民：總開關一關，側欄的統計頁直接消失、也不再寫任何檔案。 下面四個子開關只有在總開關開著時才有意義，關著時全部禁用（不是隱藏）——
 * 讓使用者還看得到自己先前怎麼設定的，重新打開時不必重配。
 */
@Composable
fun StatsSettingsScreen(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var confirmClear by remember { mutableStateOf(false) }
    val enabled = settings.statsEnabled

    val scroll = rememberScrollState()
    AppScaffold(
        title = strings.statsSettingsTitle,
        scrollOffset = { scroll.value },
        navigationIcon = { BackNavigationIcon(onBack, strings.back) },
    ) { topInset ->
        ConstrainedContent(maxWidth = 720.dp) {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .verticalScroll(scroll, flingBehavior = MochiScrollDefaults.flingBehavior())
                        .padding(appScrollPadding(Space.s200, top = topInset + Space.s200)),
                verticalArrangement = Arrangement.spacedBy(Space.s400),
            ) {
                SegmentedListGroup(
                    title = strings.statsSettingsTitle,
                    rows =
                        listOf(
                            toggleRow(
                                icon = AppIcons.BarChart,
                                title = strings.statsEnabledLabel,
                                checked = enabled,
                                enabled = true,
                                onCheckedChange = { checked ->
                                    onChange { it.copy(statsEnabled = checked) }
                                },
                            ),
                            toggleRow(
                                icon = AppIcons.Schedule,
                                title = strings.statsTrackReading,
                                checked = settings.statsTrackReading,
                                enabled = enabled,
                                onCheckedChange = { checked ->
                                    onChange { it.copy(statsTrackReading = checked) }
                                },
                            ),
                            toggleRow(
                                icon = AppIcons.EditNote,
                                title = strings.statsTrackDocuments,
                                checked = settings.statsTrackDocuments,
                                enabled = enabled,
                                onCheckedChange = { checked ->
                                    onChange { it.copy(statsTrackDocuments = checked) }
                                },
                            ),
                            toggleRow(
                                icon = AppIcons.DateRange,
                                title = strings.statsShowHeatmap,
                                checked = settings.statsShowHeatmap,
                                enabled = enabled,
                                onCheckedChange = { checked ->
                                    onChange { it.copy(statsShowHeatmap = checked) }
                                },
                            ),
                            toggleRow(
                                icon = AppIcons.MenuBook,
                                title = strings.statsShowRanking,
                                checked = settings.statsShowRanking,
                                enabled = enabled,
                                onCheckedChange = { checked ->
                                    onChange { it.copy(statsShowRanking = checked) }
                                },
                            ),
                        ),
                )

                SegmentedListGroup(
                    title = strings.statsClearData,
                    rows =
                        listOf(
                            SettingsRow(
                                icon = AppIcons.Delete,
                                title = strings.statsClearData,
                                showChevron = false,
                                onClick = { confirmClear = true },
                            )
                        ),
                )
            }
        }
    }

    AppAlertDialog(
        visible = confirmClear,
        onDismissRequest = { confirmClear = false },
        title = strings.statsClearData,
        message = strings.statsClearDataSummary,
        confirmLabel = strings.statsClearData,
        cancelLabel = strings.cancel,
        destructive = true,
        onConfirm = onClear,
    )
}
