package com.yuzlyn.mdeditor.ui.library

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.book.BookFormat
import com.yuzlyn.mdeditor.data.book.BookShare
import com.yuzlyn.mdeditor.data.book.ShelfBook
import com.yuzlyn.mdeditor.data.book.ShelfFolder
import com.yuzlyn.mdeditor.data.importer.DocumentTarget
import com.yuzlyn.mdeditor.data.importer.resolveDocument
import com.yuzlyn.mdeditor.data.settings.CardShape
import com.yuzlyn.mdeditor.data.settings.CoverStyle
import com.yuzlyn.mdeditor.data.settings.NoteLayout
import com.yuzlyn.mdeditor.data.source.Listing
import com.yuzlyn.mdeditor.data.source.OnlineBooks
import com.yuzlyn.mdeditor.ui.component.APPEAR_ITEM_LIMIT
import com.yuzlyn.mdeditor.ui.component.APPEAR_WINDOW_MS
import com.yuzlyn.mdeditor.ui.component.AddMenuButton
import com.yuzlyn.mdeditor.ui.component.Appear
import com.yuzlyn.mdeditor.ui.component.CARD_PRESSED_SCALE
import com.yuzlyn.mdeditor.ui.component.CARD_RIPPLE_ALPHA
import com.yuzlyn.mdeditor.ui.component.FabMenuEntry
import com.yuzlyn.mdeditor.ui.component.FabMenuItems
import com.yuzlyn.mdeditor.ui.component.HomeGrid
import com.yuzlyn.mdeditor.ui.component.HomeTopBar
import com.yuzlyn.mdeditor.ui.component.ScrollingHomeBar
import com.yuzlyn.mdeditor.ui.component.SelectionTopBar
import com.yuzlyn.mdeditor.ui.component.TopBarButtonIconSize
import com.yuzlyn.mdeditor.ui.component.TopBarTextButton
import com.yuzlyn.mdeditor.ui.component.homeContentTopInset
import com.yuzlyn.mdeditor.ui.component.homeScrollTransition
import com.yuzlyn.mdeditor.ui.component.noteGridColumns
import com.yuzlyn.mdeditor.ui.component.noteSource
import com.yuzlyn.mdeditor.ui.component.pressRipple
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.i18n.bookMessage
import com.yuzlyn.mdeditor.ui.theme.AppAlertDialog
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import com.yuzlyn.mdeditor.ui.theme.AppShapes
import com.yuzlyn.mdeditor.ui.theme.AppSheet
import com.yuzlyn.mdeditor.ui.theme.AppSheetBody
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.AppSurfaceFill
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.appNavigationBars
import com.yuzlyn.mdeditor.ui.theme.appNavigationBarsPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.navigation.MochiNavigator
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

/**
 * 書庫主頁：匯入過的電子書都在這裡。
 *
 * 版面與「全部筆記」是同一套：左邊菜單、中間搜尋膠囊（右端是排版與排序）、 右邊頭像、內容是瀑布流、右下角加號展開「匯入書籍 / 新增資料夾」。 兩頁平級，抽屜裡互相切換。
 *
 * 資料夾是**長期登記**的：只記 SAF 樹 Uri 並取持久授權，每次進頁面統一重新掃描， 使用者往資料夾裡丟新書就會自動出現——不必再一本本匯入。
 *
 * 因為書都是這樣自動收進來的，這一頁**只有一種視圖**：全部圖書排在一起。 資料夾不是瀏覽層級（那會讓同一批書出現兩次入口），只是「收書的來源」； 要登記或移除資料夾，走抽屜裡的「資料夾」。
 */
@Composable
internal fun LibraryScreen(
    shelf: LibraryShelf,
    avatarPath: String,
    showBookCovers: Boolean,
    coverStyle: CoverStyle,
    layout: NoteLayout,
    cardShape: CardShape,
    onOpenSearch: () -> Unit,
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
     * @param sourceKey 被点的那张卡的 `noteSource` 键。有了它，`MochiNavHost` 才能把「这张卡」与「打开的这一页」配对，做出从卡片放大／缩回的形变。
     *   `null` 表示没有卡片起点（例如从别处直接打开），退回普通推入。
     */
    onOpenBook: (uri: String, displayName: String, sourceKey: String?) -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val library = shelf.library
    val motion = MochiTheme.motionScheme

    val books = shelf.books
    var folders by remember { mutableStateOf<List<ShelfFolder>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    // 每次選擇排序都重播進場。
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
    val toast = rememberMochiToastState()
    MochiToastHost(state = toast)

    fun reload() {
        shelf.reload()
        folders = library.folders()
    }

    /**
     * 刪掉多選的書。
     *
     * 檔案刪除切到 IO：一次選十本時，主執行緒逐個刪檔會讓清單在動畫開始前先卡住。 刪完才 `reload()`，`animateItem` 的淡出因此接在資料變更後，和筆記頁一致。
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
     * 走 FileProvider 授權書庫目錄裡的檔案，不轉檔、不複製：使用者要的是原本那本書， 收件人拿到的檔案也該與書庫裡的一模一樣。多選時一次送出多個 Uri。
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
                val intent =
                    BookShare.intent(context, files).apply {
                        // 主旨用書名：少數只顯示標題的收件端（郵件、待辦）才看得出寄了什麼。
                        putExtra(Intent.EXTRA_SUBJECT, targets.joinToString(", ") { it.title })
                    }
                context.startActivity(Intent.createChooser(intent, strings.share))
            }
            .onFailure { error ->
                message =
                    if (error is ActivityNotFoundException) {
                        strings.msgNoShareTarget
                    } else {
                        strings.msgShareFailed(error.message ?: error.javaClass.simpleName)
                    }
            }
    }

    val navigator = MochiNavigator.current
    LaunchedEffect(shelf) {
        // 再開字型或詞典會重建底頁。保留被覆蓋的書架，不在返回途中重新排序。
        fun covered() = navigator != null && (navigator.canPop || navigator.isTransitioning)
        folders = library.folders()
        if (covered() && shelf.books.isNotEmpty()) return@LaunchedEffect
        busy = true
        // 只補本機目錄的新書。外部資料夾由設定頁手動掃描。
        val added = runCatching { library.refreshLocal() }.getOrDefault(0)
        // 掃描期間可能已開書。
        if (!covered() || shelf.books.isEmpty()) shelf.reload()
        busy = false
        if (added > 0) message = strings.librarySyncAdded(added)
    }
    var sourcesOpen by rememberSaveable { mutableStateOf(false) }
    var onlineDetails by remember { mutableStateOf<Listing?>(null) }
    if (sourcesOpen) SourceManager { sourcesOpen = false }
    onlineDetails?.let { listing ->
        SourceDetails(
            listOf(listing.hit),
            listing,
            shelf::onlineChanged,
            onRead = { entry ->
                shelf.recordOpened(entry)
                shelf.reload()
                onOpenBook(library.uriOf(entry).toString(), entry.displayName, null)
            },
            onDismiss = { onlineDetails = null },
        )
    }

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
        androidx.compose.runtime.withFrameNanos {}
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
            toast.show(it)
            message = null
        }
    }

    val pickFile =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenDocument()) {
            uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                busy = true
                val entry =
                    runCatching {
                            val target =
                                withContext(Dispatchers.IO) { resolveDocument(context, uri) }
                            require(target is DocumentTarget.Book)
                            library.import(uri, target.name)
                        }
                        .getOrElse {
                            message = it.bookMessage(strings, strings.libraryImportFailed)
                            null
                        }
                reload()
                busy = false
                // 刚导入的书没有卡片可点，所以没有源元素起点，明写 null。
                if (entry != null)
                    onOpenBook(library.uriOf(entry).toString(), entry.displayName, null)
            }
        }

    val pickFolder =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenDocumentTree()) {
            uri: Uri? ->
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

    val topInset = homeContentTopInset()
    fun gridFor(mode: NoteLayout) =
        if (mode == NoteLayout.MASONRY) shelf.masonryState else shelf.listState
    val navigationBarBottom =
        WindowInsets.appNavigationBars.asPaddingValues().calculateBottomPadding()

    val fabScrim by
        animateFloatAsState(
            targetValue = if (fabMenuOpen) 1f else 0f,
            // 透明度走 effects spring（不是 spatial），與改版前同一條 token。
            animationSpec = AppMotion.defaultEffects<Float>(),
            label = "lib-fab-scrim",
        )

    // 資料夾的本數／授權狀態先算一次：`books()` 每次都要解析一遍 JSON，
    // `canRead` 更是跨進程查詢，都不該在重組裡反覆呼叫。
    val folderCounts = remember(books) { books.groupingBy { it.folderId }.eachCount() }
    val folderNames = remember(folders) { folders.associate { it.id to it.name } }
    val folderDenied = remember(folders) { folders.associate { it.id to !library.canRead(it) } }

    if (showSortSheet) {
        AppSheet(onDismiss = { showSortSheet = false }) { sortSheetState ->
            // 面板本體走 AppSheetBody：避開面板上方 48dp 圓角與抓握條。
            AppSheetBody(title = strings.sortTitle) {
                listOf(
                        BookSort.RECENT to strings.sortRecent,
                        BookSort.TITLE to strings.sortByTitle,
                        BookSort.ADDED to strings.sortByAdded,
                    )
                    .forEach { (option, label) ->
                        MochiListRow(
                            title = label,
                            checked = shelf.sort == option,
                            onClick = {
                                shelf.sortBy(option)
                                sortGeneration++
                                sortSheetState.hide()
                            },
                        )
                    }
            }
        }
    }

    // 資料夾管理：頂欄下面不再有篩選列，登記過哪些資料夾只有這裡看得到。
    if (showFolderPanel) {
        AppSheet(onDismiss = onDismissFolderPanel) { folderSheetState ->
            // 資料夾可能很多；AppSheetBody 內建 verticalScroll，短橫屏或大字級也捲得到
            // 新增與移除操作。
            AppSheetBody(title = strings.libraryManageFolders) {
                folders.forEach { folder ->
                    FolderRow(
                        name = folder.name.ifBlank { strings.libraryFolderFallback },
                        count = folderCounts[folder.id] ?: 0,
                        denied = folderDenied[folder.id] == true,
                        onRemove = { pendingFolderRemoval = folder },
                    )
                }

                if (folders.isEmpty()) {
                    Text(
                        text = strings.libraryNoFolderYet,
                        style = MochiTheme.textStyles.bodyMedium,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = Space.s200),
                    )
                }

                Spacer(modifier = Modifier.height(Space.s100))
                val interaction = remember { MutableInteractionSource() }
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .pressRipple(interactionSource = interaction, shape = AppShapes.large)
                            .clickable(interactionSource = interaction, indication = null) {
                                folderSheetState.hide()
                                pickFolder.launch(null)
                            }
                            .padding(vertical = Space.s150),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.s150),
                ) {
                    MochiIonicon(
                        name = AppIcons.CreateNewFolder,
                        contentDescription = null,
                        modifier = Modifier.size(Space.s250),
                        tint = MochiTheme.colorScheme.primary,
                    )
                    Text(
                        text = strings.libraryNewFolder,
                        style = MochiTheme.textStyles.bodyLarge,
                        color = MochiTheme.colorScheme.primary,
                    )
                }
            }
        }
    }

    AppAlertDialog(
        visible = pendingFolderRemoval != null,
        onDismissRequest = { pendingFolderRemoval = null },
        title = pendingFolderRemoval?.name.orEmpty().ifBlank { strings.libraryFolderFallback },
        message = strings.libraryRemoveFolderHint,
        confirmLabel = strings.delete,
        cancelLabel = strings.cancel,
        destructive = true,
        onConfirm = {
            val folder = pendingFolderRemoval ?: return@AppAlertDialog
            library.removeFolder(folder)
            reload()
        },
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // 側欄已經提到導覽之上（MainActivity）：這一頁只負責右邊的內容區，
        // 因為它是被 NavDisplay 畫進去的，換頁時只有這一塊在動。
        AppSurfaceFill {
            Box(modifier = Modifier.fillMaxSize()) {
                if (books.isEmpty()) {
                    LibraryEmpty(title = strings.libraryEmpty, topPadding = topInset + Space.s200)
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        // 側欄已經被 Row 減掉了，這裡量到的就是內容區實寬；
                        // 瀑布流按 168dp 基準加欄，列表模式在寬螢幕上兩列並排。
                        val contentWidth = maxWidth - Space.s150 * 2
                        // 換排序時首屏同步淡入，頂欄保持不變。
                        key(sortGeneration) {
                            // 進場動效只播第一屏；之後捲進來的書不再浮一次（與筆記頁同一段節奏）。
                            var booksEntrance by remember { mutableStateOf(true) }
                            LaunchedEffect(Unit) {
                                delay(APPEAR_WINDOW_MS)
                                booksEntrance = false
                            }
                            // 排版切換的四個 spec（transitionSpec 同樣是普通 lambda）。
                            val layoutFadeIn = AppMotion.defaultEffects<Float>()
                            val layoutFadeOut = AppMotion.fastEffects<Float>()
                            // 切換排版同樣要有過渡：以前這裡換完 columns 就直接重排，
                            // 卡片像被「啪」地重擺一次，看起來就是沒有動畫。
                            AnimatedContent(
                                targetState = layout,
                                transitionSpec = {
                                    fadeIn(layoutFadeIn).togetherWith(fadeOut(layoutFadeOut))
                                },
                                label = "library-layout",
                            ) { bookLayout ->
                                HomeGrid(
                                    columns =
                                        StaggeredGridCells.Fixed(
                                            noteGridColumns(bookLayout, contentWidth)
                                        ),
                                    state = gridFor(bookLayout),
                                    contentPadding =
                                        PaddingValues(
                                            start = Space.s150,
                                            top = topInset + Space.s200,
                                            end = Space.s150,
                                            bottom =
                                                navigationBarBottom + Space.s800 + Space.s200 * 2,
                                        ),
                                ) {
                                    // 與筆記頁同一條規則：刪除時消失的那張卡還會多活幾幀，
                                    // 用 itemsIndexed 直接把書傳進來，不要回頭索引已經縮短的清單。
                                    itemsIndexed(items = books, key = { _, book -> book.id }) {
                                        index,
                                        book ->
                                        Appear(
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
                                            // 新增時淡入，移除時立即釋放舊卡片，避免和下一批內容重疊。
                                            modifier =
                                                Modifier.homeScrollTransition()
                                                    .animateItem(
                                                        fadeInSpec = layoutFadeIn,
                                                        placementSpec = null,
                                                        fadeOutSpec = layoutFadeOut,
                                                    ),
                                        ) {
                                            BookCard(
                                                book = book,
                                                covers = if (showBookCovers) shelf.covers else null,
                                                coverStyle = coverStyle,
                                                folderName = book.folderId?.let { folderNames[it] },
                                                sizeBytes =
                                                    remember(book.id) {
                                                        library.fileOf(book).length()
                                                    },
                                                cardShape = cardShape,
                                                compact = bookLayout == NoteLayout.LIST,
                                                selected = book.id in selectedIds,
                                                onClick = {
                                                    if (selectedIds.isNotEmpty()) {
                                                        selectedIds =
                                                            if (book.id in selectedIds) {
                                                                selectedIds - book.id
                                                            } else {
                                                                selectedIds + book.id
                                                            }
                                                    } else {
                                                        shelf.recordOpened(book)
                                                        onOpenBook(
                                                            library.uriOf(book).toString(),
                                                            book.displayName,
                                                            // 帶上這張卡的源 key：與筆記頁
                                                            // `push(route, from = note.id)` 同一個機制。
                                                            book.id,
                                                        )
                                                    }
                                                },
                                                onLongClick = {
                                                    selectedIds = selectedIds + book.id
                                                },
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
                    MochiProgressRing(
                        progress = null,
                        modifier =
                            Modifier.align(Alignment.TopCenter)
                                .padding(top = topInset)
                                .size(Space.s300),
                    )
                }

                ScrollingHomeBar(
                    grid = gridFor(layout).takeIf { books.isNotEmpty() },
                    selecting = selectedIds.isNotEmpty(),
                ) { selecting ->
                    if (selecting) {
                        SelectionTopBar(
                            count = selectedIds.size,
                            onClose = { selectedIds = emptySet() },
                            onDelete = { deleteSelectedBooks() },
                        ) {
                            // 分享直接送原檔；放在刪除左邊，位置與筆記頁一致。
                            // 走 TopBarTextButton：多選頂欄的小鈕與平常態那兩顆同尺寸、同按壓倍率。
                            val selected = books.filter { it.id in selectedIds }
                            val online = selected.singleOrNull()?.takeIf { it.online }
                            if (online != null)
                                TopBarTextButton(
                                    onClick = {
                                        scope.launch {
                                            runCatching {
                                                    withContext(Dispatchers.IO) {
                                                        OnlineBooks.open(context, online.fileName)
                                                            .listing
                                                    }
                                                }
                                                .onSuccess {
                                                    onlineDetails = it
                                                    selectedIds = emptySet()
                                                }
                                                .onFailure { message = strings.readerOpenFailed }
                                        }
                                    }
                                ) {
                                    MochiIonicon(
                                        name = AppIcons.Info,
                                        contentDescription = strings.sourceDetails,
                                        modifier = Modifier.size(TopBarButtonIconSize),
                                    )
                                }
                            if (selected.none { it.online })
                                TopBarTextButton(onClick = { shareSelectedBooks() }) {
                                    MochiIonicon(
                                        name = AppIcons.Share,
                                        contentDescription = strings.share,
                                        modifier = Modifier.size(TopBarButtonIconSize),
                                    )
                                }
                        }
                    } else {
                        HomeTopBar(
                            searchLabel = strings.bookSearch,
                            onOpenSearch = onOpenSearch,
                            avatarPath = avatarPath,
                            noteLayout = layout,
                            onToggleLayout = onToggleLayout,
                            onOpenSort = { showSortSheet = true },
                            onMenu = onOpenDrawer,
                            onOpenProfile = onOpenProfile,
                        )
                    }
                }

                // 遮罩放在內容區裡、FAB 之前：這樣加號與展開的選單
                // 仍畫在遮罩上層。放到外面會連選單一起蓋住，
                // 點「匯入書籍」只會打到遮罩、把選單關掉——看起來就是「點了沒反應」。
                if (fabScrim > 0.001f) {
                    Box(
                        modifier =
                            Modifier.fillMaxSize()
                                .graphicsLayer { alpha = fabScrim }
                                .background(MochiTheme.colorScheme.scrim.copy(alpha = 0.32f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    fabMenuOpen = false
                                }
                    )
                }

                // 新增／匯入書的 FAB。
                //
                // 多選時整組往**右邊移出螢幕**、取消多選再從右邊滑回來（與筆記頁同一套）。
                // 之前是多選時直接 `if` 條件不畫，等於硬切；現在用 AnimatedVisibility 讓它
                // 沿著 Mochi 的 spatial spring 推出去，回來的方向也交代得清楚。
                AnimatedVisibility(
                    visible = selectedIds.isEmpty(),
                    // 位移只需要往外推一整条自己的宽度；给 Box 对齐与 padding 留着，
                    // 不外推时版面完全不动（缩下去的是绘制，不是版面）。
                    enter =
                        fadeIn(AppMotion.defaultEffects()) +
                            slideInHorizontally(AppMotion.defaultSpatial()) { it },
                    exit =
                        fadeOut(AppMotion.fastEffects()) +
                            slideOutHorizontally(AppMotion.fastSpatial()) { it },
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
                            modifier =
                                Modifier.align(Alignment.BottomEnd)
                                    .appNavigationBarsPadding()
                                    .padding(end = Space.s200, bottom = Space.s200),
                        ) {
                            FabMenuItems(
                                expanded = fabMenuOpen,
                                entries =
                                    listOf(
                                        FabMenuEntry(AppIcons.AddLink, strings.sourceAdd) {
                                            fabMenuOpen = false
                                            sourcesOpen = true
                                        },
                                        FabMenuEntry(
                                            AppIcons.CreateNewFolder,
                                            strings.libraryNewFolder,
                                        ) {
                                            fabMenuOpen = false
                                            pickFolder.launch(null)
                                        },
                                        FabMenuEntry(AppIcons.MenuBook, strings.libraryImport) {
                                            fabMenuOpen = false
                                            pickFile.launch(BookFormat.pickerMimeTypes)
                                        },
                                    ),
                            )
                            AddMenuButton(fabMenuOpen, strings.libraryImport) {
                                fabMenuOpen = !fabMenuOpen
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 資料夾管理面板裡的一列：名稱、本數、移除。 */
@Composable
private fun FolderRow(name: String, count: Int, denied: Boolean, onRemove: () -> Unit) {
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Space.s75),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s150),
    ) {
        MochiIonicon(
            name = AppIcons.FolderOpen,
            contentDescription = null,
            modifier = Modifier.size(Space.s250),
            tint = MochiTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MochiTheme.textStyles.bodyLarge,
                color = MochiTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text =
                    if (denied) {
                        strings.libraryFolderDenied
                    } else {
                        strings.libraryFolderBooks(count)
                    },
                style = MochiTheme.textStyles.bodySmall,
                color =
                    if (denied) {
                        MochiTheme.colorScheme.error
                    } else {
                        MochiTheme.colorScheme.onSurfaceVariant
                    },
                maxLines = 2,
            )
        }
        MochiIconButton(
            style = MochiButtonStyle.Text,
            onClick = onRemove,
            modifier = Modifier.size(48.dp),
        ) {
            MochiIonicon(
                name = AppIcons.DeleteOutline,
                contentDescription = strings.delete,
                tint = MochiTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BookCard(
    book: ShelfBook,
    covers: BookCoverCache?,
    coverStyle: CoverStyle,
    folderName: String?,
    sizeBytes: Long,
    cardShape: CardShape,
    compact: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    // 和筆記卡片同一套：**一個形狀來源**、自繪且依該形狀裁切的波紋 + 同一個按壓比例。
    //
    // 形狀只交給 `AppSurface(shape = …)`，呼叫端不再補 `.clip()`：兩者同值時會變成
    // 雙重裁切（多一張離屏圖層，遮罩邊與卡片圓角差一層），長按看起來就是
    // 「遮罩形狀和卡片不一樣」。圓角走 `MochiRoundedRectangle`，與筆記頁同一個曲率。
    val shape = MochiRoundedRectangle(cardShape.radiusDp.dp)
    val interaction = remember { MutableInteractionSource() }
    // 選中只換容器色，與 NoteCard 完全一致；走 effects spring，取消選取不會跳色。
    val container by
        animateColorAsState(
            targetValue =
                if (selected) {
                    MochiTheme.colorScheme.secondaryContainer
                } else {
                    MochiTheme.colorScheme.surfaceContainerLow
                },
            animationSpec = AppMotion.defaultEffects<androidx.compose.ui.graphics.Color>(),
            label = "book-container",
        )
    val context = LocalContext.current
    val entry = covers?.rememberCover(book, coverStyle == CoverStyle.TRIM)?.value
    val image = entry?.image
    val caption = coverStyle == CoverStyle.CAPTION
    val large = coverStyle == CoverStyle.LARGE
    val aspect = if (image == null || large) 2f / 3 else image.width.toFloat() / image.height
    AppSurface(
        shape = shape,
        color = container,
        modifier =
            modifier
                .fillMaxWidth()
                .semantics { this.selected = selected }
                .noteSource(key = book.id, cornerRadius = cardShape.radiusDp.dp)
                .pressRipple(
                    interactionSource = interaction,
                    shape = shape,
                    pressedAlpha = CARD_RIPPLE_ALPHA,
                    pressedScale = CARD_PRESSED_SCALE,
                )
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
    ) {
        // 內距四邊都是 16dp，跟 NoteCard 的 `padding(Space.s200)` 完全一致。
        // 先前只包了 start/top/end，最後一行元資料（EPUB · 24.9 MB…）直接貼在卡片下緣，
        // 標題一換行就更明顯——看起來像「正文和下面的資訊黏在一起」。
        val details: @Composable () -> Unit = {
            Text(
                text = book.title,
                style = MochiTheme.textStyles.titleLarge,
                color = MochiTheme.colorScheme.onSurface,
                maxLines = if (compact) 1 else 3,
                overflow = TextOverflow.Ellipsis,
            )
            // 卡片上不再放單本刪除鈕：刪除一律走長按多選的頂欄。
            // 這樣選中時卡片的內容量與高度完全不變，只換容器色——和筆記卡一致，
            // 長按的瞬間瀑布流不會因為少了一顆 48dp 按鈕而整體重排（看起來像「變形」）。
            Text(
                text =
                    buildString {
                        if (book.extension.isNotBlank()) {
                            append(book.extension)
                            append(" · ")
                        }
                        append(book.sourceName ?: Formatter.formatShortFileSize(context, sizeBytes))
                        if (!folderName.isNullOrBlank()) {
                            append(" · ")
                            append(folderName)
                        }
                    },
                style = MochiTheme.textStyles.bodySmall,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (covers != null && !caption && (entry == null || image != null)) {
            Box(Modifier.fillMaxWidth().aspectRatio(aspect)) {
                if (image != null) {
                    BookCover(image, Modifier.fillMaxSize(), book.title, crop = large)
                }
                if (selected) {
                    Box(Modifier.matchParentSize().background(container.copy(alpha = 0.55f)))
                    MochiIonicon(
                        name = AppIcons.Check,
                        contentDescription = null,
                        modifier = Modifier.align(Alignment.Center).size(Space.s400),
                        tint = MochiTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        } else if (compact && image != null) {
            Row(
                modifier = Modifier.padding(Space.s200),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s200),
            ) {
                BookCover(image, Modifier.size(56.dp, 80.dp))
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Space.s100),
                ) {
                    details()
                }
            }
        } else {
            Column(
                modifier = Modifier.padding(Space.s200),
                verticalArrangement = Arrangement.spacedBy(Space.s100),
            ) {
                if (image != null) {
                    BookCover(image, Modifier.fillMaxWidth().aspectRatio(aspect))
                } else {
                    MochiIonicon(
                        name = AppIcons.MenuBook,
                        contentDescription = null,
                        modifier = Modifier.size(Space.s250),
                        tint = MochiTheme.colorScheme.primary,
                    )
                }
                details()
            }
        }
    }
}

@Composable
private fun LibraryEmpty(title: String, topPadding: Dp, startPadding: Dp = Space.s400) {
    Box(
        modifier =
            Modifier.fillMaxSize()
                .padding(top = topPadding, start = startPadding, end = Space.s400),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.s150),
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            MochiIonicon(
                name = AppIcons.MenuBook,
                contentDescription = null,
                tint = MochiTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = title,
                style = MochiTheme.textStyles.titleMedium,
                color = MochiTheme.colorScheme.onSurface,
            )
        }
    }
}
