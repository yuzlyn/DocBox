package com.yuzlyn.mdeditor.ui.library

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.navigation.MochiCompactTitleScaffold
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.MochiToastState
import ui.feice.mochi.basic.rememberMochiToastState
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.AppSurfaceFill
import com.yuzlyn.mdeditor.ui.theme.contentColorFor
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.MochiButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.book.BookFormat
import com.yuzlyn.mdeditor.data.book.BookLibrary
import com.yuzlyn.mdeditor.data.book.BookOpener
import com.yuzlyn.mdeditor.data.book.BookShare
import com.yuzlyn.mdeditor.data.book.ShelfBook
import com.yuzlyn.mdeditor.data.book.ShelfFolder
import com.yuzlyn.mdeditor.data.settings.CardShape
import com.yuzlyn.mdeditor.data.settings.NoteLayout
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
import com.yuzlyn.mdeditor.ui.component.TopBarButtonIconSize
import com.yuzlyn.mdeditor.ui.component.TopBarButtonMaxGrow
import com.yuzlyn.mdeditor.ui.component.TopBarButtonSize
import com.yuzlyn.mdeditor.ui.component.TopBarCircleButton
import com.yuzlyn.mdeditor.ui.component.TopBarPressScale
import com.yuzlyn.mdeditor.ui.component.TopBarTextButton
import com.yuzlyn.mdeditor.ui.component.useExpandedSideBar
import com.yuzlyn.mdeditor.ui.component.noteGridColumns
import com.yuzlyn.mdeditor.ui.component.noteSource
import com.yuzlyn.mdeditor.ui.component.pressRipple
import com.yuzlyn.mdeditor.ui.component.pressScale
import ui.feice.mochi.shape.MochiRoundedRectangle
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.i18n.bookMessage
import com.yuzlyn.mdeditor.ui.screen.Avatar
import com.yuzlyn.mdeditor.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import com.yuzlyn.mdeditor.ui.theme.AppAlertDialog
import com.yuzlyn.mdeditor.ui.theme.AppSheetBody
import com.yuzlyn.mdeditor.ui.theme.AppShapes
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import com.yuzlyn.mdeditor.ui.theme.AppScaffold
import com.yuzlyn.mdeditor.ui.theme.rememberAppSnackbarHostState

/** 書庫的排序方式；只存在這一頁，不進設定（書庫不需要像筆記那樣長期記住偏好）。 */
private enum class BookSort { RECENT, TITLE, ADDED }

/**
 * 書庫主頁：匯入過的電子書都在這裡。
 *
 * 版面與「全部筆記」是同一套：左邊菜單、中間搜尋膠囊（右端是排版與排序）、
 * 右邊頭像、內容是瀑布流、右下角加號展開「匯入書籍 / 新增資料夾」。
 * 兩頁平級，抽屜裡互相切換。
 *
 * 資料夾是**長期登記**的：只記 SAF 樹 Uri 並取持久授權，每次進頁面統一重新掃描，
 * 使用者往資料夾裡丟新書就會自動出現——不必再一本本匯入。
 *
 * 因為書都是這樣自動收進來的，這一頁**只有一種視圖**：全部圖書排在一起。
 * 資料夾不是瀏覽層級（那會讓同一批書出現兩次入口），只是「收書的來源」；
 * 要登記或移除資料夾，走抽屜裡的「資料夾」。
 */
// 頂欄是浮在內容上的，垂直偏移還是動畫值；Scaffold 給的 innerPadding 是靜態快照，
// 用了反而在頂欄收合時留下一條空白。內容改自己算 topInset，所以這裡刻意不用它。
@Suppress("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun LibraryScreen(
    avatarPath: String,
    layout: NoteLayout,
    cardShape: CardShape,
    /**
     * 搜尋條件由呼叫端持有。
     *
     * 平板橫屏時側欄站在這一頁之外（MainActivity 那一層），搜尋框長在那條側欄上，
     * 所以關鍵字不能只活在這一頁裡——由上面傳值下來、再由側欄寫回去。
     */
    query: String,
    onQueryChange: (String) -> Unit,
    /** 側欄的「排序」只送請求：面板本身留在這一頁（它的排序狀態是這一頁自己的）。 */
    sortRequest: Boolean = false,
    onSortRequestHandled: () -> Unit = {},
    /** 「資料夾」面板開著沒有。由抽屜那一列控制，所以狀態放在主頁之上。 */
    showFolderPanel: Boolean,
    onDismissFolderPanel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onToggleLayout: () -> Unit,
    onOpenProfile: () -> Unit,
    /**
     * 打开一本书。
     *
     * @param sourceKey 被点的那张卡的 `noteSource` 键。有了它，`MochiNavHost`
     *   才能把「这张卡」与「打开的这一页」配对，做出从卡片放大／缩回的形变。
     *   `null` 表示没有卡片起点（例如从别处直接打开），退回普通推入。
     */
    onOpenBook: (uri: String, displayName: String, sourceKey: String?) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val library = remember { BookLibrary(context) }
    val motion = MochiTheme.motionScheme

    // 與「全部筆記」同一個判斷：平板橫屏才展開側欄，豎屏收回頂欄形態。
    val expanded = useExpandedSideBar()

    var books by remember { mutableStateOf<List<ShelfBook>>(emptyList()) }
    var folders by remember { mutableStateOf<List<ShelfFolder>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf(BookSort.RECENT) }
    // **換排序時讓卡片重播一次「進頁」的進場動畫（與筆記頁同一套）。**
    //
    // 這個世代計數器就是 `Appear` 的 `replayKey`：+1 之後每一張卡都收到新 key，
    // 各自從頭播一遍進場。**不動網格、不動版面**，所以捲動位置與 item key 的
    // 復用都照舊。
    //
    // 為什麼是遞增的 Int 而不是直接拿 `sort` 當 key：排序是三選一，同一個值
    // 會被再選一次（A→B→A）。用值當 key 時第二次選 A 與上一次的 A 相等，
    // `LaunchedEffect` 不會重跑，畫面就沒反應。
    var sortGeneration by remember { mutableIntStateOf(0) }
    var pendingFolderRemoval by remember { mutableStateOf<ShelfFolder?>(null) }
    var fabMenuOpen by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    // 側欄送來的「開排序」請求：轉成這一頁自己的面板狀態再回報已處理。
    LaunchedEffect(sortRequest) {
        if (sortRequest) {
            showSortSheet = true
            onSortRequestHandled()
        }
    }
    var message by remember { mutableStateOf<String?>(null) }
    // 多選狀態與筆記頁同一套：長按進入、點卡片切換、返回取消。
    // 書目本身以 id 為 key，跨排序／搜尋都認得同一本。
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val snackbarHostState = rememberAppSnackbarHostState()

    fun reload() {
        books = library.books()
        folders = library.folders()
    }

    /**
     * 刪掉多選的書。
     *
     * 檔案刪除切到 IO：一次選十本時，主執行緒逐個刪檔會讓清單在動畫開始前先卡住。
     * 刪完才 `reload()`，`animateItem` 的淡出因此接在資料變更後，和筆記頁一致。
     */
    fun deleteSelectedBooks() {
        val targets = books.filter { it.id in selectedIds }
        if (targets.isEmpty()) {
            selectedIds = emptySet()
            return
        }
        scope.launch {
            busy = true
            withContext(Dispatchers.IO) { targets.forEach { library.remove(it) } }
            reload()
            selectedIds = emptySet()
            busy = false
        }
    }

    /**
     * 直接把選中的書（原檔）交給系統分享面板。
     *
     * 走 FileProvider 授權書庫目錄裡的檔案，不轉檔、不複製：使用者要的是原本那本書，
     * 收件人拿到的檔案也該與書庫裡的一模一樣。多選時一次送出多個 Uri。
     */
    fun shareSelectedBooks() {
        val targets = books.filter { it.id in selectedIds }
        if (targets.isEmpty()) {
            selectedIds = emptySet()
            return
        }
        // 檔案被外部清掉時 FileProvider 仍會給 Uri，但接收端一定打不開；先濾掉再送。
        val files = targets.map { library.fileOf(it) }.filter { it.isFile }
        if (files.isEmpty()) {
            message = strings.msgShareFailed("missing file")
            return
        }
        runCatching {
            val intent = BookShare.intent(context, files).apply {
                // 主旨用書名：少數只顯示標題的收件端（郵件、待辦）才看得出寄了什麼。
                putExtra(Intent.EXTRA_SUBJECT, targets.joinToString(", ") { it.title })
            }
            context.startActivity(Intent.createChooser(intent, strings.share))
        }.onFailure { error ->
            message = if (error is ActivityNotFoundException) {
                strings.msgNoShareTarget
            } else {
                strings.msgShareFailed(error.message ?: error.javaClass.simpleName)
            }
        }
    }

    /**
     * 進頁面時讀一次書目。
     *
     * **不掃外部資料夾**：雲端硬碟列一次要幾百毫秒，每次進書庫都做一遍划不來，
     * 而且書目本來就已經存著，結果不會變。掃描改成設定頁裡的手動動作
     * （設定 → 書庫 → 掃描資料夾）。這裡只補本機目錄裡新丟進來的檔案——
     * 列一次 `filesDir/books` 是毫秒級的事，不做的話「丟進去卻看不到」更難解釋。
     */
    suspend fun sync() {
        busy = true
        val added = runCatching { library.refreshLocal() }.getOrDefault(0)
        reload()
        busy = false
        if (added > 0) message = strings.librarySyncAdded(added)
    }

    LaunchedEffect(Unit) { sync() }

    // **WebView 預熱：改成「進書庫後閒置才做」，而且不再擋畫面。**
    //
    // 背景：第一次 `WebView(ctx)` 要在 UI 執行緒上把 Chromium 載起來、
    // 初始化 V8、建立渲染管線，實測要 400–600ms。這筆錢早晚要付一次，
    // 預熱能讓「點開書」少付它。
    //
    // 但上一版把它放在 `LaunchedEffect(Unit)` 一進來就跑，結果是
    // **進書庫的那一幀**吃掉這 500ms：實測 `Choreographer: Skipped 34 frames`、
    // `90th percentile 97ms / 99th 550ms`。使用者說「剛打開會卡、過一會才好」，
    // 正是這一段。
    //
    // 現在改成三個條件都滿足才做：
    //  1. **等書庫自己畫完**（`withFrameNanos` 等到真的有一帧上屏），
    //     而不是固定 `delay(120)`——後者在低端機或首次組合時根本不夠；
    //  2. 再**多等一小段**，避開進場動畫與列表圖片解碼的高峰；
    //  3. 只在這一頁還活著時做（`LaunchedEffect` 被取消就自然不執行）。
    //
    // 也就是把這 500ms 從「使用者正在看的畫面」挪到「畫面已經靜止」之後。
    // 失敗一律吞掉——預熱只是加速，不能讓它影響書庫本身。
    LaunchedEffect(Unit) {
        // 等第一帧真的上屏。
        androidx.compose.runtime.withFrameNanos { }
        // 讓進場動畫與縮圖解碼先過去。
        kotlinx.coroutines.delay(600L)
        withContext(Dispatchers.Main) {
            runCatching {
                val probe = android.webkit.WebView(context)
                // 不載入任何東西，只要行程內的 Chromium 被拉起來。
                // `destroy()` 之後它仍然活著，下一次 `WebView()` 就快得多。
                probe.destroy()
            }
        }
    }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            message = null
        }
    }

    val pickFile = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val entry = runCatching {
                library.import(
                    uri = uri,
                    displayName = BookOpener.queryDisplayName(context, uri),
                    fallbackName = strings.libraryUntitledBook
                )
            }.getOrElse {
                message = it.bookMessage(strings, strings.libraryImportFailed)
                null
            }
            reload()
            busy = false
            // 刚导入的书没有卡片可点，所以没有源元素起点，明写 null。
            if (entry != null) onOpenBook(library.uriOf(entry).toString(), entry.displayName, null)
        }
    }

    val pickFolder = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            runCatching { library.addFolder(uri, strings.libraryFolderFallback) }
                .onSuccess { folder ->
                    reload()
                    message = strings.libraryFolderBooks(library.booksIn(folder.id).size)
                }
                .onFailure { message = it.bookMessage(strings, strings.libraryImportFailed) }
            busy = false
        }
    }

    BackHandler(enabled = fabMenuOpen) { fabMenuOpen = false }
    BackHandler(enabled = selectedIds.isNotEmpty()) { selectedIds = emptySet() }

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // 手機有頂欄（statusBar + 48dp 圓鈕 + 下方留白）；
    // 平板沒有頂欄，內容只要讓開狀態列就好，多留的那一段就是省下來的空間。
    val topInset = if (expanded) statusBarHeight else statusBarHeight + Space.s700 + Space.s100
    val navigationBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val fabSize = Space.s700 * 1.5f
    val fabIconRotation by animateFloatAsState(
        targetValue = if (fabMenuOpen) 45f else 0f,
        animationSpec = AppMotion.defaultSpatial<Float>(),
        label = "lib-fab-icon"
    )
    val fabCorner by animateDpAsState(
        targetValue = if (fabMenuOpen) fabSize / 2 else 20.dp,
        // 這裡的量是 Dp，型別要跟著目標值走，所以指定 <Dp>。
        animationSpec = AppMotion.defaultSpatial<androidx.compose.ui.unit.Dp>(),
        label = "lib-fab-corner"
    )
    val fabScrim by animateFloatAsState(
        targetValue = if (fabMenuOpen) 1f else 0f,
        // 透明度走 effects spring（不是 spatial），與改版前同一條 token。
        animationSpec = AppMotion.defaultEffects<Float>(),
        label = "lib-fab-scrim"
    )

    // 搜尋 + 排序一次算完：這頁的書不會多到需要分頁。
    val visibleBooks = remember(books, query, sort) {
        val keyword = query.trim()
        books.asSequence()
            .filter {
                keyword.isEmpty() || it.title.contains(keyword, ignoreCase = true) ||
                        it.displayName.contains(keyword, ignoreCase = true)
            }
            .let { seq ->
                when (sort) {
                    BookSort.RECENT -> seq.sortedByDescending { maxOf(it.lastOpenedAt, it.addedAt) }
                    BookSort.TITLE -> seq.sortedBy { it.title.lowercase(Locale.getDefault()) }
                    BookSort.ADDED -> seq.sortedByDescending { it.addedAt }
                }
            }
            .toList()
    }

    // 資料夾的本數／授權狀態先算一次：`books()` 每次都要解析一遍 JSON，
    // `canRead` 更是跨進程查詢，都不該在重組裡反覆呼叫。
    val folderCounts = remember(books) { books.groupingBy { it.folderId }.eachCount() }
    val folderNames = remember(folders) { folders.associate { it.id to it.name } }
    val folderDenied = remember(folders) {
        folders.associate { it.id to !library.canRead(it) }
    }

    if (showSortSheet) {
        // Mochi 的 MochiSheet 需要一個 state（M3 的 ModalBottomSheetState 對應）。
        // 開關仍由 showSortSheet 決定：關閉時整棵樹不組合，state 自動失效。
        val sortSheetState = rememberMochiSheetState()
        // `MochiSheet` 是受控元件：只傳 state 不會顯示，必須在條件成立時 show()。
        LaunchedEffect(Unit) { sortSheetState.show() }
        MochiSheet(state = sortSheetState, onDismiss = { showSortSheet = false }, hideNavigationBar = false) {
            // 面板本體走 AppSheetBody：避開面板上方 48dp 圓角與抓握條。
            AppSheetBody(title = strings.sortTitle) {
                listOf(
                    BookSort.RECENT to strings.sortRecent,
                    BookSort.TITLE to strings.sortByTitle,
                    BookSort.ADDED to strings.sortByAdded
                ).forEach { (option, label) ->
                    val interaction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressRipple(interactionSource = interaction, shape = AppShapes.large)
                            .clickable(interactionSource = interaction, indication = null) {
                                sort = option
                                // 換排序＝重新進頁一次：+1 讓整棵網格重建，
                                // 卡片重播進場（見 `sortGeneration` 的說明）。
                                sortGeneration++
                                showSortSheet = false
                            }
                            .padding(vertical = Space.s100),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // MochiCheckbox 的參數是 checked/onCheckedChange（不是 M3 的
                        // selected/onClick）；整列才是唯一操作入口，所以傳 null 表示唯讀。
                        MochiCheckbox(checked = sort == option, onCheckedChange = null)
                        Spacer(modifier = Modifier.size(Space.s150))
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

    // 資料夾管理：頂欄下面不再有篩選列，登記過哪些資料夾只有這裡看得到。
    if (showFolderPanel) {
        val folderSheetState = rememberMochiSheetState()
        // `MochiSheet` 是受控元件：只傳 state 不會顯示，必須在條件成立時 show()。
        LaunchedEffect(Unit) { folderSheetState.show() }
        MochiSheet(state = folderSheetState, onDismiss = onDismissFolderPanel, hideNavigationBar = false) {
            // 資料夾可能很多；AppSheetBody 內建 verticalScroll，短橫屏或大字級也捲得到
            // 新增與移除操作。
            AppSheetBody(title = strings.libraryManageFolders) {
                Text(
                    text = strings.libraryFolderHint,
                    style = MochiTheme.textStyles.bodyMedium,
                    color = MochiTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(Space.s50))

                folders.forEach { folder ->
                    FolderRow(
                        name = folder.name.ifBlank { strings.libraryFolderFallback },
                        count = folderCounts[folder.id] ?: 0,
                        denied = folderDenied[folder.id] == true,
                        onRemove = { pendingFolderRemoval = folder }
                    )
                }

                if (folders.isEmpty()) {
                    Text(
                        text = strings.libraryNoFolderYet,
                        style = MochiTheme.textStyles.bodyMedium,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = Space.s200)
                    )
                }

                Spacer(modifier = Modifier.height(Space.s100))
                val interaction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressRipple(interactionSource = interaction, shape = AppShapes.large)
                        .clickable(interactionSource = interaction, indication = null) {
                            onDismissFolderPanel()
                            pickFolder.launch(null)
                        }
                        .padding(vertical = Space.s150),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.s150)
                ) {
                    MochiIonicon(
name = AppIcons.CreateNewFolder,
                        contentDescription = null,
                        modifier = Modifier.size(Space.s250),
                        tint = MochiTheme.colorScheme.primary
)
                    Text(
                        text = strings.libraryNewFolder,
                        style = MochiTheme.textStyles.bodyLarge,
                        color = MochiTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    pendingFolderRemoval?.let { folder ->
        AppAlertDialog(onDismissRequest = { pendingFolderRemoval = null },confirmButton = {
                MochiButton(onClick = {
                        library.removeFolder(folder)
                        pendingFolderRemoval = null
                        reload()
                    },style = MochiButtonStyle.Text) { Text(strings.delete) }
            },dismissButton = {
                MochiButton(onClick = { pendingFolderRemoval = null },style = MochiButtonStyle.Text) { Text(strings.cancel) }
            },title = { Text(folder.name.ifBlank { strings.libraryFolderFallback }) },text = { Text(strings.libraryRemoveFolderHint) })
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 側欄已經提到導覽之上（MainActivity）：這一頁只負責右邊的內容區，
        // 因為它是被 NavDisplay 畫進去的，換頁時只有這一塊在動。
        // 內容刻意不用 innerPadding（見上面第 146 行的說明）：頂欄是浮的，
        // 靜態快照會在收合時留白；topInset 由本頁自己算。title = null 時
        // AppScaffold 給的 top 也是 0，所以這裡連參數都不必接。
        AppScaffold(title = null,containerColor = MochiTheme.colorScheme.surface) {
            Box(modifier = Modifier.fillMaxSize()) {
                // 頂欄切換的四個 spec：transitionSpec 是普通 lambda，不能直接呼叫
                // @Composable 的 AppMotion.*，所以在組合這裡（AnimatedContent 外面）先取成 val。
                val topBarEnterSpatial = AppMotion.slowSpatial<androidx.compose.ui.unit.IntOffset>()
                val topBarEnterEffects = AppMotion.slowEffects<Float>()
                val topBarExitSpatial = AppMotion.fastSpatial<androidx.compose.ui.unit.IntOffset>()
                val topBarExitEffects = AppMotion.fastEffects<Float>()
                if (visibleBooks.isEmpty()) {
                    LibraryEmpty(
                        title = if (query.isNotBlank()) {
                            strings.libraryNoMatch
                        } else {
                            strings.libraryEmpty
                        },
                        topPadding = topInset + Space.s200
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    // 側欄已經被 Row 減掉了，這裡量到的就是內容區實寬；
                    // 瀑布流按 168dp 基準加欄，列表模式在寬螢幕上兩列並排。
                    val contentWidth = maxWidth - Space.s150 * 2
                    // **換排序＝把書庫內容整塊重建，等同「重新進這一頁」。**
                    //
                    // `key(sortGeneration)` 的範圍刻意包住 `booksEntrance` 與那個
                    // 900ms 觀察窗：排序時世代 +1，`booksEntrance` 重新回到 true、
                    // `Appear` 的 `remember` 也全部重來，卡片於是再播一次進場
                    // ——與筆記頁、與進頁都是同一條路徑。
                    //
                    // 這樣為什麼不會「上下連成一塊」：這套進場裡沒有任何卡片在移動。
                    // 每一張都待在自己的最終位置，只往格子內側長（+24dp → 0、
                    // 0.94 → 1），兩張卡之間只會變寬、不會變窄。
                    // 真正讓兩張卡重疊的是「各自飛到新位置」的位移
                    // （`animateItem(placementSpec = …)`），那條路已經封死。
                    key(sortGeneration) {
                    // 進場動效只播第一屏；之後捲進來的書不再浮一次（與筆記頁同一段節奏）。
                    var booksEntrance by remember { mutableStateOf(true) }
                    LaunchedEffect(Unit) {
                        delay(APPEAR_WINDOW_MS)
                        booksEntrance = false
                    }
                    val masonryState = rememberLazyStaggeredGridState()
                    val listState = rememberLazyStaggeredGridState()
                    // `AppMotion.*` 是 @Composable（要讀 MochiTheme.motionScheme），而
                    // `Modifier.animateItem(...)` 的參數在非組合語境求值，所以先取成 val。
                    val itemFadeIn = AppMotion.defaultEffects<Float>()
                    val itemFadeOut = AppMotion.fastEffects<Float>()
                    // 排版切換的四個 spec（transitionSpec 同樣是普通 lambda）。
                    val layoutFadeIn = AppMotion.defaultSpatial<Float>()
                    val layoutFadeOut = AppMotion.fastSpatial<Float>()
                    val layoutScaleIn = AppMotion.defaultSpatial<Float>()
                    val layoutScaleOut = AppMotion.fastSpatial<Float>()
                    // 切換排版同樣要有過渡：以前這裡換完 columns 就直接重排，
                    // 卡片像被「啪」地重擺一次，看起來就是沒有動畫。
                    AnimatedContent(
                        targetState = layout,
                        transitionSpec = {
                            (
                                fadeIn(layoutFadeIn) +
                                    scaleIn(
                                        // 平板右窗格更宽，缩放要比手机克制（手机仍是 0.96）。
                                        initialScale = if (expanded) 0.985f else 0.96f,
                                        animationSpec = layoutScaleIn
                                    )
                                ).togetherWith(
                                fadeOut(layoutFadeOut) +
                                    scaleOut(
                                        targetScale = if (expanded) 0.985f else 0.96f,
                                        animationSpec = layoutScaleOut
                                    )
                            )
                        },
                        label = "library-layout"
                    ) { bookLayout ->
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(
                            noteGridColumns(bookLayout, contentWidth)
                        ),
                        state = if (bookLayout == NoteLayout.MASONRY) masonryState else listState,
                        // `clip` 仍留著：卡片動畫期間不得畫進頂欄，這是最後一道保險。
                        // （這一頁的留白仍在 `contentPadding`，沒有搬動——
                        // 它一直正常，不要為了跟筆記頁一致而改動它。）
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { clip = true },
                        contentPadding = PaddingValues(
                            start = Space.s150,
                            top = topInset + Space.s200,
                            end = Space.s150,
                            bottom = 132.dp + navigationBarBottom
                        ),
                        horizontalArrangement = Arrangement.spacedBy(Space.s100),
                        verticalItemSpacing = Space.s100
                    ) {
                        // 與筆記頁同一條規則：刪除時消失的那張卡還會多活幾幀，
                        // 用 itemsIndexed 直接把書傳進來，不要回頭索引已經縮短的清單。
                        itemsIndexed(
                            items = visibleBooks,
                            key = { _, book -> book.id }
                        ) { index, book ->
                            Appear(
                                index = index,
                                enabled = booksEntrance && index < APPEAR_ITEM_LIMIT,
                                // **`placementSpec = null` 必須顯式寫出來，不能只省略。**
                                //
                                // 這裡踩過一個關鍵誤解：`animateItem()` 的
                                // `placementSpec` 預設值**不是 null**，而是
                                // `spring(stiffness = Spring.StiffnessMediumLow)`
                                // （見 `LazyStaggeredGridItemScope.kt:50`）。
                                // 所以「不寫這個參數」等於「用一條很軟的彈簧演位移」，
                                // 而不是「不演位移」。
                                //
                                // 位移一啟動，途中兩張卡的矩形必然重疊（黏成一塊）；
                                // 被判定為由上緣進場的還會先畫到內容區上方，
                                // 而網格的裁切邊界是整個視窗（頂欄只是覆蓋層），
                                // 所以那是真的畫在頂欄上方。
                                // 顯式設成 null，佈局位置一步到位，卡片永遠照最終位置排。
                                // 增刪的淡入淡出照留（那是透明度，不動位置）。
                                modifier = Modifier.animateItem(
                                    fadeInSpec = itemFadeIn,
                                    placementSpec = null,
                                    fadeOutSpec = itemFadeOut
                                )
                            ) {
                                BookCard(
                                    book = book,
                                    folderName = book.folderId?.let { folderNames[it] },
                                    sizeBytes = remember(book.id) {
                                        library.fileOf(book).length()
                                    },
                                    cardShape = cardShape,
                                    compact = bookLayout == NoteLayout.LIST,
                                    selected = book.id in selectedIds,
                                    onClick = {
                                        if (selectedIds.isNotEmpty()) {
                                            selectedIds = if (book.id in selectedIds) {
                                                selectedIds - book.id
                                            } else {
                                                selectedIds + book.id
                                            }
                                        } else {
                                            library.touch(book)
                                            reload()
                                            onOpenBook(
                                                library.uriOf(book).toString(),
                                                book.displayName,
                                                // 帶上這張卡的源 key：與筆記頁
                                                // `push(route, from = note.id)` 同一個機制。
                                                book.id
                                            )
                                        }
                                    },
                                    onLongClick = { selectedIds = selectedIds + book.id }
                                )
                            }
                        }
                    }
                    }
                    }
                    }
                }

                // 覆蓋在頂欄下緣，不佔版面：掃描時版面不會跟著跳一下。
                if (busy) {
                    // Mochi 的 MochiProgressBar 沒有「不確定進度」模式，第一個參數
                    // `progress` 是不可空的 Float（沒有預設值）。掃描的完成度不可知，
                    // 傳 0f 讓它顯示成一根空條；位置與寬度與改版前完全相同。
                    MochiProgressBar(progress = 0f, modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = topInset)
                            .fillMaxWidth())
                }

                AnimatedContent(
                    targetState = selectedIds.isNotEmpty(),
                    // 側欄已經是 Row 的左半，內容區自己就是「右邊那一塊」，
                    // 頂欄不再需要為側欄讓位。
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                    transitionSpec = {
                        (
                            slideInVertically(
                                animationSpec = topBarEnterSpatial,
                                initialOffsetY = { -it / 3 }
                            ) + fadeIn(topBarEnterEffects)
                            ).togetherWith(
                            slideOutVertically(
                                animationSpec = topBarExitSpatial,
                                targetOffsetY = { -it / 3 }
                            ) + fadeOut(topBarExitEffects)
                        )
                    },
                    label = "library-top-bar"
                ) { selecting ->
                    if (selecting) {
                        SelectionTopBar(
                            count = selectedIds.size,
                            onClose = { selectedIds = emptySet() },
                            onDelete = { deleteSelectedBooks() }
                        ) {
                            // 分享直接送原檔；放在刪除左邊，位置與筆記頁一致。
                            // 走 TopBarTextButton：多選頂欄的小鈕與平常態那兩顆同尺寸、同按壓倍率。
                            TopBarTextButton(onClick = { shareSelectedBooks() }) {
                                MochiIonicon(
                                    name = AppIcons.Share,
                                    contentDescription = strings.share,
                                    modifier = Modifier.size(TopBarButtonIconSize)
                                )
                            }
                        }
                    } else if (!expanded) {
                        // 平板沒有頂欄：搜尋、版面、排序、選單、頭像全部搬到側欄，
                        // 內容因此多出一整條頂欄的高度。
                        LibraryTopBar(
                            query = query,
                            onQueryChange = onQueryChange,
                            avatarPath = avatarPath,
                            layout = layout,
                            onToggleLayout = onToggleLayout,
                            onOpenSort = { showSortSheet = true },
                            onMenu = onOpenDrawer,
                            onOpenProfile = onOpenProfile
                        )
                    }
                }

                // 遮罩放在內容區裡、FAB 之前：這樣加號與展開的選單
                // 仍畫在遮罩上層。放到外面會連選單一起蓋住，
                // 點「匯入書籍」只會打到遮罩、把選單關掉——看起來就是「點了沒反應」。
                if (fabScrim > 0.001f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = fabScrim }
                            .background(MochiTheme.colorScheme.scrim.copy(alpha = 0.32f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { fabMenuOpen = false }
                    )
                }

                // 新增／匯入書的 FAB。
                //
                // M3 的 `Scaffold(floatingActionButton = …)` 槽位在 AppScaffold 沒有，
                // Mochi 0.3.0 也沒有 FAB 元件，所以在內容區右下角自繪一顆同尺寸、同位置的圓鈕：
                // 位置（end 16dp）與大小（`fabSize` = 56dp × 1.5）照舊，形狀與按壓回饋改用 Mochi 的語言。
                //
                // 兩個「只有真機才看得出來」的細節：
                //  1. **底部要自己吃 `navigationBarsPadding()`**：這一頁的 FAB 直接 `align` 在
                //     `Box` 底緣，沒有 Scaffold 幫忙；少了這個 inset，加號與展開後的
                //     「新增資料夾」會壓在系統手勢列上，點最下面那一列等於在系統手勢區滑動。
                //  2. **按壓要有回饋**：外框是自繪的，`clickable(indication = null)` 若不再配
                //     `pressRipple`，按下去畫面上什麼都不會發生（AGENTS 第 15 條禁止這種寫法）。
                //     形狀用 `MochiRoundedRectangle(fabCorner)`，跟底色是同一個物件，
                //     手指按在圓角上時遮罩不會冒出方角。
                //
                // 多選時整組往**右邊移出螢幕**、取消多選再從右邊滑回來（與筆記頁同一套）。
                // 之前是多選時直接 `if` 條件不畫，等於硬切；現在用 AnimatedVisibility 讓它
                // 沿著 Mochi 的 spatial spring 推出去，回來的方向也交代得清楚。
                AnimatedVisibility(
                    visible = selectedIds.isEmpty(),
                    // 位移只需要往外推一整条自己的宽度；给 Box 对齐与 padding 留着，
                    // 不外推时版面完全不动（缩下去的是绘制，不是版面）。
                    enter = fadeIn(AppMotion.defaultEffects()) +
                        slideInHorizontally(AppMotion.defaultSpatial()) { it },
                    exit = fadeOut(AppMotion.fastEffects()) +
                        slideOutHorizontally(AppMotion.fastSpatial()) { it }
                ) {
                // **这层 Box(fillMaxSize) 不能省。**
                //
                // `AnimatedVisibility` 不是 `BoxScope`，它的内容里调 `.align(Alignment.BottomEnd)`
                // 拿不到父容器的对齐约束——FAB 会直接塌到左上角（实测 @[78,102]，
                // 本该在右下角）。所以要在里面自己再造一个满框的 Box 当对齐基准，
                // 并把 navigationBars / padding 一起挂在这一层。
                Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(Space.s100),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = Space.s200, bottom = Space.s200)
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        val entries = listOf(
                            FabMenuEntry(AppIcons.CreateNewFolder, strings.libraryNewFolder) {
                                fabMenuOpen = false
                                pickFolder.launch(null)
                            },
                            FabMenuEntry(AppIcons.MenuBook, strings.libraryImport) {
                                fabMenuOpen = false
                                pickFile.launch(BookFormat.pickerMimeTypes)
                            }
                        )
                        entries.forEachIndexed { index, entry ->
                            FabMenuRow(
                                entry = entry,
                                // 0 是最靠近加號的那一列。
                                order = entries.lastIndex - index,
                                total = entries.size,
                                expanded = fabMenuOpen
                            )
                        }
                    }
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
                            .background(MochiTheme.colorScheme.primaryContainer, fabShape)
                            .clickable(
                                interactionSource = fabInteraction,
                                indication = null
                            ) { fabMenuOpen = !fabMenuOpen },
                        contentAlignment = Alignment.Center
                    ) {
                        MochiIonicon(
                            name = AppIcons.Add,
                            contentDescription = strings.libraryImport,
                            tint = MochiTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .size(Space.s400)
                                .rotate(fabIconRotation)
                        )
                    }
                }
                }
                }
            }
        }
    }
}

/**
 * 書庫頂欄：和「全部筆記」同尺寸、同材質。
 *
 * 差別只有搜尋欄是真的可以打字（筆記那邊是跳去搜尋頁）——書庫的書全在記憶體裡，
 * 就地過濾比再開一頁快。
 *
 * 形狀是矩形：這是一條滿寬的頂欄，`CircleShape` 會把四角裁成短邊的一半，
 * 整條欄因此變成兩端圓、中間方的怪形狀。
 */
@Composable
private fun LibraryTopBar(
    modifier: Modifier = Modifier,
    query: String,
    onQueryChange: (String) -> Unit,
    avatarPath: String,
    layout: NoteLayout,
    onToggleLayout: () -> Unit,
    onOpenSort: () -> Unit,
    onMenu: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val strings = LocalAppStrings.current
    AppSurface(modifier = modifier.fillMaxWidth(), color = MochiTheme.colorScheme.surface) {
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
                Box(
                    modifier = Modifier.size(Space.s700),
                    contentAlignment = Alignment.Center
                ) {
                    // 平常 40dp、按住放大回 48dp；外框仍是 56dp，膠囊寬度不隨手勢變動。
                    TopBarCircleButton(
                        icon = AppIcons.Menu,
                        description = strings.menu,
                        onClick = onMenu
                    )
                }
                // M3 `Surface(shape = CircleShape, …)` 換成 AppSurface：
                // 圓角用 `clip(CircleShape)` 表達（AppSurface 的底色畫在 clip 之後，
                // 所以圓形裁切與原本的 shape 參數同一個效果），其餘尺寸完全不動。
                AppSurface(
                    color = MochiTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .weight(1f)
                        // 和筆記頁同一個寬度節奏：左右各讓 4dp。
                        .padding(horizontal = Space.s50)
                        .height(Space.s700)
                        .clip(CircleShape)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = Space.s250, end = Space.s100),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text(
                                    text = strings.bookSearch,
                                    style = MochiTheme.textStyles.bodyLarge,
                                    color = MochiTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = onQueryChange,
                                singleLine = true,
                                textStyle = MochiTheme.textStyles.bodyLarge.copy(
                                    color = MochiTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MochiTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.CenterStart)
                            )
                        }
                        // 相鄰圓鈕至少留 16dp：32dp 的視覺 + 各 8dp 的觸控外擴，
                        // 間距小於 16dp 時 48dp 觸控區會互相重疊，點排版可能打到排序。
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Space.s200),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (query.isNotEmpty()) {
                                CircleIconButton(
                                    icon = AppIcons.Close,
                                    description = strings.clear,
                                    onClick = { onQueryChange("") }
                                )
                            }
                            CircleIconButton(
                                icon = if (layout == NoteLayout.MASONRY) {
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
                        // 與左側圓鈕同一組尺寸：靜止 40dp、按住放大回 48dp。
                        size = TopBarButtonSize,
                        touchSize = TopBarButtonSize,
                        pressScale = TopBarPressScale,
                        maxGrow = TopBarButtonMaxGrow,
                        contentDescription = strings.profileTitle,
                        onClick = onOpenProfile
                    )
                }
            }
            Spacer(modifier = Modifier.height(Space.s100))
        }
    }
}

/** 資料夾管理面板裡的一列：名稱、本數、移除。 */
@Composable
private fun FolderRow(
    name: String,
    count: Int,
    denied: Boolean,
    onRemove: () -> Unit
) {
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Space.s75),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s150)
    ) {
        MochiIonicon(
name = AppIcons.FolderOpen,
            contentDescription = null,
            modifier = Modifier.size(Space.s250),
            tint = MochiTheme.colorScheme.onSurfaceVariant
)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MochiTheme.textStyles.bodyLarge,
                color = MochiTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (denied) {
                    strings.libraryFolderDenied
                } else {
                    strings.libraryFolderBooks(count)
                },
                style = MochiTheme.textStyles.bodySmall,
                color = if (denied) {
                    MochiTheme.colorScheme.error
                } else {
                    MochiTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2
            )
        }
        MochiIconButton( style = MochiButtonStyle.Text,onClick = onRemove,modifier = Modifier.size(48.dp),) {
            MochiIonicon(
name = AppIcons.DeleteOutline,
                contentDescription = strings.delete,
                tint = MochiTheme.colorScheme.onSurfaceVariant
)
        }
    }
}

@Composable
private fun BookCard(
    book: ShelfBook,
    folderName: String?,
    sizeBytes: Long,
    cardShape: CardShape,
    compact: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    // 和筆記卡片同一套：**一個形狀來源**、自繪且依該形狀裁切的波紋 + 同一個按壓比例。
    //
    // 形狀只交給 `AppSurface(shape = …)`，呼叫端不再補 `.clip()`：兩者同值時會變成
    // 雙重裁切（多一張離屏圖層，遮罩邊與卡片圓角差一層），長按看起來就是
    // 「遮罩形狀和卡片不一樣」。圓角走 `MochiRoundedRectangle`，與筆記頁同一個曲率。
    val shape = MochiRoundedRectangle(cardShape.radiusDp.dp)
    val interaction = remember { MutableInteractionSource() }
    // 選中只換容器色，與 NoteCard 完全一致；走 effects spring，取消選取不會跳色。
    val container by animateColorAsState(
        targetValue = if (selected) {
            MochiTheme.colorScheme.secondaryContainer
        } else {
            MochiTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = AppMotion.defaultEffects<androidx.compose.ui.graphics.Color>(),
        label = "book-container"
    )
    AppSurface(shape = shape,color = container,modifier = modifier
            .fillMaxWidth()
            // 登記成 Mochi 的源元素，和筆記卡片**完全相同**的機制：
            // `MochiNavHost` 拿這張卡活的 `LayoutCoordinates` 與 `GraphicsLayer`
            // 去做形變，所以打開書本時是「這張卡長大了」，而不是從右邊推進來。
            //
            // 這一點對直排閱讀特別重要：從右推入的轉場用的是水平位移，
            // 而使用者會把那個位移跟「側滑返回」混在一起——打開書的動作看起來
            // 就像頁面正在被推走。走源元素形變就沒有這個歧義。
            .noteSource(key = book.id, cornerRadius = cardShape.radiusDp.dp)
            .pressRipple(
                interactionSource = interaction,
                shape = shape,
                pressedAlpha = CARD_RIPPLE_ALPHA,
                pressedScale = CARD_PRESSED_SCALE,
                minPressHoldMs = MIN_PRESS_HOLD_MS
            )
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )) {
        // 內距四邊都是 16dp，跟 NoteCard 的 `padding(Space.s200)` 完全一致。
        // 先前只包了 start/top/end，最後一行元資料（EPUB · 24.9 MB…）直接貼在卡片下緣，
        // 標題一換行就更明顯——看起來像「正文和下面的資訊黏在一起」。
        Column(
            modifier = Modifier.padding(Space.s200),
            verticalArrangement = Arrangement.spacedBy(Space.s100)
        ) {
            MochiIonicon(
name = AppIcons.MenuBook,
                contentDescription = null,
                modifier = Modifier.size(Space.s250),
                tint = MochiTheme.colorScheme.primary
)
            Text(
                text = book.title,
                style = MochiTheme.textStyles.titleLarge,
                color = MochiTheme.colorScheme.onSurface,
                maxLines = if (compact) 1 else 3,
                overflow = TextOverflow.Ellipsis
            )
            // 卡片上不再放單本刪除鈕：刪除一律走長按多選的頂欄。
            // 這樣選中時卡片的內容量與高度完全不變，只換容器色——和筆記卡一致，
            // 長按的瞬間瀑布流不會因為少了一顆 48dp 按鈕而整體重排（看起來像「變形」）。
            Text(
                text = buildString {
                    if (book.extension.isNotBlank()) {
                        append(book.extension)
                        append(" · ")
                    }
                    append(formatSize(sizeBytes))
                    if (!folderName.isNullOrBlank()) {
                        append(" · ")
                        append(folderName)
                    }
                },
                style = MochiTheme.textStyles.bodySmall,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LibraryEmpty(
    title: String,
    topPadding: Dp,
    startPadding: Dp = Space.s400
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topPadding, start = startPadding, end = Space.s400),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.s150),
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            MochiIonicon(
name = AppIcons.MenuBook,
                contentDescription = null,
                tint = MochiTheme.colorScheme.onSurfaceVariant
)
            Text(
                text = title,
                style = MochiTheme.textStyles.titleMedium,
                color = MochiTheme.colorScheme.onSurface
            )
        }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MB", bytes / 1024f / 1024f)
    bytes >= 1024L -> String.format(Locale.ROOT, "%d KB", bytes / 1024L)
    else -> "$bytes B"
}
