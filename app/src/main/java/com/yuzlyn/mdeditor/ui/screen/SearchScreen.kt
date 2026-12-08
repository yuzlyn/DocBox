package com.yuzlyn.mdeditor.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.navigation.MochiCompactTitleScaffold
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.AppSurfaceFill
import com.yuzlyn.mdeditor.ui.theme.contentColorFor
import ui.feice.mochi.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.NoteModel
import com.yuzlyn.mdeditor.ui.component.ConstrainedContent
import com.yuzlyn.mdeditor.ui.component.pressRipple
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.AppScaffold
import ui.feice.mochi.basic.MochiButtonStyle

/** 獨立搜尋頁：從主頁搜索欄左側進入，即時過濾所有筆記。 */
@Composable
fun SearchScreen(
    notes: List<NoteModel>,
    onOpenNote: (String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val results = remember(notes, query) {
        val q = query.trim()
        if (q.isEmpty()) {
            emptyList()
        } else {
            notes.filter { note ->
                note.title.contains(q, ignoreCase = true) ||
                        note.content.contains(q, ignoreCase = true)
            }
        }
    }

    AppScaffold(title = strings.searchPageTitle,navigationIcon = {
                    MochiIconButton( style = MochiButtonStyle.Text,onClick = onBack,) {
                        MochiIonicon(
name = AppIcons.ArrowBack,
                            contentDescription = strings.back
)
                    }
                },containerColor = MochiTheme.colorScheme.surface) { innerPadding ->
        ConstrainedContent(
            maxWidth = 720.dp,
            modifier = Modifier.padding(innerPadding).padding(horizontal = Space.s200)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
            // Mochi 的 MochiTextField 只收 `placeholder: String`（沒有 M3 的
            // composable slot），所以直接傳字串；位置與大小完全不變。
            MochiTextField(value = query,onValueChange = { query = it },placeholder = strings.searchNotes,modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),singleLine = true)
            Spacer(modifier = Modifier.height(Space.s200))

            val trimmed = query.trim()
            when {
                trimmed.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = strings.searchNotes,
                            style = MochiTheme.textStyles.bodyLarge,
                            color = MochiTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                results.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = strings.noMatchNotes,
                            style = MochiTheme.textStyles.bodyLarge,
                            color = MochiTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(Space.s150),
                        // 系統手勢列：innerPadding 不含底部，最後一張結果卡原本貼在螢幕底緣、
                        // 一半在手勢區裡。`navigationBarsPadding()` 不能直接掛在 LazyColumn 上
                        // （那會連視窗一起縮、清單滾不到底），要併進 contentPadding。
                        modifier = Modifier.navigationBarsPadding(),
                        contentPadding = PaddingValues(bottom = Space.s200)
                    ) {
                        items(results, key = { it.id }) { note ->
                            // 形狀只交給 AppSurface 的 shape，波紋讀同一個物件：
                            // 若改用 `RoundedCornerShape` 或另外再 `clip()` 一次，
                            // 長按時遮罩邊緣會和卡片圓角差一層。
                            val resultShape = MochiRoundedRectangle(Space.s200)
                            val resultInteraction = remember { MutableInteractionSource() }
                            AppSurface(shape = resultShape,color = MochiTheme.colorScheme.surfaceContainerLow,modifier = Modifier
                                    .fillMaxWidth()
                                    // 原生 ripple 不受外層 clip 影響，改用自繪且依 shape 裁切的波紋。
                                    .pressRipple(
                                        interactionSource = resultInteraction,
                                        shape = resultShape
                                    )
                                    .clickable(
                                        interactionSource = resultInteraction,
                                        indication = null
                                    ) { onOpenNote(note.id) }) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(Space.s200),
                                    verticalArrangement = Arrangement.spacedBy(Space.s100)
                                ) {
                                    Text(
                                        text = note.title.ifBlank { strings.untitled },
                                        style = MochiTheme.textStyles.titleMedium,
                                        color = MochiTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (note.content.isNotBlank()) {
                                        Text(
                                            text = note.content,
                                            style = MochiTheme.textStyles.bodyMedium,
                                            color = MochiTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}
