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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import com.yuzlyn.mdeditor.ui.theme.AppIcons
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

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.statusBars,
                title = {
                    Text(strings.searchPageTitle, style = MochiTheme.textStyles.titleLarge)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        MochiIonicon(
name = AppIcons.ArrowBack,
                            contentDescription = strings.back
)
                    }
                }
            )
        },
        containerColor = MochiTheme.colorScheme.surface
    ) { innerPadding ->
        ConstrainedContent(
            maxWidth = 720.dp,
            modifier = Modifier.padding(innerPadding).padding(horizontal = Space.s200)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(strings.searchNotes) },
                singleLine = true,
                shape = RoundedCornerShape(Space.s600),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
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
                        contentPadding = PaddingValues(bottom = Space.s200)
                    ) {
                        items(results, key = { it.id }) { note ->
                            val resultShape = RoundedCornerShape(Space.s200)
                            val resultInteraction = remember { MutableInteractionSource() }
                            Surface(
                                shape = resultShape,
                                color = MochiTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    // 原生 ripple 不受外層 clip 影響，改用自繪且依 shape 裁切的波紋。
                                    .pressRipple(
                                        interactionSource = resultInteraction,
                                        shape = resultShape
                                    )
                                    .clickable(
                                        interactionSource = resultInteraction,
                                        indication = null
                                    ) { onOpenNote(note.id) }
                            ) {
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
