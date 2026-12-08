package com.yuzlyn.mdeditor.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.AppSurfaceFill
import com.yuzlyn.mdeditor.ui.theme.contentColorFor
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import com.yuzlyn.mdeditor.ui.component.pressRipple
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.AppText

/**
 * 單一設定行：前置圖標 + 標題 + 副標題 + 尾部裝飾。
 *
 * `icon` 是 Ionicons 的名字（見 [AppIcons]）而不是 `ImageVector`：
 * Mochi 的圖示在執行期用名字解析，編譯期拿不到 `ImageVector` 常數。
 */
internal data class SettingsRow(
    val icon: String,
    val title: String,
    val subtitle: String = "",
    val trailing: (@Composable () -> Unit)? = null,
    /** 開關類型的最後一行不需要「前往」的箭頭。 */
    val showChevron: Boolean = true,
    /** 禁用時不接收點擊，也不播放按壓動畫；開關本身另有原生禁用樣式。 */
    val enabled: Boolean = true,
    /** 單選的目前項可關閉互動但保留正常選中色；真正禁用才降透明度。 */
    val dimWhenDisabled: Boolean = true,
    val onClick: () -> Unit
)

/**
 * M3 Segmented List 分組外角/內角：
 * 外角 = shapes.large、內角 = shapes.extraSmall。
 * 首行外（頂）角、內（底）角；末行內（頂）角、外（底）角；中間行上下皆內角。
 */
internal fun segmentedShape(
    index: Int,
    size: Int,
    outer: CornerSize,
    inner: CornerSize
): RoundedCornerShape {
    val top = if (index == 0) outer else inner
    val bottom = if (index == size - 1) outer else inner
    return RoundedCornerShape(
        topStart = top,
        topEnd = top,
        bottomEnd = bottom,
        bottomStart = bottom
    )
}

/** 一行設定項：雙行高 72dp，無陰影，水波紋貼合該行分段圓角。 */
@Composable
internal fun SegmentedListItem(
    shape: RoundedCornerShape,
    row: SettingsRow
) {
    val interactionSource = remember { MutableInteractionSource() }
    val contentEnabled = row.enabled || !row.dimWhenDisabled
    // M3 的 `Surface(shape = shape, …)` 會把底色裁成該行自己的分段圓角；
    // Mochi 的 AppSurface 沒有 shape 參數（它刻意只畫底色、不改尺寸），
    // 所以圓角改由 `clip(shape)` 表達。clip 放在 padding/clickable 之前，
    // 裁剪範圍與原本 Surface 的 shape 完全一致，分段之間才咬得住。
    AppSurface(shape = shape,color = MochiTheme.colorScheme.surfaceContainerLow,modifier = Modifier
            .fillMaxWidth()
            // 原生 ripple 不受外層 clip 影響，改用自繪且依分段圓角裁切的波紋。
            .then(
                if (row.enabled) {
                    Modifier.pressRipple(interactionSource = interactionSource, shape = shape)
                } else {
                    Modifier
                }
            )
            .clickable(
                enabled = row.enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = row.onClick
            )) {
        Row(
            modifier = Modifier
                // 高度由內容撐開：長標題／長副標題會換行，固定 72dp 會被裁掉。
                // 平常維持 M3 雙行高度的觀感（72dp），內容更多時自己長高。
                .heightIn(min = Space.s900)
                .padding(horizontal = Space.s250, vertical = Space.s150),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s200)
        ) {
            MochiIonicon(
name = row.icon,
                contentDescription = null,
                modifier = Modifier.size(Space.s250),
                tint = if (contentEnabled) {
                    MochiTheme.colorScheme.onSurfaceVariant
                } else {
                    MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                }
)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    style = MochiTheme.textStyles.titleMedium,
                    color = if (contentEnabled) {
                        MochiTheme.colorScheme.onSurface
                    } else {
                        MochiTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    }
                )
                if (row.subtitle.isNotBlank()) {
                    Text(
                        text = row.subtitle,
                        style = MochiTheme.textStyles.bodySmall,
                        color = if (contentEnabled) {
                            MochiTheme.colorScheme.onSurfaceVariant
                        } else {
                            MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                        }
                    )
                }
            }
            row.trailing?.invoke()
            if (row.showChevron) {
                MochiIonicon(
name = AppIcons.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(Space.s250),
                    tint = if (contentEnabled) {
                    MochiTheme.colorScheme.onSurfaceVariant
                } else {
                    MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                }
)
            }
        }
    }
}

/** 一個分組：彩色小標籤 + Segmented List（行間距 2dp，無分割線）。 */
@Composable
internal fun SegmentedListGroup(
    title: String,
    rows: List<SettingsRow>
) {
    // Mochi 的 `AppShapes` 只暴露 `Shape`（連續曲率的 `MochiRoundedRectangle`），
    // 沒有 M3 `RoundedCornerShape.topStart` 那種「單邊角」表示法，而分段列表要的正是單邊角。
    // 這裡沿用 `AppShapes` 定義的同一組數值：外角 = large 20dp、內角 = extraSmall 4dp，
    // 半徑與改版前一致，分段之間才咬得住。
    val outer = CornerSize(20.dp)
    val inner = CornerSize(4.dp)
    Column(verticalArrangement = Arrangement.spacedBy(Space.s100)) {
        Text(
            text = title,
            style = MochiTheme.textStyles.labelLarge,
            color = MochiTheme.colorScheme.primary,
            modifier = Modifier.padding(start = Space.s200)
        )
        Column(verticalArrangement = Arrangement.spacedBy(Space.s25)) {
            // **形状要 remember，不能每行每次重组都新建。**
            //
            // `segmentedShape()` 每次都 `return RoundedCornerShape(...)`——新实例、
            // 新的 `equals` 比较基准。而 `AppSurface(shape = …)` 内部会拿它建
            // `Modifier.clip(shape)`，`shape` 一变整条裁切修饰链就重建。
            // 设定页 14 行，每次重组都是 14 个新 shape → 14 条 clip 重建，
            // 这就是「点设定页按钮更卡」的主要来源。
            //
            // 下标只与位置有关（首行/末行/中间），所以在 `rows.size` 上 remember 即可。
            val shapes = remember(rows.size) {
                List(rows.size) { index -> segmentedShape(index, rows.size, outer, inner) }
            }
            rows.forEachIndexed { index, row ->
                // **必須給 key。**
                //
                // `SettingsRow` 是 data class，而它的 `onClick` / `trailing` 是 lambda：
                // 每次父層重組都會產生新的函式實例，於是 `rows` 每次都「不相等」。
                // 沒有 key 時，Compose 只能按位置復用，一行的按壓狀態（水波紋、
                // `pressRipple` 的動畫值）會被鄰居的狀態污染——按下瞬間整組重新組合，
                // 波紋剛開始畫就被打斷。
                //
                // 用 `icon + title` 當 key：同一組設定裡這兩者不會重複，
                // 而且與 `onClick` 無關，所以 lambda 換新也不會讓節點重建。
                key(row.icon, row.title) {
                    SegmentedListItem(
                        shape = shapes[index],
                        row = row
                    )
                }
            }
        }
    }
}

/**
 * 子頁面的互斥選項：Switch + 可換行文字。
 *
 * 已選項不能再被關成「零個選項」，所以整列與 Switch 都只在未選時回應開啟。
 * Switch 只顯示狀態，實際切換與動畫統一走整列，避免雙重反饋。
 *
 * **按壓回饋必須是自繪的 `pressRipple`，不能只寫裸 `clickable`。**
 * 裸 `clickable` 用的是 Compose 的預設 indication——一整塊平的黑色矩形，而且它是
 * 依節點邊界畫的、不跟圓角；這一行在分段列表裡是 `AppSurface(shape = …)` 的圓角列，
 * 按下去就會看到一個方塊壓在圓角上。形狀用與列一致的 12dp 圓角，
 * 並且與 `clickable` 共用同一個 `InteractionSource`、`indication = null`。
 */
/**
 * 延後執行「會讓整棵樹重組」的切換動作，先把按壓回饋畫完。
 *
 * ## 為什麼需要這個
 *
 * 亮暗色切換、莫奈取色、自訂莫奈色都會換掉整套 `MochiTheme.colorScheme`，
 * 於是**整棵 UI 樹在同一幀內全部重組**（420ms 的 Oklab 過場期間每幀都重組一次）。
 * 若在點擊回呼裡直接寫設定，按下那一刻的水波紋還沒描到螢幕，
 * 畫面就已經被新配色的重組搶走——使用者看到的就是「按鈕和變色同時發生、
 * 而且有個頓挫感」。
 *
 * ## 為什麼不能只用 `withFrameNanos { }`
 *
 * 試過了，沒用。`withFrameNanos` 的回呼是在**下一幀開始、繪製之前**執行，
 * 主題在那個時間點就被換掉，那一幀畫出來的還是新配色——
 * 等於完全沒有把按壓動畫讓出來。
 *
 * 只有真正的 `delay` 才能讓中間至少一次完整的「量測 → 繪製」跑完，
 * 水波紋因此真的出現在螢幕上，之後才輪到配色切換。
 *
 * ## 500ms 的取捨
 *
 * 按壓動畫（`pressRipple` 的 alpha/radius，spatial spring）大約 150–200ms 到位，
 * 所以 500ms 不是「等動畫跑完」的必要值，而是留出「看得出按下了」的餘裕。
 * 代價是點下去到變色之間有半秒空隙；因為這段時間螢幕上已經有按壓波紋，
 * 感知上不會是「點了沒反應」，而是「按下去、然後切換」。
 *
 * 覺得太慢就改這個常數：150–200ms 是「剛好看得出按下」的下限。
 */
private const val SWITCH_SETTLE_MS = 500L

/**
 * 互斥單選組的「視覺先行狀態」。
 *
 * ## 為什麼需要
 *
 * 莫奈取色 / 自訂莫奈色是同一個互斥組：點 A 時 **A 要打開、B 要關掉**。
 * 但兩個開關的 `checked` 都綁在同一個來自 `settings` 的值上，於是實際順序是：
 *
 *   點 A →（延遲）→ 寫入設定 → settings 變 → **A 打開與 B 關閉同時發生**，
 *   而這一刻主題也正好在換色。
 *
 * 使用者看到的是「もう一つのボタンが主題改變時才切換」——
 * 另一個按鈕的動畫跟主題撞在一起。
 *
 * ## 做法
 *
 * 把「哪一個被選中」提到這一組的頁面層，成為一個**本地狀態**：
 * 點下去立刻改本地狀態，於是 A 的打開與 B 的關閉**同時、立即**開始跑，
 * 兩者的動畫一起播完；主題則在延遲之後才提交。
 * 這樣「按鈕動畫」與「主題換色」在時間上完全不重疊。
 *
 * @param committed 目前在設定裡真實生效的那個值（外部真相）。
 * @param onCommit 延遲之後真正寫入設定的回呼。
 */
@Composable
internal fun <T> rememberGroupSelection(
    committed: T,
    onCommit: (T) -> Unit
): GroupSelection<T> {
    // 本地先行狀態：點下去立刻改它，讓整組的開關同時翻面。
    var local by remember(committed) { mutableStateOf(committed) }
    // 外部真相變了（例如別處改了設定）就無條件跟隨。
    LaunchedEffect(committed) { local = committed }
    val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    DisposableEffect(scope) {
        onDispose { scope.cancel() }
    }
    val latestCommit by rememberUpdatedState(onCommit)
    val selection = remember(scope) {
        GroupSelection<T>(
            read = { local },
            choose = { picked ->
                // 1) 先讓整組的視覺狀態立刻到位（兩顆開關同時開始各自的動畫）。
                local = picked
                // 2) 動畫播完之後才提交主題。
                scope.launch {
                    delay(SWITCH_SETTLE_MS)
                    latestCommit(picked)
                }
            }
        )
    }
    return selection
}

/** [rememberGroupSelection] 的結果：讀目前視覺選中項、選擇新的。 */
internal class GroupSelection<T>(
    private val read: () -> T,
    val choose: (T) -> Unit
) {
    /** 這一組目前「視覺上」選中的是哪一個。 */
    fun selected(): T = read()
}

/**
 * 把 [action] 包成「先讓按壓回饋畫完、再執行」的點擊回呼。
 *
 * 用 `rememberUpdatedState` 讀 [action]：這個回呼會被 `remember` 留住，
 * 直接捕獲參數會讓它一直指著第一次組合時的那份 lambda
 * （其中帶的 `settings` 也會是舊快照）。
 */
@Composable
internal fun rememberDeferredSwitch(action: () -> Unit): () -> Unit {
    // **協程必須綁在「不會因為這次點擊而消失」的地方。**
    //
    // 這裡踩過兩個坑：
    //  1. `rememberCoroutineScope()`：它綁的是這個 composable 的存在。
    //     點亮暗色/換配色會讓整棵樹重組，一旦這一行被移出組合，協程連同
    //     還沒到點的 `delay` 一起被取消——延遲看起來完全沒生效。
    //  2. 把 `LaunchedEffect(pending)` 放在行內部：行重組時同樣會被取消。
    //
    // 所以改用一個**獨立的頂層作用域**：`MainScope()` 掛在 `remember` 上，
    // 它的生命週期跟著這個可組合項的宿主，而不是某一行。
    // `DisposableEffect` 負責在真正離開時取消，避免洩漏。
    val latest by rememberUpdatedState(action)
    val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    DisposableEffect(scope) {
        onDispose { scope.cancel() }
    }
    return remember {
        {
            scope.launch {
                delay(SWITCH_SETTLE_MS)
                latest()
            }
        }
    }
}

@Composable
internal fun SettingsRadioRow(
    selected: Boolean,
    onClick: () -> Unit,
    /**
     * 由 [rememberGroupSelection] 提供的「視覺選中狀態」。
     *
     * 給了它之後，開關的 `checked` 就看這個、而不是看 [selected]：
     * 同組的每一顆都從同一個來源讀，於是「點 A」時 A 打開與 B 關閉
     * **同時**發生（各自跑自己的滑動動畫），主題才在延遲後跟上。
     *
     * 沒給（單獨的開關列，例如「顯示行號」）就退回原本行為。
     */
    visualSelected: Boolean = selected,
    label: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = MochiTheme.shapes.large
    // **開關要「先自己動完」，再輪到主題。**
    //
    // `checked` 若直接綁 `selected`（＝寫進去的設定），順序會是：
    // 等延遲 → 寫入設定 → **開關的滑動動畫與主題的 420ms 換色同時開始**。
    // 使用者看到「按鈕還在動，顏色已經在變」。
    //
    // 所以視覺狀態走 `visualSelected`（可由頁面層的 `rememberGroupSelection`
    // 統一提供），點下去立刻翻面、動畫自己跑完，主題才在延遲後跟上。
    var localChecked by remember(visualSelected) { mutableStateOf(visualSelected) }
    // 外部值變了（例如別處改了設定）就無條件以外部為準。
    LaunchedEffect(visualSelected) { localChecked = visualSelected }
    val clickAction = rememberDeferredSwitch {
        // 先讓開關翻面（下一次重組就會畫出新位置），
        // 等它動完這段延遲之後，才真的寫設定、換主題。
        onClick()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (visualSelected) {
                    // 已選項不接受操作，也不播放空反饋（AGENTS 第 15 條）。
                    Modifier
                } else {
                    Modifier.pressRipple(interactionSource = interactionSource, shape = shape)
                }
            )
            .clickable(
                enabled = !visualSelected,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    localChecked = true
                    clickAction()
                }
            )
            .padding(vertical = Space.s150),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s200)
    ) {
        Box(modifier = Modifier.weight(1f)) { label() }
        // 已選項不接受操作，也不播放空反饋；外觀仍保持選中而不是禁用灰階
        //（所以刻意不傳 enabled = false：那會把開關畫成禁用色）。
        // Mochi 的 MochiSwitch 與 M3 一樣，onCheckedChange = null 即唯讀。
        MochiSwitch(
            checked = localChecked,
            onCheckedChange = if (localChecked) null else {
                { _ ->
                    localChecked = true
                    clickAction()
                }
            }
        )
    }
}

/** 單選文字：選中項使用較高字重（emphasized）。 */
@Composable
internal fun RadioLabel(text: String, selected: Boolean) {
    // Mochi 的 `Text` 沒有 fontWeight，選中／未選中的字重差別改走 AppText。
    AppText(
        text = text,
        style = if (selected) {
            MochiTheme.textStyles.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
        } else {
            MochiTheme.textStyles.bodyLarge
        },
        color = MochiTheme.colorScheme.onSurface
    )
}
