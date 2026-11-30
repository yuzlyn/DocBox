package com.yuzlyn.mdeditor.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.dictionary.DictionaryKind
import com.yuzlyn.mdeditor.data.dictionary.DictionaryLookup
import com.yuzlyn.mdeditor.data.dictionary.DictionaryQuery
import com.yuzlyn.mdeditor.data.dictionary.DictionaryStore
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.i18n.displayName
import com.yuzlyn.mdeditor.ui.i18n.label
import com.yuzlyn.mdeditor.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 查詞面板：六個分頁（英漢／英英／法漢／漢語／漢英／漢法）+ 查詢結果。
 *
 * 預設分頁由「選到的字」與「書的語言」猜（見 [DictionaryQuery.guessKind]），
 * 猜錯只是多按一下，不會擋住任何操作。四本辭書的結果分開列，
 * 使用者才知道這個釋義是誰給的——內建精簡版與自己匯入的大辭書，可信度不一樣。
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)
@Composable
fun DictionaryLookupSheet(
    /** 長按選取到的原文；面板自己會收成一個可查的詞。 */
    query: String,
    /** 書的語言標籤（EPUB 的 dc:language）；只用來猜預設分頁。 */
    bookLanguage: String?,
    onDismiss: () -> Unit,
    onOpenDictionaries: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val store = remember { DictionaryStore(context) }

    // 切分頁時查詢字不變；按建議詞時才換。兩個狀態分開，才不會一換分頁就退回原句。
    var activeQuery by remember(query) { mutableStateOf(DictionaryQuery.primaryTerm(query)) }
    var kind by remember(query, bookLanguage) {
        mutableStateOf(DictionaryQuery.guessKind(query, bookLanguage))
    }
    var result by remember { mutableStateOf<DictionaryLookup?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(activeQuery, kind) {
        loading = true
        // 開檔、二分查找、關檔都在 IO：十萬條的辭書在 main 上掃會直接掉幀。
        result = withContext(Dispatchers.IO) { store.lookup(activeQuery, kind) }
        loading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // 留給結果清單的高度＝面板高度扣掉標題、六個分頁與底部「詞庫管理」。
            // 橫向或 200% 字級時視窗只有 360dp 高，寫死 460dp 會把底部按鈕推出畫面。
            val listMaxHeight = (maxHeight - 260.dp).coerceIn(160.dp, 460.dp)
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = Space.s200)) {
                    Text(
                        text = activeQuery.ifBlank { query },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = kind.label(strings),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Space.s50)
                    )
                    Spacer(Modifier.height(Space.s150))
                    // 六個分頁用 chips 而不是 segmented button：法文的「ANG–CHI」
                    // 比中文長一倍，四格等分會在 360dp 上被壓成兩行；FlowRow 自己換行。
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Space.s100),
                        verticalArrangement = Arrangement.spacedBy(Space.s100)
                    ) {
                        DictionaryKind.entries.forEach { entry ->
                            FilterChip(
                                selected = entry == kind,
                                onClick = { kind = entry },
                                label = { Text(entry.label(strings)) }
                            )
                        }
                    }
                    Spacer(Modifier.height(Space.s150))
                }

                when {
                    loading -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LoadingIndicator(modifier = Modifier.size(Space.s400))
                    }

                    result == null || result?.hits.isNullOrEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = listMaxHeight)
                                // 建議詞很多時（或字級很大）這一段自己捲，底部的
                                // 「詞庫管理」才不會被推出面板。
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = Space.s200, vertical = Space.s150)
                        ) {
                            Text(
                                text = strings.dictionaryNoResult(activeQuery.ifBlank { query }),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val suggestions = result?.suggestions.orEmpty()
                            if (suggestions.isNotEmpty()) {
                                Spacer(Modifier.height(Space.s150))
                                Text(
                                    text = strings.dictionarySuggestions,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(Space.s100))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(Space.s100),
                                    verticalArrangement = Arrangement.spacedBy(Space.s100)
                                ) {
                                    suggestions.forEach { word ->
                                        AssistChip(
                                            onClick = { activeQuery = word },
                                            label = { Text(word) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            // 釋義可能很長；面板本身不再包一層 verticalScroll，
                            // 清單自己就是唯一的滾動容器。
                            .heightIn(max = listMaxHeight),
                        contentPadding = PaddingValues(
                            start = Space.s200,
                            end = Space.s200,
                            bottom = Space.s200
                        )
                    ) {
                        result?.hits.orEmpty().forEach { hit ->
                            item(key = "src-${hit.info.id}") {
                                Text(
                                    text = hit.info.displayName(strings),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = Space.s150, bottom = Space.s50)
                                )
                            }
                            itemsIndexed(
                                items = hit.entries,
                                // 同一部辭書可能有兩條完全相同的詞條（轉檔常見），
                                // 用內容當 key 會撞；索引才是唯一。
                                key = { index, _ -> "${hit.info.id}-$index" }
                            ) { _, entry ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = Space.s100)
                                ) {
                                    Text(
                                        text = entry.headword,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.height(Space.s50))
                                    // 釋義可以選取複製：查到的例句、譯名常被拿去做筆記。
                                    SelectionContainer {
                                        Text(
                                            text = entry.definition,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Space.s150, vertical = Space.s100),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onOpenDictionaries) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(Space.s200)
                        )
                        Spacer(Modifier.width(Space.s100))
                        Text(strings.dictionaryManage)
                    }
                }
            }
        }
    }
}
