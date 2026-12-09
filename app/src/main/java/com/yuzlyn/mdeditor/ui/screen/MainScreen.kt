package com.yuzlyn.mdeditor.ui.screen

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
// `BasicText` 只在 NoteTitle 用（需要 AnnotatedString 的 inlineContent）。
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
// `MaterialShapes` 只用來取一個 `Shape`（歡迎頁九瓣底座的輪廓），
// 不是 Material 主題或元件——Mochi 沒有對應形狀集，換掉就會改變輪廓。
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import com.yuzlyn.mdeditor.ui.theme.AppSegmented
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.navigation.MochiCompactTitleScaffold
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.MochiToastState
import ui.feice.mochi.basic.rememberMochiToastState
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.AppSurfaceFill
import com.yuzlyn.mdeditor.ui.theme.AppScaffold
import com.yuzlyn.mdeditor.ui.theme.contentColorFor
import ui.feice.mochi.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuzlyn.mdeditor.data.NoteModel
import com.yuzlyn.mdeditor.data.importer.ImportFormat
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.CardShape
import com.yuzlyn.mdeditor.data.settings.NoteLayout
import com.yuzlyn.mdeditor.data.settings.NoteSort
import com.yuzlyn.mdeditor.ui.component.APPEAR_ITEM_LIMIT
import com.yuzlyn.mdeditor.ui.component.APPEAR_WINDOW_MS
import com.yuzlyn.mdeditor.ui.component.Appear
import com.yuzlyn.mdeditor.ui.component.CARD_PRESSED_SCALE
import com.yuzlyn.mdeditor.ui.component.CARD_RIPPLE_ALPHA
import com.yuzlyn.mdeditor.ui.component.MIN_PRESS_HOLD_MS
import com.yuzlyn.mdeditor.ui.component.CircleIconButton
import com.yuzlyn.mdeditor.ui.component.FabMenuEntry
import com.yuzlyn.mdeditor.ui.component.FabMenuRow
import com.yuzlyn.mdeditor.ui.component.SelectionTopBar
import com.yuzlyn.mdeditor.ui.component.noteSource
import com.yuzlyn.mdeditor.ui.component.useExpandedSideBar
import com.yuzlyn.mdeditor.ui.component.noteGridColumns
import com.yuzlyn.mdeditor.ui.component.sortNotes
import com.yuzlyn.mdeditor.ui.component.pressRipple
import com.yuzlyn.mdeditor.ui.component.TopBarButtonIconSize
import com.yuzlyn.mdeditor.ui.component.TopBarButtonMaxGrow
import com.yuzlyn.mdeditor.ui.component.TopBarButtonSize
import com.yuzlyn.mdeditor.ui.component.TopBarCircleButton
import com.yuzlyn.mdeditor.ui.component.TopBarPressScale
import com.yuzlyn.mdeditor.ui.component.TopBarTextButton
import com.yuzlyn.mdeditor.ui.component.pressScale
import com.yuzlyn.mdeditor.ui.component.resolveContentTopInset
import com.yuzlyn.mdeditor.ui.component.resolveTopBarInset
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandHorizontally
import com.yuzlyn.mdeditor.ui.theme.AppVerticalDivider
import com.yuzlyn.mdeditor.ui.theme.AppAlertDialog
import com.yuzlyn.mdeditor.ui.theme.AppSheetBody
import com.yuzlyn.mdeditor.ui.theme.AppShapes
import com.yuzlyn.mdeditor.ui.theme.AppMotion

import com.yuzlyn.mdeditor.ui.theme.rememberAppSnackbarHostState
import ui.feice.mochi.shape.MochiSuperellipse
import ui.feice.mochi.shape.MochiRoundedRectangle

/**
 * 主頁的兩個平級視圖：筆記列表與筆記本列表。
 *
 * 這個「段」放在 MainScreen 之外由呼叫端持有：抽屜現在站在兩個主頁之上，
 * 從書庫那一頁也要能直接跳到「筆記本」，段就不能只活在這一頁裡面。
 */
enum class HomeSection { NOTES, NOTEBOOKS }

/** 內容區的互斥狀態。 */
private enum class HomeContent { LOADING, WELCOME, NOTEBOOKS, EMPTY_NOTEBOOKS, EMPTY_NOTES, NOTES }

// 同 LibraryScreen：頂欄是覆蓋層，內容用 contentTopInset 跟著頂欄偏移走，
// Scaffold 的靜態 innerPadding 會讓內容在頂欄上移時留白，所以刻意不用。
@Suppress("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun MainScreen(
    notes: List<NoteModel>,
    notebookTags: List<String>,
    hasFolderSelected: Boolean,
    isImporting: Boolean,
    settings: AppSettings,
    /**
     * 用 transform 寫入，而不是傳一份組合時算好的完整設定。
     *
     * `updateAppSettings` 會在 DataStore 的鎖內讀「最新」值再套用；若這裡傳
     * `settings.copy(...)`，連點兩下時第二下仍拿著重組前的舊值，會把第一下的結果
     * 原封不動寫回去——看起來就是「切換有時沒反應，反而書庫的排版變了」。
     */
    onSettingsChange: ((AppSettings) -> AppSettings) -> Unit,
    avatarPath: String,
    /**
     * 平板側欄的「排序」只送一個請求進來。
     *
     * 側欄已經提到導覽之上，不在這一頁裡面；但排序面板（三個單選）帶著這一頁自己的
     * 暫時狀態，硬搬上去會變成全域狀態。用「請求 → 這一頁開面板 → 回報已處理」最小化耦合。
     */
    sortRequest: Boolean = false,
    onSortRequestHandled: () -> Unit = {},
    section: HomeSection,
    onSectionChange: (HomeSection) -> Unit,
    /** 目前在看的筆記本；null 就是「全部筆記」。放在主頁之上，抽屜才能清掉它。 */
    selectedTag: String?,
    onSelectTag: (String?) -> Unit,
    onNoteClick: (NoteModel) -> Unit,
    onCreateNewNote: (String, String) -> Unit,
    onFolderSelected: (Uri) -> Unit,
    onDeleteNotes: (List<String>) -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenDrawer: () -> Unit = {},
    importError: String? = null,
    onImportErrorShown: () -> Unit = {},
    onImportDocument: (Uri) -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = rememberAppSnackbarHostState()
    // 右下角加號的展開選單：一列檔案類型，點哪個開哪個。
    var fabMenuOpen by remember { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current
    // 動效 token 一律在組合範圍內讀成 val：Mochi 的 `MochiTheme.motionScheme` 是
    // @Composable getter，而 `AnimatedContent` 的 `transitionSpec`、`AnimatedVisibility`
    // 的 `enter`/`exit`、`animateItem` 的 spec 都是**一般參數或一般 lambda**，
    // 在那裡讀會編不過（`@Composable invocations can only happen from …`）。
    //
    // 型別參數照語義挑：位移 `IntOffset`、尺寸 `IntSize`、顏色 `Color`、
    // 透明度／縮放 `Float`。Mochi 的 token 本體固定是 `FiniteAnimationSpec<Float>`，
    // 這裡由 AppMotion 用同一組阻尼比／勁度重建目標型別，曲線不變。
    val fabIconRotation by animateFloatAsState(
        targetValue = if (fabMenuOpen) 45f else 0f,
        animationSpec = AppMotion.defaultSpatial<Float>(),
        label = "fab-icon"
    )
    // 展開時由圓角矩形變成正圓；用動畫中的圓角值，而不是換一個 shape。
    val fabSize = Space.s700 * 1.5f
    val fabCorner by animateDpAsState(
        targetValue = if (fabMenuOpen) fabSize / 2 else 20.dp,
        // `animateDpAsState` 要的是 `AnimationSpec<Dp>`；AppMotion 的 token 靜態型別是
        // `FiniteAnimationSpec<Float>`，所以型別參數必須明寫成 `Dp`。
        animationSpec = AppMotion.defaultSpatial<Dp>(),
        label = "fab-corner"
    )
    val fabScrimAlpha by animateFloatAsState(
        targetValue = if (fabMenuOpen) 1f else 0f,
        animationSpec = AppMotion.defaultEffects<Float>(),
        label = "fab-scrim"
    )

    // 換排版（瀑布流／列表）與頂欄切換共用的那幾條 spec：在組合範圍內先讀好，
    // 再讓 `transitionSpec { }` 與 `AnimatedVisibility` 捕獲。
    val motionFloatDefault = AppMotion.defaultSpatial<Float>()
    val motionFloatFast = AppMotion.fastSpatial<Float>()
    val motionOffsetDefault = AppMotion.defaultSpatial<IntOffset>()
    val motionOffsetFast = AppMotion.fastSpatial<IntOffset>()
    val motionOffsetSlow = AppMotion.slowSpatial<IntOffset>()
    val motionSlowEffects = AppMotion.slowEffects<Float>()
    val motionFastEffects = AppMotion.fastEffects<Float>()

    // 頂欄：內容 56dp + 下方 8dp 留白；捲動時整塊（含背景）上移並淡出，內容從下方頂上來。
    val density = LocalDensity.current
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // 浮層 Scaffold 刻意不消費 innerPadding，所以內容底部要自己避開三鍵導航與 FAB。
    val navigationBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topBarContentHeight = Space.s700
    val topBarBottomSpace = Space.s100
    // 計算集中在 `ui/component/TopBarInset.kt`，有單元測試守著（見 `TopBarInsetTest`）。
    // 這兩者必須用同一份計算，否則留白與頂欄高度會再度錯開——那正是原本的 bug。
    val topBarInset = resolveTopBarInset(statusBarHeight, topBarContentHeight, topBarBottomSpace)
    val topBarCollapseLimitPx = with(density) { topBarInset.toPx().coerceAtLeast(1f) }
    var topBarOffset by remember { mutableFloatStateOf(0f) }
    val topBarScrollConnection = remember(topBarCollapseLimitPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // 往下拖時先展回頂欄，再讓內容捲動。
                if (available.y > 0f && topBarOffset < 0f) {
                    val newOffset = (topBarOffset + available.y).coerceAtMost(0f)
                    val consumed = newOffset - topBarOffset
                    topBarOffset = newOffset
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                // 往上滑時把剩餘位移用來收合頂欄。
                if (available.y < 0f && topBarOffset > -topBarCollapseLimitPx) {
                    val newOffset = (topBarOffset + available.y)
                        .coerceAtLeast(-topBarCollapseLimitPx)
                    val delta = newOffset - topBarOffset
                    topBarOffset = newOffset
                    return Offset(0f, delta)
                }
                return Offset.Zero
            }
        }
    }


    var showNewNoteDialog by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    // **換排序＝把筆記內容整塊重建，等同「重新進這一頁」。**
    //
    // 這是這個世代計數器的唯一用途：+1 之後 `key(notesGeneration)` 換掉
    // `HomeContent.NOTES` 那一整塊（連同 `notesEntrance` 與 900ms 觀察窗、
    // 以及兩顆 `LazyStaggeredGridState`），卡片於是再播一次進場、
    // 捲動位置也回到第一排——與進頁走的是完全同一條路徑。
    //
    // 為什麼是遞增的 Int 而不是直接拿排序值當 key：
    // 排序是三選一，同一個值會被再選一次（A→B→A）。用值當 key 時第二次選 A
    // 與上一次的 A 相等，`key` 不會重建，畫面就完全沒反應。
    var notesGeneration by remember { mutableIntStateOf(0) }
    // **面板選中的排序先寫進這裡，不要只靠 `settings.noteSort`。**
    //
    // `settings` 來自 DataStore，`onSettingsChange` 是**非同步**寫入：值要繞一圈
    // 才會回到 `MainScreen`。若排序清單只讀 `settings.noteSort`，`notesGeneration++`
    // 會先拿**舊排序**重建出一份清單，等新值回來才又重排一次——
    // 重建後的那個網格剛好第二次換內容，`LazyLayoutItemAnimator` 於是又走
    // 「由上緣進場」那條路，卡片再次被擺到 y = 0。實測連點兩次就能看到。
    //
    // 把面板的值留在本地，重建那一刻用的就已經是新排序，只換一次內容。
    // 進頁時用 `settings.noteSort` 初始化，兩者之後靠下面的 `LaunchedEffect`
    // 對齊（例如使用者在設定頁改了預設排序）。
    var localSort by remember { mutableStateOf(settings.noteSort) }
    LaunchedEffect(settings.noteSort) {
        // DataStore 的值回來後才同步（含其他頁面改動）；同值時不會觸發重組。
        localSort = settings.noteSort
    }
    // 平板側欄送來的「開排序」請求：轉成這一頁自己的面板狀態再回報已處理。
    LaunchedEffect(sortRequest) {
        if (sortRequest) {
            showSortSheet = true
            onSortRequestHandled()
        }
    }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) onFolderSelected(uri) }

    // 匯入只有一個入口：不論 Word／PDF／EPUB／HTML，都先用同一個選擇器挑檔，
    // 選完交給 DocumentImporter 依副檔名與檔頭判斷類型，再走各自的解析器。
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportDocument(uri) }

    LaunchedEffect(importError) {
        if (importError != null) {
            snackbarHostState.showSnackbar(importError)
            onImportErrorShown()
        }
    }

    val filteredNotes = remember(notes, selectedTag) {
        notes.filter { note -> selectedTag == null || note.notebookTag == selectedTag }
    }

    val filteredTags = remember(notebookTags) { notebookTags }

    // 排序結果是「換排序時畫面有沒有變」的來源，也是 `animateItem` 位移的前提：
    // 新舊順序若相同，就沒有任何一張卡會動。規則集中在 [sortNotes]，三處共用。
    val sortedNotes = remember(filteredNotes, localSort) {
        sortNotes(filteredNotes, localSort)
    }

    val content = when {
        isImporting -> HomeContent.LOADING
        !hasFolderSelected -> HomeContent.WELCOME
        section == HomeSection.NOTEBOOKS ->
            if (filteredTags.isEmpty()) HomeContent.EMPTY_NOTEBOOKS else HomeContent.NOTEBOOKS
        filteredNotes.isEmpty() -> HomeContent.EMPTY_NOTES
        else -> HomeContent.NOTES
    }

    LaunchedEffect(selectedIds.isEmpty()) {
        if (selectedIds.isNotEmpty()) keyboardController?.hide()
    }

    BackHandler(enabled = fabMenuOpen) { fabMenuOpen = false }

    // 加號只在「已選資料夾、沒有多選、且停在全部筆記」時存在。
    //
    // 這個值同時決定「選單要不要收」：以前收合的判斷散在四個 key 上，只要有一個
    // 狀態沒被觀察到（例如進入多選的那一刻剛好換區段），`fabMenuOpen` 就會留在 true，
    // 而按鈕本身已經被隱藏；等它重新出現時，第一下點擊只是把這個看不見的 true 收成
    // false——看起來就是「點了完全沒反應」。現在一律跟著可見性走。
    val fabVisible = hasFolderSelected &&
            selectedIds.isEmpty() &&
            section == HomeSection.NOTES
    LaunchedEffect(fabVisible) {
        if (!fabVisible) fabMenuOpen = false
    }
    BackHandler(enabled = selectedIds.isNotEmpty()) {
        selectedIds = emptySet()
    }

    if (showNewNoteDialog) {
        NewNoteDialog(
            existingTags = notebookTags,
            // 正在看某個筆記本時，新筆記預設就放進那個筆記本；
            // 否則會落在「標籤清單第一個」，建立後畫面上看不到任何變化。
            initialTag = selectedTag,
            onDismiss = { showNewNoteDialog = false },
            onConfirm = { title, tag ->
                onCreateNewNote(title, tag)
                showNewNoteDialog = false
            }
        )
    }

    if (showSortSheet) {
        // Mochi 的 `MochiSheet` 需要一個 `MochiSheetState`（M3 的 `ModalBottomSheet`
        // 會自己建一個）。狀態用 remember 留在組合裡，`onDismiss` 仍由呼叫端決定關閉。
        val sortSheetState = rememberMochiSheetState()
        // `MochiSheet` 是受控元件：只傳 state 不會顯示，必須在條件成立時 show()。
        LaunchedEffect(Unit) { sortSheetState.show() }
        MochiSheet(onDismiss = { showSortSheet = false }, state = sortSheetState, hideNavigationBar = false) {
            // 面板本體走 AppSheetBody：它會避開 48dp 的面板圓角與頂端抓握條。
            // 不要再自己 navigationBarsPadding()（MochiSheet 已補底部安全區）。
            AppSheetBody(title = strings.sortTitle) {
                listOf(
                    NoteSort.CUSTOM to strings.sortCustom,
                    NoteSort.CREATED to strings.sortCreated,
                    NoteSort.MODIFIED to strings.sortModified
                ).forEach { (option, label) ->
                    val rowInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressRipple(
                                interactionSource = rowInteraction,
                                shape = AppShapes.large
                            )
                            .clickable(
                                interactionSource = rowInteraction,
                                indication = null
                            ) {
                                // **換排序＝重新進這一頁：整塊內容重建、捲動回第一排。**
                                //
                                // 只做兩件事，而且都在同一個事件裡完成：
                                // ① 頂欄歸零（`topBarOffset` 往上捲時是負值，歸零後
                                //    頂欄展開到 `topBarInset` = 312px）；
                                // ② `notesGeneration++`，讓 `key(notesGeneration)`
                                //    把 `HomeContent.NOTES` 整塊換掉——
                                //    `notesEntrance` 重新回到 true、`Appear` 的
                                //    `remember` 全部作廢、兩顆捲動狀態也一起新建。
                                //
                                // **不要在這裡再呼叫 `requestScrollToItem(0)`。**
                                // 捲動狀態已經跟著 `key` 換新，本身就是從第一排開始；
                                // 而 `requestScrollToItem` 會先 `itemAnimator.reset()`
                                // （`snapToItemInternal`），接著新網格第一次測量時
                                // 動畫器沒有「上一次的 key→index」快照，
                                // 會把一批項目判定成「由上緣進場」、擺到
                                // `layoutMinOffset - accumulatedOffset`——
                                // 實測就是卡片被畫到 y = 0，直接壓在頂欄上。
                                // 這條路走過一次，症狀與舊 bug 一模一樣。
                                //
                                // 下面這串是走過的死路，留著避免重走：
                                // - 完全不碰捲動：清單用第一個可見項目的 key 維持位置，
                                //   排序後「那張卡」還在原位，但它的新鄰居換人了；
                                //   實測排序前後第一張卡都是 y=26，而頂欄底邊是 312
                                //   ——第一排整個藏在頂欄後面，看到的是中段。
                                // - 靠 `LaunchedEffect` 在新順序排好之後才捲回 0：
                                //   要等這一幀畫完才跑，那個「壓在頂欄裡」的畫面
                                //   真的會被畫出來。
                                // - 用 `animateItem(placementSpec = …)` 演換位：
                                //   途中兩張卡的矩形必然重疊，就是「上下黏成一塊」。
                                //
                                // 兩種排版都不用另外處理：`AnimatedContent` 會把舊排版
                                // 一起留在樹上，但 `key` 一換，外層整個分支都重建。
                                topBarOffset = 0f
                                // **先把新排序寫進本地狀態，再重建。**
                                // 順序很重要：`notesGeneration++` 會立刻重建內容，
                                // 那一刻必須已經能讀到新排序，否則重建出來的仍是
                                // 舊順序，等 DataStore 回流後又換一次內容——
                                // 第二次換內容會再觸發一次「由上緣進場」，卡片被
                                // 擺到 y = 0。`localSort` 與 `notesGeneration` 在同一個
                                // 事件裡改，兩者在同一幀生效，只換一次內容。
                                localSort = option
                                notesGeneration++
                                onSettingsChange { current -> current.copy(noteSort = option) }
                                showSortSheet = false
                            }
                            .padding(vertical = Space.s100),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Mochi 的 checkbox 是 `checked` + `onCheckedChange`，沒有 M3
                        // 的 `selected`/`onClick` 名字；`onCheckedChange = null` 才是唯讀
                        // （整列由外面的 Row 負責點擊，這裡只顯示勾選狀態）。
                        MochiCheckbox(
                            checked = localSort == option,
                            onCheckedChange = null
                        )
                        Spacer(modifier = Modifier.width(Space.s150))
                        Text(
                            text = label,
                            style = MochiTheme.textStyles.bodyLarge,
                            color = MochiTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(topBarScrollConnection)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 視窗寬度直接取自 Configuration，而不是 BoxWithConstraints：
            // 後者第一帧可能量到 0，`expanded` 會 false→true 閃一下，
            // 側欄就變成「每次進首頁都從 0 寬展開」——既露縫，又讓整頁重新測量（卡頓）。
            // 條件（夠寬 + 橫屏）集中在 useExpandedSideBar，兩個主頁讀同一支。
            val expanded = useExpandedSideBar()
        AppScaffold(title = null,containerColor = MochiTheme.colorScheme.surface) {
            // 頂欄為覆蓋層：內容頂端預留頂欄高度，頂欄上移時內容同步上移填補。
            // **頂端留白不得小於「頂欄完全展開」的高度。**
            //
            // 這裡原本寫 `(topBarInset + topBarOffset).coerceAtLeast(statusBarHeight)`，
            // 那是一個真實的 bug：`topBarOffset` 往上捲時可以一直收到
            // `-topBarCollapseLimitPx`，也就是 `contentTopInset` 最窄只到
            // **狀態列高度**。但頂欄本身是覆蓋層，它的實際底邊仍是
            // `topBarInset`——所以留白一旦小於它，第一排卡片就直接被頂欄蓋住。
            // 實機量到的數字：卡片 bounds 頂端 y = 15px，而頂欄底邊 y = 312px，
            // 有 297px（約 74dp）藏在頂欄後面。
            //
            // 頂欄收起時「看起來像蓋在內容上」是預期行為（它會淡出並上移），
            // 但**內容的佈局留白不該跟著縮**，否則卡片會被真的遮住。
            // 規則本身抽在 `ui/component/TopBarInset.kt`，`TopBarInsetTest` 守著。
            val contentTopInset = resolveContentTopInset(
                topBarInset = topBarInset,
                statusBarHeight = statusBarHeight,
                expanded = expanded,
            )
            Box(modifier = Modifier.fillMaxSize()) {
                // 側欄已經提到導覽之上（MainActivity），這一頁只管右邊的內容區；
                // 所以這裡不再有 Row / weight，也不再有「側欄從 0 寬展開」的問題。
                when (content) {
                    HomeContent.LOADING -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(top = contentTopInset),
                            contentAlignment = Alignment.Center
                        ) {
                            // `MochiProgressRing` 沒有預設值可省：`progress = null`
                            // 代表「不確定進度（轉圈）」，對應原本的
                            // `CircularProgressIndicator()` 無引數版本。
                            MochiProgressRing(
                                progress = null,
                                modifier = Modifier.size(Space.s600)
                            )
                        }
                    }

                    HomeContent.WELCOME -> {
                        WelcomeState(
                            innerPadding = PaddingValues(top = contentTopInset, bottom = navigationBarBottom),
                            onChooseFolder = { folderLauncher.launch(null) }
                        )
                    }

                    HomeContent.NOTEBOOKS -> {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val contentWidth = maxWidth - Space.s150 * 2
                        // 進場動效只覆蓋第一屏：延遲列表是懶載入的，之後捲進來的項目
                        // 若也重播，每滑一段就浮一次，比沒有動效更糟。
                        var notebookEntrance by remember { mutableStateOf(true) }
                        LaunchedEffect(Unit) {
                            delay(APPEAR_WINDOW_MS)
                            notebookEntrance = false
                        }
                        // 筆記本這一區沒有排序，所以它自己的捲動位置留在這裡就夠；
                        // 名稱加前綴是為了不要和外層（筆記清單）那兩顆搞混——
                        // 兩者互不相干，但同名會讓「歸零的是哪一顆」變得難以判讀。
                        val notebookMasonryState = rememberLazyStaggeredGridState()
                        val notebookListState = rememberLazyStaggeredGridState()
                        AnimatedContent(
                            targetState = settings.noteLayout,
                            // 與「全部筆記」同一段過渡：換排版是淡出＋微幅放大，不是位移。
                            transitionSpec = {
                                (
                                    fadeIn(motionFloatDefault) +
                                        scaleIn(
                                            // 平板右窗格有 900dp 宽，0.96 一次缩掉 40dp，
                                            // 整块内容像被吸了一下；横向越宽，缩放要越克制。
                                            // 手机仍是原来的 0.96（这一条不改手机）。
                                            initialScale = if (expanded) 0.985f else 0.96f,
                                            animationSpec = motionFloatDefault
                                        )
                                    ).togetherWith(
                                    fadeOut(motionFloatFast) +
                                        scaleOut(
                                            targetScale = if (expanded) 0.985f else 0.96f,
                                            animationSpec = motionFloatFast
                                        )
                                )
                            },
                            label = "notebooks-layout"
                        ) { layout ->
                        LazyVerticalStaggeredGrid(
                            // 和「全部筆記」讀同一份排版設定與同一支欄數計算：
                            // 這裡原本把列數寫死成瀑布流，按切換鈕只改了設定、畫面不動。
                            columns = StaggeredGridCells.Fixed(noteGridColumns(layout, contentWidth)),
                            state = if (layout == NoteLayout.MASONRY) notebookMasonryState else notebookListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = Space.s150,
                                top = contentTopInset + Space.s200,
                                end = Space.s150,
                                bottom = navigationBarBottom + Space.s200
                            ),
                            horizontalArrangement = Arrangement.spacedBy(Space.s100),
                            verticalItemSpacing = Space.s100
                        ) {
                            itemsIndexed(
                                items = filteredTags,
                                key = { _, tag -> tag }
                            ) { index, tag ->
                                Appear(
                                    index = index,
                                    enabled = notebookEntrance && index < APPEAR_ITEM_LIMIT,
                                    modifier = Modifier.animateItem(
                                        // 笔记本清单没有「排序」这个操作，增删的位移
                                        // 就是它唯一的动效，保留。
                                        // 位移用 `AppMotion.placement`（临界阻尼、不过冲），
                                        // 理由见该属性的注释。淡入淡出是透明度 → `Float`。
                                        fadeInSpec = motionFloatDefault,
                                        placementSpec = AppMotion.placement,
                                        fadeOutSpec = motionFloatFast
                                    )
                                ) {
                                    NotebookCard(
                                        name = tag,
                                        count = notes.count { it.notebookTag == tag },
                                        cardShape = settings.cardShape,
                                        lastModified = notes.asSequence()
                                            .filter { it.notebookTag == tag }
                                            .maxOfOrNull { it.lastModified } ?: 0L,
                                        onClick = {
                                            onSectionChange(HomeSection.NOTES)
                                            onSelectTag(tag)
                                        }
                                    )
                                }
                            }
                        }
                        }
                        }
                    }

                    HomeContent.EMPTY_NOTEBOOKS -> {
                        EmptyState(
                            innerPadding = PaddingValues(top = contentTopInset, bottom = navigationBarBottom),
                            title = strings.noNotebooks,
                            hint = strings.notebookHint
                        )
                    }

                    HomeContent.EMPTY_NOTES -> {
                        EmptyState(
                            innerPadding = PaddingValues(top = contentTopInset, bottom = navigationBarBottom),
                            title = strings.noNotes,
                            hint = strings.createFirstNote
                        )
                    }

                    HomeContent.NOTES -> {
                        // 內容區實際寬度算欄數：平板扣掉 260dp 常駐側欄後，
                        // 列表模式才不會又退回單列、左右留白。
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val contentWidth = maxWidth - Space.s150 * 2
                        // **換排序＝把這整塊重建，等同「重新進這一頁」。**
                        //
                        // `key(notesGeneration)` 的範圍刻意包住 `notesEntrance`
                        // 與那個 900ms 觀察窗：排序時世代 +1，`notesEntrance`
                        // 重新回到 true、`Appear` 的 `remember` 也全部重來，
                        // 卡片於是再播一次進場——**與進頁走的是同一條路徑**，
                        // 不是另外拼一套「排序專用」的動效。
                        //
                        // 這樣為什麼就不會「上下連成一塊」：這套進場裡沒有任何
                        // 卡片在移動。每一張都待在自己的最終位置，只往格子內側長
                        // （+24dp → 0、0.94 → 1），兩張卡之間只會變寬、不會變窄。
                        // 真正讓兩張卡重疊的是「各自飛到新位置」的位移
                        // （`animateItem(placementSpec = …)`），那條路已經封死。
                        //
                        // **只包這一塊、不包外面的 `BoxWithConstraints` 與頂欄**：
                        // 它們有自己的狀態（捲動、頂欄偏移），重建會一起被清掉。
                        key(notesGeneration) {
                        var notesEntrance by remember { mutableStateOf(true) }
                        LaunchedEffect(Unit) {
                            delay(APPEAR_WINDOW_MS)
                            notesEntrance = false
                        }
                        // 兩顆捲動狀態跟著 `key` 一起新建：重建後就是全新的清單，
                        // 從第一排開始，不會沿用舊位置，也不必再手動
                        // `requestScrollToItem(0)`（那支會與重建搶同一幀，見上）。
                        // 各自一顆的理由沒變：共用一顆會在交叉淡出時互相拉扯。
                        val masonryState = rememberLazyStaggeredGridState()
                        val listState = rememberLazyStaggeredGridState()
                        // `animateItem` 的 spec 是普通參數（非組合語境），而
                        // `AppMotion.*` 是 @Composable getter，所以先取成 val。
                        //
                        // 淡入淡出走主題的 effects spring（透明度 → `Float`）。
                        // 這裡一度改成照抄 Mochi `MochiLazyItemDefaults` 的
                        // `tween(220)`，想「更 Mochi」，但那讓筆記頁與書庫頁
                        // 出現行為差異，而書庫頁一直是正常的。兩頁用同一組 spec，
                        // 才不會讓「一頁正常、一頁不正常」變成規格不同造成的假象。
                        // `animateItem` 的 spec 是普通參數（非組合語境），而
                        // `AppMotion.*` 是 @Composable getter，所以先取成 val。
                        //
                        // 淡入淡出走主題的 effects spring（透明度 → `Float`）；
                        // 位移一律不演（見下面 `placementSpec = null` 的說明）。
                        // 排序的重播**不走這裡**，而是靠外層 `key(notesGeneration)`
                        // 把整塊內容重建——那是「重新進頁」的同一條路徑。
                        val itemFadeIn = AppMotion.defaultEffects<Float>()
                        val itemFadeOut = AppMotion.fastEffects<Float>()
                        AnimatedContent(
                            targetState = settings.noteLayout,
                            // 換排版不是換頁，所以不用位移：舊的一次淡出（fast），
                            // 新的一邊淡入一邊從 0.96 放大（default）。
                            // 只有 scale 沒有位移，819 個項目也不會整頁飛起來。
                            transitionSpec = {
                                (
                                    fadeIn(motionFloatDefault) +
                                        scaleIn(
                                            // 平板右窗格有 900dp 宽，0.96 一次缩掉 40dp，
                                            // 整块内容像被吸了一下；横向越宽，缩放要越克制。
                                            // 手机仍是原来的 0.96（这一条不改手机）。
                                            initialScale = if (expanded) 0.985f else 0.96f,
                                            animationSpec = motionFloatDefault
                                        )
                                    ).togetherWith(
                                    fadeOut(motionFloatFast) +
                                        scaleOut(
                                            targetScale = if (expanded) 0.985f else 0.96f,
                                            animationSpec = motionFloatFast
                                        )
                                )
                            },
                            label = "notes-layout"
                        ) { layout ->
                        // **網格要從「內容區上緣」開始，不能靠 `contentPadding.top` 讓位。**
                        //
                        // 這是十二輪才釘出來的關鍵：`LazyStaggeredGridMeasure` 第 1359 行
                        // 是 `minMainAxisOffset = -beforeContentPadding`——
                        // 也就是說 `contentPadding.top` **不是**裁切邊界，它只是把
                        // 第一個 item 往下推；整個繪製原點仍在 padding 之上。
                        // 所以卡片被 `LazyLayoutItemAnimator` 擺到
                        // `layoutMinOffset - accumulatedOffset`（內容區上緣再往上）時，
                        // 它會直接畫進頂欄那一帶，而 `clipToBounds()` 對網格尺寸
                        // 之外的東西才有效——**padding 區域內的照樣畫出來**。
                        //
                        // 解法：把頂欄留白改成**外層 padding**，網格自己貼齊內容區上緣，
                        // `contentPadding.top` 只留 16dp 的視覺呼吸。
                        LazyVerticalStaggeredGrid(
                            // 欄數由「排版 + 實際寬度」一起決定（見 noteGridColumns）：
                            // 瀑布流按 168dp 基準加欄，列表在寬螢幕上兩列並排。
                            columns = StaggeredGridCells.Fixed(noteGridColumns(layout, contentWidth)),
                            state = if (layout == NoteLayout.MASONRY) masonryState else listState,
                            // **裁切：實測確認的必要條件。**
                            //
                            // 用 MCP 的 `ui_dump` 量到：排序動畫播放期間，第一張卡的
                            // bounds 是 `[36,0][528,350]`——頂端 y = 0，
                            // 直接畫進頂欄（0~312）裡面。
                            // 這是 `LazyLayoutItemAnimator` 把「原本在視窗第一項之前」
                            // 的項目初始化到 `layoutMinOffset - accumulatedOffset`
                            // 的結果，**即使 `placementSpec = null` 也一樣**：
                            // 只要 `hasAnimations` 為 true（`fadeInSpec` 非 null 就算），
                            // 那段程式就會執行。
                            //
                            // 框架自己完全不裁切（`LazyStaggeredGrid.kt` 裡
                            // 找不到任何 clip），所以由呼叫端補。
                            //
                            // **只需要 `graphicsLayer { clip = true }`，不要搬 padding。**
                            // 曾經以為要「把留白移到外層 padding、否則裁不到」——
                            // 那是錯的：卡片被擺在 y=0（螢幕頂端），
                            // 而網格本身從 `contentTopInset`（312px）開始，
                            // 所以它本來就超出網格邊界，直接裁得到。
                            // 搬 padding 會讓整個版面結構跟著變、風險更大，
                            // 而這一頁的留白配置（`contentPadding.top`）已經實測正確。
                            //
                            // 這裡已經沒有 `sortScale` 了：排序改成重建整棵網格
                            // （見 `notesGeneration`），卡片只在自己的格子內長出來，
                            // 不會有任何東西被推到網格邊界之外。`clip` 仍留著，
                            // 它是「卡片動畫期間不得畫進頂欄」的最後一道保險。
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { clip = true },
                            contentPadding = PaddingValues(
                                start = Space.s150,
                                // 頂欄留白在這裡（與書庫頁同一條，且已實測：
                                // 第一排卡片頂端 360px、頂欄底邊 312px）。
                                top = contentTopInset + Space.s200,
                                end = Space.s150,
                                bottom = navigationBarBottom + 132.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(Space.s100),
                            verticalItemSpacing = Space.s100
                        ) {
                            // 一定要用 itemsIndexed（直接把項目傳進來），不要用 items(count)
                            // 再回頭 sortedNotes[index]：刪除時 animateItem 會讓消失的那張卡
                            // 多活幾幀，這期間只要它重組一次，舊 index 就已經超出縮短後的清單。
                            itemsIndexed(
                                items = sortedNotes,
                                key = { _, note -> note.id }
                            ) { index, note ->
                                // **不要再包一層 `key(note.id)`。**
                                // `itemsIndexed(key = …)` 已經用筆記 id 當 key，
                                // Compose 會據此復用 `Appear` 的 `remember` 狀態。
                                // 多包一層會多出一個組，`animateItem` 追蹤的是
                                // lazy item 的 key，兩層並存時它的對應關係容易錯位。
                                Appear(
                                    index = index,
                                    // 與書庫頁完全一致：只有「進頁 900ms」這一個條件。
                                    // 換排序時 `key(notesGeneration)` 會把這整塊重建、
                                    // 觀察窗重新計時，所以這裡不必再掛任何重播旗標。
                                    enabled = notesEntrance && index < APPEAR_ITEM_LIMIT,
                                    // **`placementSpec = null` 必須顯式寫出來。**
                                    //
                                    // 這是 20 輪排查的最終答案，也是先前一直沒修好的原因：
                                    // `animateItem()` 的 `placementSpec` **預設值不是 null**，
                                    // 而是 `spring(stiffness = Spring.StiffnessMediumLow)`
                                    // （`LazyStaggeredGridItemScope.kt:50`，官方文件亦同）。
                                    // 所以「省略這個參數」等於「用一條很軟、會過衝的彈簧演位移」，
                                    // 而不是「不演位移」。
                                    //
                                    // 位移一啟動就同時造成兩個症狀：
                                    // ① 途中兩張卡的矩形必然重疊 → 「上下黏成一塊」；
                                    // ② 被判定為「由上緣進場」的卡片
                                    //   （`previousIndex < previousFirstVisibleIndex`）
                                    //   會被 `initializeAnimation` 擺到
                                    //   `layoutMinOffset - accumulatedOffset`，也就是
                                    //   內容區上緣再往上——實測抓到 y = 0，直接畫進頂欄。
                                    //
                                    // 顯式傳 null 之後，`placementDelta` 恆為 Zero，
                                    // 佈局位置一步到位，卡片永遠照最終位置排。
                                    // 增刪的淡入淡出照留（那是透明度，不動位置）。
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = itemFadeIn,
                                        placementSpec = null,
                                        fadeOutSpec = itemFadeOut
                                    )
                                ) {
                                        NoteCard(
                                            note = note,
                                            selected = note.id in selectedIds,
                                            cardShape = settings.cardShape,
                                            showDetails = layout == NoteLayout.MASONRY,
                                            onClick = {
                                                if (selectedIds.isNotEmpty()) {
                                                    selectedIds = if (note.id in selectedIds) {
                                                        selectedIds - note.id
                                                    } else {
                                                        selectedIds + note.id
                                                    }
                                                } else {
                                                    // 「從卡片放大」的幾何交給 Mochi 的源元素導航：
                                                    // 卡片上掛了 noteSource(note.id)，宿主會自己算。
                                                    onNoteClick(note)
                                                }
                                            },
                                            onLongClick = { selectedIds = selectedIds + note.id }
                                        )
                                }
                            }
                        }
                        }
                        }
                        }
                }
                }

                // 頂欄：覆蓋在內容之上，隨捲動整塊（含背景）上移並淡出。
                // 頂欄同一時間淡出／滑入，和側欄交接。
                // 這裡在 Box 作用域裡，必須指名頂層版本，否則會撞上 RowScope 的擴充函式。
                androidx.compose.animation.AnimatedVisibility(
                    // 平板（expanded）平常沒有頂欄，但多選時一定要有：
                    // 否則長按選中之後沒有刪除入口，只能按返回取消。
                    visible = !expanded || selectedIds.isNotEmpty(),
                    // 淡入淡出吃 `Float`，上下滑動吃 `IntOffset`（位移軸）；
                    // 兩者混用是換庫後最常見的型別錯誤。
                    enter = fadeIn(motionFloatDefault) +
                            slideInVertically(animationSpec = motionOffsetDefault) { -it / 3 },
                    exit = fadeOut(motionFloatFast) +
                            slideOutVertically(animationSpec = motionOffsetFast) { -it / 3 }
                ) {
                AnimatedContent(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationY = topBarOffset
                            alpha = (1f + topBarOffset / topBarCollapseLimitPx).coerceIn(0f, 1f)
                        },
                    targetState = selectedIds.isNotEmpty(),
                    transitionSpec = {
                        (
                            slideInVertically(
                                animationSpec = motionOffsetSlow,
                                initialOffsetY = { -it / 3 }
                            ) + fadeIn(motionSlowEffects)
                            ).togetherWith(
                            slideOutVertically(
                                animationSpec = motionOffsetFast,
                                targetOffsetY = { -it / 3 }
                            ) + fadeOut(motionFastEffects)
                        )
                    },
                    label = "top-bar"
                ) { selecting ->
                    if (selecting) {
                        SelectionTopBar(
                            count = selectedIds.size,
                            onClose = { selectedIds = emptySet() },
                            onDelete = {
                                onDeleteNotes(selectedIds.toList())
                                selectedIds = emptySet()
                            },
                            // 側欄是 Row 的左半，這個頂欄本來就畫在「右邊那一塊」裡，
                            // 不必再為側欄內縮——舊版多墊了一次 80dp，平板多選時整條頂欄
                            // 會往右推、關閉鈕跟著跑到中間。
                        ) {
                            // 分享／匯出目前是筆記頁獨有的占位動作；書庫不傳這個插槽。
                            // 兩顆都走 TopBarTextButton：多選頂欄的小鈕與平常態那兩顆同尺寸、
                            // 同按壓倍率，切換時不會一邊大一邊小。
                            TopBarTextButton(onClick = {
                                scope.launch { snackbarHostState.showSnackbar(strings.share) }
                            }) {
                                MochiIonicon(
                                    name = AppIcons.Share,
                                    contentDescription = strings.share,
                                    modifier = Modifier.size(TopBarButtonIconSize)
                                )
                            }
                            TopBarTextButton(onClick = {
                                scope.launch { snackbarHostState.showSnackbar(strings.export) }
                            }) {
                                MochiIonicon(
                                    name = AppIcons.SaveAlt,
                                    contentDescription = strings.export,
                                    modifier = Modifier.size(TopBarButtonIconSize)
                                )
                            }
                        }
                    } else {
                        HomeTopBar(
                            avatarPath = avatarPath,
                            noteLayout = settings.noteLayout,
                            onToggleLayout = {
                                onSettingsChange { current ->
                                    current.copy(
                                        noteLayout = if (current.noteLayout == NoteLayout.MASONRY) {
                                            NoteLayout.LIST
                                        } else {
                                            NoteLayout.MASONRY
                                        }
                                    )
                                }
                            },
                            onOpenSort = { showSortSheet = true },
                            onOpenSearch = onOpenSearch,
                            onOpenProfile = onOpenProfile,
                            onMenu = onOpenDrawer
                        )
                    }
                }
                }

                // 遮罩比頂欄晚繪製，所以連頂欄一起壓暗；加號與選單再往上疊一層。
                if (fabScrimAlpha > 0.001f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = fabScrimAlpha }
                            .background(MochiTheme.colorScheme.scrim.copy(alpha = 0.32f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { fabMenuOpen = false }
                    )
                }

                // 新增入口（加號 + 兩列選單）。
                //
                // M3 的 `Scaffold(floatingActionButton = …)` 在換成 `AppScaffold` 時沒有對應槽位，
                // 所以改成畫在內容層的最上層：位置、大小、間距照原本的 FAB 槽。
                FabOverlay(
                    visible = fabVisible,
                    expanded = fabMenuOpen,
                    onToggle = { fabMenuOpen = !fabMenuOpen },
                    onImport = {
                        fabMenuOpen = false
                        importLauncher.launch(ImportFormat.pickerMimeTypes)
                    },
                    onNewNote = {
                        fabMenuOpen = false
                        showNewNoteDialog = true
                    }
                )
            }
        }
    }
}
}

@Composable
private fun HomeTopBar(
    avatarPath: String,
    noteLayout: NoteLayout,
    onToggleLayout: () -> Unit,
    onOpenSort: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenProfile: () -> Unit,
    onMenu: () -> Unit
) {
    val strings = LocalAppStrings.current
    AppSurface(color = MochiTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Space.s700),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左右按鈕：平常 40dp、按住放大回 48dp（見 TopBarCircleButton）。
                // 外框仍是 56dp 的正方形熱區，搜尋膠囊寬度不會隨手勢變動。
                Box(
                    modifier = Modifier.size(Space.s700),
                    contentAlignment = Alignment.Center
                ) {
                    // 和側欄按鈕同一種圓形遮罩，切到平板時不會覺得換了一套控制項；
                    // 差別只在這裡的兩顆是「靜止小、按住回到原本大小」。
                    TopBarCircleButton(
                        icon = AppIcons.Menu,
                        description = strings.menu,
                        onClick = onMenu
                    )
                }
                val searchInteraction = remember { MutableInteractionSource() }
                // 搜尋欄是膠囊形：`AppSurface` 的 shape 只裁底色，
                // 這裡直接把 `shape = CircleShape` 交給它，底色與內容才會是同一個圓。
                AppSurface(
                    shape = CircleShape,
                    color = MochiTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .weight(1f)
                        // 左右各讓 4dp：膠囊和兩側圓鈕之間留一道縫，
                        // 三顆圓形遮罩才不會黏成一整條。
                        .padding(horizontal = Space.s50)
                        .height(Space.s700)
                        // 膠囊形搜尋欄同樣改用自繪波紋，遮罩才會貼著圓角收邊。
                        .pressRipple(interactionSource = searchInteraction, shape = CircleShape)
                        .clickable(
                            interactionSource = searchInteraction,
                            indication = null,
                            onClick = onOpenSearch
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = Space.s250, end = Space.s100),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.searchNotes,
                            style = MochiTheme.textStyles.bodyLarge,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        // 兩顆按鈕之間留 16dp：視覺圓只有 32dp，但 M3 的最小觸控區是 48dp，
                        // 每顆各往外擴 8dp。間距只有 8dp 時兩個觸控區會重疊 8dp，
                        // 點在排版鈕右緣會打到排序鈕——就是「切換有時沒反應」的另一個來源。
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Space.s200),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircleIconButton(
                                icon = if (noteLayout == NoteLayout.MASONRY) {
                                    AppIcons.ViewList
                                } else {
                                    AppIcons.GridView
                                },
                                description = strings.toggleLayout,
                                onClick = onToggleLayout
                            )
                            CircleIconButton(
                                icon = AppIcons.Sort,
                                description = strings.sort,
                                onClick = onOpenSort
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier.size(Space.s700),
                    contentAlignment = Alignment.Center
                ) {
                    Avatar(
                        avatarPath = avatarPath,
                        // 與左側那顆圓鈕同一個尺寸：頂欄兩端才是一對，
                        // 不會一邊大一邊小（見 TopBarCircleButton：兩顆都是
                        // 48dp × 0.88，按住放大回 48dp）。
                        size = TopBarButtonSize,
                        touchSize = TopBarButtonSize,
                        pressScale = TopBarPressScale,
                        maxGrow = TopBarButtonMaxGrow,
                        contentDescription = strings.profileTitle,
                        onClick = onOpenProfile
                    )
                }
            }
            // 搜尋欄下方留白，讓頂欄下緣有呼吸空間。
            Spacer(modifier = Modifier.height(Space.s100))
        }
    }
}

@Composable
private fun WelcomeState(innerPadding: PaddingValues, onChooseFolder: () -> Unit) {
    val strings = LocalAppStrings.current
    Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.s200),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(Space.s400)
        ) {
            Box(
                modifier = Modifier
                    .size(Space.s900)
                    .background(
                        color = MochiTheme.colorScheme.primaryContainer,
                        // 這個九瓣「餅乾」形狀是 M3 Expressive 的 `MaterialShapes.Cookie9Sided`。
                        // Mochi 0.3.0 沒有對應的形狀集（只有圓角矩形與超橢圓），
                        // 換成任何一種都會改變這個 72dp 圖示底座的輪廓，所以這裡保留
                        // M3 的形狀單獨使用——它只是一個 `Shape`，不帶任何 Material 主題語義。
                        shape = MochiSuperellipse()
                    ),
                contentAlignment = Alignment.Center
            ) {
                MochiIonicon(
name = AppIcons.CreateNewFolder,
                    contentDescription = null,
                    modifier = Modifier.size(Space.s400),
                    tint = MochiTheme.colorScheme.onPrimaryContainer
)
            }
            Text(
                text = strings.welcomeTitle,
                style = MochiTheme.textStyles.headlineSmall,
                color = MochiTheme.colorScheme.onSurface
            )
            Text(
                text = strings.welcomeBody,
                style = MochiTheme.textStyles.bodyMedium,
                color = MochiTheme.colorScheme.onSurfaceVariant
            )
            MochiButton(onClick = onChooseFolder,style = MochiButtonStyle.Filled) {
                MochiIonicon(
name = AppIcons.CreateNewFolder,
                    contentDescription = null,
                    modifier = Modifier.size(Space.s250)
)
                Spacer(modifier = Modifier.width(Space.s100))
                Text(strings.chooseFolder)
            }
        }
    }
}

@Composable
private fun EmptyState(innerPadding: PaddingValues, title: String, hint: String) {
    Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.s100),
            modifier = Modifier.padding(Space.s400)
        ) {
            MochiIonicon(
name = AppIcons.BookmarkBorder,
                contentDescription = null,
                modifier = Modifier.size(Space.s800),
                tint = MochiTheme.colorScheme.onSurfaceVariant
)
            Text(
                text = title,
                style = MochiTheme.textStyles.bodyLarge,
                color = MochiTheme.colorScheme.onSurface
            )
            Text(
                text = hint,
                style = MochiTheme.textStyles.bodyMedium,
                color = MochiTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 取卡片摘要。
 *
 * 不能直接 `take(n)`：emoji 在 UTF-16 是代理對，剛好切在中間就會留下半個字，
 * 畫出來是一個方塊。這裡退到安全的邊界，順便把收尾的組合字／變體選擇符一起收掉。
 */
private fun summaryOf(text: String, limit: Int): String {
    if (text.length <= limit) return text
    var end = limit.coerceAtLeast(0)
    if (end > 0 && Character.isHighSurrogate(text[end - 1])) end--
    while (end > 0) {
        val last = text[end - 1]
        val isModifier = last == '\u200D' || last == '\uFE0F' || last == '\uFE0E' ||
                Character.getType(last) == Character.NON_SPACING_MARK.toInt()
        if (!isModifier) break
        end--
        if (end > 0 && Character.isHighSurrogate(text[end - 1])) end--
    }
    return text.substring(0, end)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteCard(
    note: NoteModel,
    selected: Boolean,
    cardShape: CardShape,
    showDetails: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val dateFormat = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()) }
    val interactionSource = remember { MutableInteractionSource() }
    // 卡片不描邊：選中與否改由容器色表達。細邊在這套配色裡幾乎看不見，
    // 卻讓整頁多出一圈噪點；色塊分層已經足夠說明「這張被選中」。
    // 顏色過場要 `AnimationSpec<Color>`，所以 AppMotion 的型別參數明寫 `Color`。
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MochiTheme.colorScheme.secondaryContainer
        } else {
            MochiTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = AppMotion.defaultEffects<Color>(),
        label = "card-container"
    )

    // M3 的 `Card(color = …, shape = …)` 換成 `AppSurface(shape = …, color = …)`。
    //
    // 為什麼不用 `MochiListCard`：那個是「分組列卡片」（自帶列高、分隔線、最小高度），
    // 用在本頁的瀑布流磁貼上會把每張卡撐高、內距也變，等於改版面。
    // 而 M3 `Card` 的預設 `tonalElevation` / `shadowElevation` 都是 0，
    // 它實際只做「填底色 + 依 shape 裁切 + 傳 contentColor」——正是 `AppSurface` 的語義。
    //
    // **這裡只留一個形狀來源。** 舊寫法是 `AppSurface(color = …)` + 呼叫端的
    // `.clip(shape)`：`AppSurface` 自己的 `clip(shape)` 再加上外面那一層，
    // 同一個形狀被裁了兩次、又多出一張離屏圖層，按壓時遮罩的邊和卡片圓角差一層
    // ——就是回報的「長按遮罩與卡片形狀不一致」。現在 shape 只交給 `AppSurface`，
    // `pressRipple` 讀的是**同一個物件**，兩者的輪廓因此必然相同。
    //
    // 圓角走 `MochiRoundedRectangle`（G2 連續曲率），與 `AppShapes`、面板、對話框一致；
    // 四檔半徑仍來自使用者的 `CardShape` 設定，預設值沒有變。
    val shape = MochiRoundedRectangle(cardShape.radiusDp.dp)
    AppSurface(
        shape = shape,
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            // 登記成 Mochi 的源元素：打開編輯器時，MochiNavHost 會拿這張卡**活的**
            // LayoutCoordinates 與 GraphicsLayer 去插值，所以卡片滾到哪就跟到哪，
            // 不會像「量一次矩形快照」那樣只有第一次對得上。
            .noteSource(key = note.id, cornerRadius = cardShape.radiusDp.dp)
            // 官方 ripple 由原生 RippleDrawable 繪製，外層 clip 裁不到它，
            // 按住時四角會冒出方形遮罩；改用自繪且依 shape 裁切的波紋。
            // `animateScale` 交給 pressRipple：卡片的面積大，0.94 的回縮本身就看得出來，
            // 不需要 `pressScale` 再補一層（那就是兩套彈簧）。
            .pressRipple(
                interactionSource = interactionSource,
                shape = shape,
                pressedAlpha = CARD_RIPPLE_ALPHA,
                pressedScale = CARD_PRESSED_SCALE,
                minPressHoldMs = MIN_PRESS_HOLD_MS
            )
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Column(
            modifier = Modifier.padding(Space.s200),
            verticalArrangement = Arrangement.spacedBy(Space.s100)
        ) {
            val sourceFormat = ImportFormat.fromId(note.sourceFormat)
            // 筆記本標籤留在最上面一行；格式徽章已經改成標題行內的元素，
            // 標題換行時它自然落在最後一行的尾端（見 NoteTitle）。
            if (showDetails && note.notebookTag.isNotBlank()) {
                Text(
                    text = note.notebookTag,
                    style = MochiTheme.textStyles.labelMedium,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            NoteTitle(
                title = note.title.ifEmpty { strings.untitled },
                format = sourceFormat,
                // 瀑布流卡片窄，標題多留一行，行內徽章才不會因為截斷被擠掉；
                // 列表模式整列很寬，兩行已經足夠。
                maxLines = if (showDetails) 3 else 2
            )
            // 列表模式原本只剩標題，一列看過去很空；補一行摘要（含時間），
            // 和瀑布流共用同一組字級與顏色，只是行數少一點。
            if (note.content.isNotEmpty()) {
                Text(
                    text = summaryOf(note.content.trimStart(), if (showDetails) 80 else 120),
                    style = MochiTheme.textStyles.bodySmall,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (showDetails) 3 else 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = dateFormat.format(Date(note.lastModified)),
                style = MochiTheme.textStyles.labelSmall,
                color = MochiTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 標題裡的行內徽章代號；同一段文字只會有一個。 */
private const val FORMAT_BADGE_KEY = "format-badge"

/** 行內徽章的佔位尺寸。用 sp 定義，字級放大時跟著放大，不會把標籤裁掉。 */
private val BADGE_WIDTH = 60.sp
private val BADGE_HEIGHT = 22.sp

/**
 * 標題 + 行內格式徽章。
 *
 * 徽章不是另起一列，而是 `AnnotatedString` 的行內內容：標題只有一行時它跟在字尾，
 * 換行時它就跟著最後一行，符合「貼在標題最後一行最右側」的要求——用 Row 排的話
 * 徽章會佔掉每一行的寬度，168dp 的瀑布流卡片上標題會被擠成三行。
 *
 * 佔位用 sp 定義，所以 200% 字級時徽章與標題一起放大，不會出現「小徽章配大字」。
 */
@Composable
private fun NoteTitle(title: String, format: ImportFormat?, maxLines: Int) {
    val text = remember(title, format) {
        buildAnnotatedString {
            append(title)
            if (format != null) {
                // 不換行空格：徽章不要和最後一個字被拆到不同行。
                append('\u00A0')
                appendInlineContent(FORMAT_BADGE_KEY, format.shortLabel)
            }
        }
    }
    // 行內內容對照表只在格式變了才重建：每次重組都配一份新 map 會讓 Text 重排。
    val inlineContent = remember(format) {
        if (format == null) {
            emptyMap()
        } else {
            mapOf(
                FORMAT_BADGE_KEY to InlineTextContent(
                    Placeholder(
                        width = BADGE_WIDTH,
                        height = BADGE_HEIGHT,
                        placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                    )
                ) {
                    FormatBadge(format)
                }
            )
        }
    }
    // 這裡必須用 foundation 的 `BasicText`，不能用 Mochi 的 `Text`。
    //
    // 徽章是 `AnnotatedString` 的行內內容，而 Mochi 的 `Text` 只收 `String`
    // （沒有 `inlineContent`）。若改成「標題 + 徽章」用 Row 排，徽章就會佔掉
    // 每一行的可用寬度，168dp 的瀑布流卡片上標題會被擠成三行——那是版面變了。
    // `BasicText` 的 AnnotatedString 版本支援 `inlineContent`，字級／顏色仍取自 Mochi token。
    BasicText(
        text = text,
        style = MochiTheme.textStyles.titleLarge.copy(color = MochiTheme.colorScheme.onSurface),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        inlineContent = inlineContent
    )
}

/**
 * 來源格式徽章。
 *
 * 用 MD3 的成對色票（容器色＋前景色），每個格式一組，深色模式與 Monet 取色都成立；
 * 同時帶圖示與短標籤，不靠顏色單獨傳達資訊（色弱也分得出來）。
 */
@Composable
private fun FormatBadge(format: ImportFormat, modifier: Modifier = Modifier) {
    val scheme = MochiTheme.colorScheme
    val (container, content) = when (format) {
        ImportFormat.DOCX -> scheme.primaryContainer to scheme.onPrimaryContainer
        ImportFormat.PDF -> scheme.errorContainer to scheme.onErrorContainer
        ImportFormat.MARKDOWN -> scheme.secondaryContainer to scheme.onSecondaryContainer
        ImportFormat.TEXT -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
        ImportFormat.EPUB, ImportFormat.MOBI, ImportFormat.AZW3 ->
            scheme.tertiaryContainer to scheme.onTertiaryContainer
        ImportFormat.HTML -> scheme.primaryContainer to scheme.onPrimaryContainer
    }
    AppSurface(modifier = modifier,color = container,contentColor = content) {
        // 行內內容給的是固定佔位，填滿它、置中排列，每個格式的膠囊寬度才會一致。
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = Space.s75),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            MochiIonicon(
                name = format.icon,
                contentDescription = null,
                modifier = Modifier.size(Space.s150)
            )
            Text(text = format.shortLabel, style = MochiTheme.textStyles.labelSmall)
        }
    }
}

/**
 * 每種格式的代表圖示；搭配短標籤一起看，不只是靠顏色分辨。
 *
 * 型別是 `String`（`AppIcons` 的名字）而不是 `ImageVector`：Mochi 的圖示在執行期
 * 由名字解析成 `ImageVector`，編譯期拿不到常數。
 */
private val ImportFormat.icon: String
    get() = when (this) {
        ImportFormat.DOCX -> AppIcons.Description
        ImportFormat.PDF -> AppIcons.PictureAsPdf
        ImportFormat.MARKDOWN -> AppIcons.Code
        ImportFormat.TEXT -> AppIcons.Notes
        ImportFormat.EPUB, ImportFormat.MOBI, ImportFormat.AZW3 -> AppIcons.MenuBook
        ImportFormat.HTML -> AppIcons.Html
    }

@Composable
private fun NotebookCard(
    name: String,
    count: Int,
    lastModified: Long,
    cardShape: CardShape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val dateFormat = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()) }
    val interactionSource = remember { MutableInteractionSource() }

    val shape = MochiRoundedRectangle(cardShape.radiusDp.dp)
    // 同 NoteCard：shape 只交給 AppSurface，波紋與底色讀同一個形狀物件，
    // 不再於呼叫端補 `.clip()`（雙重裁切會讓遮罩邊與圓角差一層）。
    AppSurface(
        // 與「全部筆記」的 NoteCard 用同一個容器色（surfaceContainerLow）：
        // 兩頁是同一個層級的內容，卡片底色不一樣會像是不同元件。
        color = MochiTheme.colorScheme.surfaceContainerLow,
        shape = shape,
        modifier = modifier
            .fillMaxWidth()
            // 單次點擊即開啟，不需要 combinedClickable 的長按判定延遲。
            .pressRipple(
                interactionSource = interactionSource,
                shape = shape,
                pressedAlpha = CARD_RIPPLE_ALPHA,
                pressedScale = CARD_PRESSED_SCALE,
                minPressHoldMs = MIN_PRESS_HOLD_MS
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Column(
            modifier = Modifier.padding(Space.s200),
            verticalArrangement = Arrangement.spacedBy(Space.s100)
        ) {
            MochiIonicon(
                name = AppIcons.Folder,
                contentDescription = null,
                modifier = Modifier.size(Space.s250),
                tint = MochiTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = name,
                style = MochiTheme.textStyles.titleLarge,
                color = MochiTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = strings.notesCount(count),
                style = MochiTheme.textStyles.bodySmall,
                color = MochiTheme.colorScheme.onSurfaceVariant
            )
            if (lastModified > 0L) {
                Text(
                    text = dateFormat.format(Date(lastModified)),
                    style = MochiTheme.textStyles.labelSmall,
                    color = MochiTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun NewNoteDialog(
    existingTags: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (title: String, tag: String) -> Unit,
    /** 目前正在看的筆記本；新筆記預設放這裡。null 表示「全部筆記」。 */
    initialTag: String? = null
) {
    val strings = LocalAppStrings.current
    var title by remember { mutableStateOf("") }
    // 把「目前這一本」排在最前面：清單可能因為刪除而少掉它，但它仍是最好的預設值。
    val tags = remember(existingTags, initialTag) {
        buildList {
            if (!initialTag.isNullOrBlank()) add(initialTag)
            existingTags.forEach { tag -> if (tag !in this) add(tag) }
        }
    }
    var selectedTag by remember {
        mutableStateOf(
            tags.firstOrNull() ?: strings.defaultNotebook
        )
    }
    var showTagInput by remember { mutableStateOf(false) }
    var customTag by remember { mutableStateOf("") }

    AppAlertDialog(onDismissRequest = onDismiss,confirmButton = {
            MochiButton(onClick = {
                    val finalTag =
                        if (showTagInput && customTag.isNotBlank()) customTag else selectedTag
                    onConfirm(title.ifBlank { strings.untitled }, finalTag)
                },style = MochiButtonStyle.Text) { Text(strings.create) }
        },dismissButton = { MochiButton(onClick = onDismiss,style = MochiButtonStyle.Text) { Text(strings.cancel) } },title = { Text(strings.newNote, style = MochiTheme.textStyles.headlineSmall) },text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Space.s150)
            ) {
                MochiTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = strings.noteTitle,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Text(
                    text = strings.notebookCategory,
                    style = MochiTheme.textStyles.labelLarge,
                    color = MochiTheme.colorScheme.onSurfaceVariant
                )
                // 沒有任何既有筆記本時（例如剛把筆記刪光）不要放一個空的選項列：
                // 空分段控制器量出來是 0 高，對話框會只剩標題與輸入框。
                if (tags.isNotEmpty()) {
                    // 最多三個既有筆記本，走 Mochi 的分段控制器（一條軌道 + 滑動選中塊）。
                    val shownTags = tags.take(3)
                    // 「新增筆記本」展開時沒有任何一格是選中的。分段控制器的索引
                    // 必須落在 0..n-1（它內部用這個索引算選中塊的位置），
                    // 所以這時夾回 0，但視覺上不要再回寫 selectedTag。
                    AppSegmented(
                        options = shownTags,
                        selectedIndex = shownTags.indexOf(selectedTag)
                            .takeIf { it >= 0 && !showTagInput } ?: 0,
                        onSelect = { index ->
                            selectedTag = shownTags[index]
                            showTagInput = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (showTagInput) {
                    // MochiTextField 沒有 label 槽位，用 placeholder 承接原本的 label：
                    // 兩者都畫在框內、空值時同一位置，靜止狀態看起來一樣。
                    MochiTextField(
                        value = customTag,
                        onValueChange = { customTag = it },
                        placeholder = strings.newCategoryName,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                } else {
                    MochiButton(onClick = { showTagInput = true },style = MochiButtonStyle.Text) {
                        Text(strings.newCategory)
                    }
                }
            }
        })
}

/**
 * 首頁的新增入口：右下的加號，加上往上展開的兩列選單。
 *
 * 為什麼自己畫而不是用 M3 的 `Scaffold(floatingActionButton = …)`：
 * Mochi 的 `AppScaffold` 沒有 FAB 槽位。這裡改畫在內容層的最上層，
 * 幾何照抄原本的 FAB——右緣 16dp、底部 16dp、`fabSize` 的圓角方塊、
 * `primaryContainer` / `onPrimaryContainer`，連按壓時的圓角變化（`fabCorner`）
 * 與加號旋轉 45 度變成叉（`fabIconRotation`）都沿用同一組動畫值，
 * 所以看起來與換庫前一模一樣。
 *
 * 選單與加號包在同一個 `Column`：兩者間距、右緣對齊都只由這一個容器決定，
 * 不會再出現「選單壓到加號」或各自算一次 inset 的錯位。
 */
@Composable
private fun FabOverlay(
    visible: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onImport: () -> Unit,
    onNewNote: () -> Unit
) {
    val strings = LocalAppStrings.current
    val fabSize = Space.s700 * 1.5f
    val fabIconRotation by animateFloatAsState(
        targetValue = if (expanded) 45f else 0f,
        animationSpec = AppMotion.defaultSpatial<Float>(),
        label = "fab-icon"
    )
    val fabCorner by animateDpAsState(
        targetValue = if (expanded) fabSize / 2 else 20.dp,
        // `animateDpAsState` 要的是 `AnimationSpec<Dp>`；AppMotion 的 token 靜態型別是
        // `FiniteAnimationSpec<Float>`，所以型別參數必須明寫成 `Dp`。
        animationSpec = AppMotion.defaultSpatial<Dp>(),
        label = "fab-corner"
    )
    // 動效 token 在組合期先取成 val：AnimatedVisibility 的 enter/exit 是一般參數。
    val fabEffects = AppMotion.defaultEffects<Float>()
    val fabEffectsFast = AppMotion.fastEffects<Float>()

    // 消失／回來走**橫向移出螢幕**，與書庫頁**逐項相同**：
    //
    //   enter = fadeIn(defaultEffects) + slideInHorizontally(defaultSpatial) { it }
    //   exit  = fadeOut(fastEffects)    + slideOutHorizontally(fastSpatial) { it }
    //
    // 這裡刻意**不再疊 `scaleIn` / `scaleOut`**。之前筆記頁多了縮放，書庫頁沒有，
    // 兩頁切換時同一顆加號的入場手感不一樣；而且縮放要為整層建離屏圖層，
    // 這顆按鈕又正好在瀑布流最上層，每次出現都多一次光柵化。
    // 位移軸要 `IntOffset`，透明度要 `Float`——型別寫錯是換庫後最常見的編譯錯誤。
    val fabSlideX = AppMotion.defaultSpatial<IntOffset>()
    val fabSlideXFast = AppMotion.fastSpatial<IntOffset>()

    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.fillMaxSize(),
        enter = fadeIn(fabEffects) +
            slideInHorizontally(animationSpec = fabSlideX) { it },
        exit = fadeOut(fabEffectsFast) +
            slideOutHorizontally(animationSpec = fabSlideXFast) { it }
    ) {
        // 用 `Box` 對齊右下角，不要用 `Column(fillMaxSize, Arrangement.Bottom)`：
        // 後者會讓裡面那個 `Column` 先吃滿剩餘高度，FAB 就被推到中間去。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentAlignment = Alignment.BottomEnd
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(Space.s100),
                modifier = Modifier.padding(end = Space.s200, bottom = Space.s200)
            ) {
                // 每一列自己管展開／收起：離加號最近的先出，收起時也由它先收，
                // 整疊像被吸回加號裡。
                Column(horizontalAlignment = Alignment.End) {
                    val entries = listOf(
                        FabMenuEntry(AppIcons.FileOpen, strings.importDocument) { onImport() },
                        FabMenuEntry(AppIcons.Edit, strings.newNote) { onNewNote() }
                    )
                    entries.forEachIndexed { index, entry ->
                        FabMenuRow(
                            entry = entry,
                            // 0 是最靠近加號的那一列；延遲以它為基準。
                            order = entries.lastIndex - index,
                            total = entries.size,
                            expanded = expanded
                        )
                    }
                }
                // 加號本體：`MochiGlassSurface` 會吃主題材質，這裡要的是實心色塊，
                // 所以底色仍自己畫（`primaryContainer`），但**形狀與按壓回饋走 Mochi**：
                //
                // 外框是自繪的，`clickable(indication = null)` 本身不會產生任何視覺回饋——
                // 少了 `pressRipple`，「新增」這顆整個 App 最主要的按鈕按下去畫面一片死。
                // 形狀交給 `MochiRoundedRectangle(fabCorner)`，與底色、波紋裁切共用同一個物件，
                // 展開／收合時圓角從 20dp 變成膠囊，遮罩也跟著同一個形狀走，不會冒出方角。
                val fabInteraction = remember { MutableInteractionSource() }
                val fabShape = MochiRoundedRectangle(fabCorner)
                Box(
                    modifier = Modifier
                        .size(fabSize)
                        .pressScale(interactionSource = fabInteraction, pressedScale = 0.94f)
                        .pressRipple(
                            interactionSource = fabInteraction,
                            shape = fabShape,
                            pressedAlpha = 0.12f,
                            animateScale = false,
                        )
                        .background(
                            color = MochiTheme.colorScheme.primaryContainer,
                            shape = fabShape
                        )
                        .clickable(
                            interactionSource = fabInteraction,
                            indication = null,
                            onClick = onToggle
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    MochiIonicon(
                        name = AppIcons.Add,
                        contentDescription = strings.newNote,
                        tint = MochiTheme.colorScheme.onPrimaryContainer,
                        // 轉 45 度就變成叉：同一個圖示交代「再點一次收起」。
                        modifier = Modifier
                            .size(Space.s400)
                            .rotate(fabIconRotation)
                    )
                }
            }
        }
    }
}
