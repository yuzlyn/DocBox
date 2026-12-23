package com.yuzlyn.mdeditor.ui.reader

import android.content.ClipData
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.yuzlyn.mdeditor.data.book.Book
import com.yuzlyn.mdeditor.data.book.BookOpener
import com.yuzlyn.mdeditor.data.book.ReaderFontCss
import com.yuzlyn.mdeditor.data.book.ReaderMode
import com.yuzlyn.mdeditor.data.book.ReadingColors
import com.yuzlyn.mdeditor.data.book.ReadingProgress
import com.yuzlyn.mdeditor.data.book.ReadingProgressStore
import com.yuzlyn.mdeditor.data.book.ReadingTheme
import com.yuzlyn.mdeditor.data.book.TocEntry
import com.yuzlyn.mdeditor.data.fonts.FontStore
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences
import com.yuzlyn.mdeditor.data.settings.ReaderSettings
import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import com.yuzlyn.mdeditor.ui.component.pressRipple
import com.yuzlyn.mdeditor.ui.i18n.AppStrings
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.i18n.bookMessage
import com.yuzlyn.mdeditor.ui.i18n.label
import com.yuzlyn.mdeditor.ui.screen.SegmentedSettingRow
import com.yuzlyn.mdeditor.ui.screen.SettingPosition
import com.yuzlyn.mdeditor.ui.screen.settingSurface
import com.yuzlyn.mdeditor.ui.screen.toggleRow
import com.yuzlyn.mdeditor.ui.theme.AppChip
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import com.yuzlyn.mdeditor.ui.theme.AppSheet
import com.yuzlyn.mdeditor.ui.theme.AppSheetBody
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.AppText
import com.yuzlyn.mdeditor.ui.theme.AppTextButton
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.appNavigationBars
import com.yuzlyn.mdeditor.ui.theme.appNavigationBarsPadding
import com.yuzlyn.mdeditor.ui.theme.appScrollPadding
import com.yuzlyn.mdeditor.ui.theme.noteFontFamily
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiStepper
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.theme.MochiTheme

/**
 * 原生閱讀器。
 *
 * 這裡**不是**編輯器：打開的是書，底欄就只有閱讀需要的東西——目錄、主題、 排版（翻頁方式／行距／頁邊留白）、直排橫排、字級。沒有存檔、沒有 Markdown、
 * 沒有工具列，書的內容也不會被改寫。
 *
 * 版面是「一整頁書 + 兩層浮動控制列」，而且**控制列預設是收起來的**： 打開就是書頁，點一下中間才叫出上下的控制列。
 */
// `*IgnoringVisibility` 系列仍在 `ExperimentalLayoutApi` 下；正文高度必须用它
// 才不会跟着系统栏动画逐帧重排（原因见正文 `windowInsetsPadding` 那段注释）。
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaderScreen(
    uriString: String,
    displayName: String?,
    settings: ReaderSettings,
    language: AppLanguage,
    onChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onBack: () -> Unit,
    /** 每看了一小段就回報秒數；統計頁的「讀了多久」全靠它。 */
    onReading: (Long) -> Unit = {},
    /** 面板裡的「管理字型」跳到設定頁去匯入或刪除。 */
    onOpenFontSettings: () -> Unit = {},
    /** 查詞面板裡的「詞庫管理」跳到設定頁。 */
    onOpenDictionaries: () -> Unit = {},
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    // 跟隨系統時 language 是 SYSTEM，得先換算，否則中文書會走西文斷行。
    val chinese = language.resolved().let { it == AppLanguage.ZH_CN || it == AppLanguage.ZH_TW }
    val progressStore = remember { ReadingProgressStore(context) }
    var book by remember { mutableStateOf<Book?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var opening by remember { mutableStateOf(true) }
    var progressKey by remember { mutableStateOf<String?>(null) }

    // 載入中的兜底：`onLoaded` 由頁內腳本回呼，若某章腳本出錯就永遠收不到，
    // 使用者會卡在「正在開啟…」轉圈上。給一個上限，到點直接放行
    // （正文可能還沒排好，但至少不是無盡等待）。
    LaunchedEffect(opening) {
        if (!opening) return@LaunchedEffect
        delay(OPENING_WATCHDOG_MS)
        opening = false
    }

    if (book != null) ReadingTimer(onReading)

    var chapter by remember { mutableIntStateOf(0) }
    var anchor by remember { mutableStateOf<String?>(null) }
    // 只有「還原上次進度」的那一次載入要跳到中間，翻到別的章就該從頭。
    var pendingFraction by remember { mutableFloatStateOf(0f) }

    var page by remember { mutableIntStateOf(1) }
    var pages by remember { mutableIntStateOf(1) }
    var fraction by remember { mutableFloatStateOf(0f) }

    // 跳到別章（目錄、書內連結）：章都在同一份文件裡時，這只是把長條平移過去，
    // 不重載文件，所以不會閃、也不會卡。
    var locateChapter by remember { mutableIntStateOf(-1) }
    var locateFraction by remember { mutableFloatStateOf(0f) }
    var locateAnchor by remember { mutableStateOf<String?>(null) }
    var locateToken by remember { mutableIntStateOf(0) }

    // 預設不顯示控制列：打開就是書頁。
    var chromeVisible by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showThemes by remember { mutableStateOf(false) }
    var showLayout by remember { mutableStateOf(false) }
    var showFonts by remember { mutableStateOf(false) }

    // 長按選取：頁內腳本回報文字與矩形，選單與查詞面板都畫在這一層。
    var selection by remember { mutableStateOf<ReaderSelection?>(null) }
    val selectionController = remember { ReaderSelectionController() }
    var lookupText by remember { mutableStateOf<String?>(null) }
    // WebView 在視窗裡的位置：選單要貼著選取，不能假設書頁從 (0,0) 開始
    // （寬螢幕會限寬 840dp 並置中，左右兩側是底色）。
    var webOrigin by remember { mutableStateOf(Offset.Zero) }
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboard.current.nativeClipboard
    val toast = rememberMochiToastState()
    MochiToastHost(state = toast)
    val uiScope = rememberCoroutineScope()

    val theme = settings.theme
    val mode = settings.mode
    // 主題的顏色不再寫死在主題裡：由當下的莫奈配色派生，所以連它一起記進 key。
    val palettes = rememberReadingPalettes()
    val colors = palettes[theme] ?: ReadingColors.PAPER
    val fontCss = remember(settings.font) { ReaderFontCss.css(settings.font) }
    val style =
        remember(colors, settings, fontCss) {
            theme.style(
                colors = colors,
                textScale = settings.textScale,
                vertical = settings.vertical,
                margin = settings.margin,
                lineHeight = settings.lineHeight,
                mode = mode,
                cornerQuotes = settings.cornerQuotes,
                fontFamilyCss = fontCss,
            )
        }

    LaunchedEffect(uriString) {
        opening = true
        error = null
        runCatching {
                withContext(Dispatchers.IO) {
                    BookOpener.open(context, uriString.toUri(), displayName)
                }
            }
            .onSuccess { opened ->
                book = opened
                val key = progressStore.keyOf(opened)
                progressKey = key
                val saved = progressStore.load(key)
                if (saved != null && saved.chapter in 0 until opened.chapterCount) {
                    chapter = saved.chapter
                    anchor = saved.anchor
                    pendingFraction = saved.fraction
                }
            }
            .onFailure {
                // 資料層給的是錯誤碼，句子在這裡按語言組；不認得的例外用籠統那句。
                error = it.bookMessage(strings, strings.readerOpenFailed)
                // 只有失敗時才在這裡收掉載入中——成功時要等 WebView 首帧（见 `onLoaded`）。
                opening = false
            }
        // **成功時不在這裡把 `opening` 關掉。**
        //
        // 這裡只是「書檔解析完」，離「正文畫出來」還差：組 HTML、WebView 初始化、
        // 載入幾百 KB 的內嵌腳本、第一次分頁排版。這段時間若把載入中收掉，
        // 使用者看到的就是一片白——正是「打開書有一段白屏」。
        // 交給 `onLoaded`（頁內腳本跑完第一帧後回呼）才收，
        // 整段等待都有轉圈與「正在開啟…」頂著。
    }

    // 離開這一頁就存進度、關掉書（ZipFile / RandomAccessFile 都要放掉，
    // 不然下次開啟會卡檔案鎖）。
    val latestProgress by
        rememberUpdatedState(ReadingProgress(chapter = chapter, anchor = null, fraction = fraction))
    DisposableEffect(book) {
        val opened = book
        val key = progressKey
        onDispose {
            if (key != null) progressStore.save(key, latestProgress)
            opened?.let { runCatching { it.close() } }
        }
    }

    // 進度落盤：等翻頁停下來再寫，連續翻頁不會一直寫檔案。
    LaunchedEffect(progressKey, chapter, fraction) {
        val key = progressKey ?: return@LaunchedEffect
        delay(700)
        progressStore.save(key, latestProgress)
    }

    val current = book
    var contents by remember(current) { mutableStateOf<List<TocEntry>>(emptyList()) }
    LaunchedEffect(current) {
        if (current != null) contents = withContext(Dispatchers.IO) { current.toc }
    }

    val background = ComposeColor(0xFF000000L or (colors.background and 0xFFFFFF))

    fun persistNow() {
        val key = progressKey ?: return
        progressStore.save(key, ReadingProgress(chapter, null, fraction))
    }

    Box(modifier = Modifier.fillMaxSize().background(background)) {
        when {
            error != null ->
                ReaderMessage(
                    title = strings.readerOpenFailed,
                    body = error.orEmpty(),
                    onBack = onBack,
                )

            current == null ->
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        MochiProgressRing(progress = null)
                        Spacer(Modifier.height(Space.s200))
                        Text(
                            text = strings.readerOpening,
                            color = ComposeColor(colors.foreground),
                            style = MochiTheme.textStyles.bodyMedium,
                        )
                    }
                }
            else ->
                BookReaderView(
                    book = current,
                    chapter = chapter,
                    chapterCount = current.chapterCount,
                    anchor = anchor,
                    locateChapter = locateChapter,
                    locateFraction = locateFraction,
                    locateAnchor = locateAnchor,
                    locateToken = locateToken,
                    // 還原進度那次用 pendingFraction；之後換方向、換翻頁方式時
                    // 用當前位置，不然切一次設定就會被彈回章首。
                    initialFraction = if (pendingFraction > 0f) pendingFraction else fraction,
                    style = style,
                    onOpenChapter = { target, fragment ->
                        if (target in 0 until current.chapterCount) {
                            // 一律走 locate：目標章不在 DOM 裡時腳本會就地換內容，
                            // 就在當前章時只是重新定位，都不會重載文件。
                            locateChapter = target
                            locateFraction = 0f
                            locateAnchor = fragment
                            locateToken++
                        }
                    },
                    onProgress = { currentPage, total, _ ->
                        // JS 的頁碼是 0 基；顯示用 1 基。
                        page = currentPage + 1
                        pages = total
                    },
                    onLocation = { currentChapter, currentFraction ->
                        // 章是頁內換的，這裡只更新標題與進度，不重載。
                        chapter = currentChapter
                        fraction = currentFraction
                    },
                    onCenterTap = { chromeVisible = !chromeVisible },
                    onLoaded = {
                        opening = false
                        pendingFraction = 0f
                    },
                    // 選單要等放手才出現：手指還按著時浮在旁邊，會把拖曳事件搶走。
                    // 長按成立的那一刻先震一下，這是「選取開始」唯一的觸覺回饋。
                    onSelection = { picked -> selection = picked },
                    onSelectionStart = {
                        selection = null
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    selectionController = selectionController,
                    // 只讓書頁避開狀態列／導覽列，左右留白交給書自己的版面——
                    // 一旦在外層加水平內縮，翻頁看起來就會像「書在框裡滑」而不是整頁翻。
                    // 寬螢幕把 WebView 置中並限寬，背景仍鋪滿；JS 分頁會依實際 clientWidth 重排。
                    modifier =
                        Modifier.align(Alignment.TopCenter)
                            .widthIn(max = 840.dp)
                            .fillMaxSize()
                            // **必须用 `*IgnoringVisibility` 的 inset，不能用普通的。**
                            //
                            // 实测（`adb logcat -s ReaderLayout`）：打开任意面板时正文高度
                            // 会从 736 一格格涨到 752、关掉再一格格缩回去——正好 16px，
                            // 也就是导航栏那一截。原因是 Mochi 面板出现时会把导航栏隐藏，
                            // `WindowInsets.navigationBars` 随可见性从 16dp 变 0，
                            // 系统的栏位动画把这 16dp 摊成几百毫秒的渐变。
                            //
                            // 正文是 WebView，它内部挂了 `window.addEventListener('resize',
                            // relayout)`——高度哪怕只变 1px 也会整章重新分页。于是那 16dp
                            // 的渐变被放大成「每帧重排一次」：面板一开就卡，而且正文
                            // 页数在 627↔639 之间跳，使用者看到的就是「排版变了」。
                            //
                            // `*IgnoringVisibility` 返回的是**不考虑可见性**的固定尺寸：
                            // 导航栏藏起来它也照样占 16dp，正文高度因此恒定，
                            // 面板开关不会触发任何一次重排。Mochi 自己的面板内部就是这么取的
                            // （反编译里能看到 `getNavigationBarsIgnoringVisibility`），
                            // 这里跟它保持一致。
                            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                            .windowInsetsPadding(
                                WindowInsets.navigationBarsIgnoringVisibility.union(
                                    WindowInsets.appNavigationBars
                                )
                            )
                            .onGloballyPositioned { coordinates ->
                                webOrigin = coordinates.positionInWindow()
                            },
                )
        }

        // **書已解析、但正文還沒畫出來的這段，用指示層蓋住。**
        //
        // 沒有這層就是「打開書有一段白屏」：`current` 一到就切到 `BookReaderView`，
        // 可是那邊還要組 HTML、初始化 WebView、載入內嵌腳本、跑第一次分頁，
        // 中間那幾百毫秒 WebView 是一片空白，而上面那個轉圈已隨
        // `current == null` 分支一起消失。
        androidx.compose.animation.AnimatedVisibility(
            visible = opening && current != null,
            // 進場不要動畫（本來就在轉），退場走 fast 淡出，
            // 讓書頁是「透出來」而不是硬切。
            enter = androidx.compose.animation.EnterTransition.None,
            exit = androidx.compose.animation.fadeOut(AppMotion.fastEffects<Float>()),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Box(
                modifier = Modifier.fillMaxSize().background(background),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MochiProgressRing(progress = null)
                    Spacer(Modifier.height(Space.s200))
                    Text(
                        text = strings.readerOpening,
                        color = ComposeColor(colors.foreground),
                        style = MochiTheme.textStyles.bodyMedium,
                    )
                }
            }
        }

        ReaderBars(
            visible = chromeVisible && current != null,
            title =
                displayName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
                    ?: current?.metadata?.title.orEmpty(),
            subtitle = chapterTitle(contents, chapter, strings.readerChapter(chapter + 1)),
            onBack = {
                persistNow()
                onBack()
            },
        ) {
            ReaderBottomBar(
                strings = strings,
                settings = settings,
                mode = mode,
                chapter = chapter,
                chapterCount = current?.chapterCount ?: 1,
                page = page,
                pages = pages,
                fraction = fraction,
                onOpenToc = { showToc = true },
                onOpenThemes = { showThemes = true },
                onOpenLayout = { showLayout = true },
                onOpenFonts = { showFonts = true },
                onToggleVertical = { onChange { it.copy(vertical = !it.vertical) } },
                onTextScale = { delta -> onChange { it.copy(textScale = it.textScale + delta) } },
            )
        }

        // 選取選單：只畫在書頁之上，不佔版面。任何面板打開時先收起來，
        // 否則它會浮在 AppSheet 底下、看起來像卡住的殘影。
        val picked = selection
        if (
            picked != null &&
                lookupText == null &&
                !showToc &&
                !showThemes &&
                !showLayout &&
                !showFonts
        ) {
            ReaderSelectionMenu(
                selection = picked,
                origin = webOrigin,
                onClear = { selectionController.clear() },
                onCopy = {
                    // 選取文字可能超過腳本回報的 4000 字上限；複製要拿完整的那一份。
                    selectionController.readText { full ->
                        val value = full ?: picked.text
                        if (value.isNotEmpty()) {
                            clipboard.setPrimaryClip(ClipData.newPlainText(null, value))
                            uiScope.launch { toast.show(strings.copied) }
                        }
                        selectionController.clear()
                        selection = null
                    }
                },
                onSelectAll = { selectionController.selectAll() },
                onLookUp = { lookupText = picked.text },
            )
        }
    }

    // 查詞面板。`query` 是長按選到的原文；面板自己收成詞，再依書的語言猜預設分頁。
    lookupText?.let { text ->
        DictionaryLookupSheet(
            query = text,
            bookLanguage = current?.metadata?.language,
            onDismiss = { lookupText = null },
            onOpenDictionaries = {
                lookupText = null
                selectionController.clear()
                selection = null
                onOpenDictionaries()
            },
        )
    }

    if (showToc && current != null) {
        AppSheet(onDismiss = { showToc = false }) { tocSheetState ->
            // 面板本體走 AppSheetBody：它保證第一列退到面板上方 48dp 圓角內側。
            // 目錄本身是 LazyColumn，所以 scroll = false，避免與 verticalScroll 疊加。
            // 標題由 ReaderToc 自己畫（它會把「目錄」與「沒有目錄」用同一行交代），
            // 這裡傳 null，否則面板上會出現兩次同樣的標題。
            AppSheetBody(title = null, scroll = false) {
                ReaderToc(
                    toc = contents,
                    chapter = chapter,
                    emptyHint = strings.readerContents,
                    fallback = strings.readerChapter,
                    onPick = { entry ->
                        tocSheetState.hide()
                        if (entry.chapter in 0 until current.chapterCount) {
                            // 一律走 locate：目標章不在 DOM 裡時腳本會就地換內容，
                            // 就在當前章時只是重新定位，都不會重載文件。
                            locateChapter = entry.chapter
                            locateFraction = 0f
                            locateAnchor = entry.anchor
                            locateToken++
                        }
                    },
                )
            }
        }
    }

    if (showThemes) {
        AppSheet(onDismiss = { showThemes = false }) { themesSheetState ->
            // 標題由 ReaderThemePicker 自己畫，AppSheetBody 傳 null 避免重複。
            AppSheetBody(title = null) {
                ReaderThemePicker(
                    current = theme,
                    palettes = palettes,
                    chinese = chinese,
                    title = strings.theme,
                    onPick = { picked ->
                        themesSheetState.hide()
                        onChange { it.copy(theme = picked) }
                    },
                )
            }
        }
    }

    if (showFonts) {
        AppSheet(onDismiss = { showFonts = false }) { fontsSheetState ->
            // 標題與 `AppSheetBody` 都由 ReaderFontSheet 自己包（見該函式）。
            // 呼叫點**不要**再套一層 AppSheetBody：那是兩份 48dp 頂部內距，
            // 標題會被推到面板一半的位置。
            ReaderFontSheet(
                title = strings.font,
                current = settings.font,
                onPick = { fileName ->
                    fontsSheetState.hide()
                    onChange { it.copy(font = fileName) }
                },
                onOpenFontSettings = {
                    fontsSheetState.hide()
                    onOpenFontSettings()
                },
            )
        }
    }

    if (showLayout) {
        AppSheet(onDismiss = { showLayout = false }) {
            // 標題與 `AppSheetBody` 都由 ReaderLayoutSheet 自己包（見該函式）。
            ReaderLayoutSheet(strings, settings, pdf = false, onChange = onChange)
        }
    }
}

/** 目錄裡沒有這一章時退成「第 N 章」。 */
private fun chapterTitle(contents: List<TocEntry>, chapter: Int, fallback: String): String {
    val entry = contents.firstOrNull { it.chapter == chapter && it.anchor == null }
    return entry?.title?.takeIf { it.isNotBlank() } ?: fallback
}

@Composable
internal fun ReadingTimer(onReading: (Long) -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val record by rememberUpdatedState(onReading)
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(READ_TICK_MS)
                record(READ_TICK_MS / 1000)
            }
        }
    }
}

@Composable
internal fun BoxScope.ReaderBars(
    visible: Boolean,
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        // 進場走 default（full-screen 元素）、退場走 fast：先清場再回到書頁，
        // 和抽屜／多選頂欄同一套節奏；預設的 AnimatedVisibility 規格不在 motionScheme 上。
        enter =
            fadeIn(AppMotion.defaultSpatial<Float>()) +
                slideInVertically(
                    animationSpec = AppMotion.defaultSpatial<androidx.compose.ui.unit.IntOffset>()
                ) {
                    -it
                },
        exit =
            fadeOut(AppMotion.fastSpatial<Float>()) +
                slideOutVertically(
                    animationSpec = AppMotion.fastSpatial<androidx.compose.ui.unit.IntOffset>()
                ) {
                    -it
                },
        modifier = Modifier.align(Alignment.TopCenter),
    ) {
        ReaderTopBar(title, subtitle, onBack, actions)
    }

    AnimatedVisibility(
        visible = visible,
        enter =
            fadeIn(AppMotion.defaultSpatial<Float>()) +
                slideInVertically(
                    animationSpec = AppMotion.defaultSpatial<androidx.compose.ui.unit.IntOffset>()
                ) {
                    it
                },
        exit =
            fadeOut(AppMotion.fastSpatial<Float>()) +
                slideOutVertically(
                    animationSpec = AppMotion.fastSpatial<androidx.compose.ui.unit.IntOffset>()
                ) {
                    it
                },
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        bottomBar()
    }
}

@Composable
private fun ReaderTopBar(
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    actions: @Composable () -> Unit,
) {
    AppSurface(color = MochiTheme.colorScheme.surface.copy(alpha = 0.97f)) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    // 只保留下限，讓較大的系統字級能撐高頂欄，避免標題與副標題被裁切。
                    .heightIn(min = 56.dp)
                    .padding(end = Space.s100),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(Space.s700), contentAlignment = Alignment.Center) {
                BackNavigationIcon(onBack, LocalAppStrings.current.back)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MochiTheme.textStyles.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MochiTheme.textStyles.bodySmall,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            actions()
            Spacer(Modifier.width(Space.s200))
        }
    }
}

/**
 * 底欄的一個動作。
 *
 * 底欄項目數是固定的，但**標籤長度隨語言變**：法文「Mise en page」是中文「排版」的三倍寬， 英文「Layout」也不一樣。等分排法只要遇到最長的那種語言就會把最後一格擠出螢幕，
 * 所以這裡先能量到寬度，再決定誰留在底欄、誰收進「更多」。
 */
private sealed interface ReaderBarSlot {
    val label: String

    data class Action(val icon: String, override val label: String, val onClick: () -> Unit) :
        ReaderBarSlot

    /** 字號是 A−／A+ 兩枚按鈕並排，寬度是兩枚各取較寬者再加起來。 */
    data class TextScale(override val label: String) : ReaderBarSlot
}

/** 底欄一格的最小可點寬度：M3 的觸控目標是 48dp，比圖示本身寬。 */
private val BAR_SLOT_MIN_WIDTH = 48.dp

private fun measureLabelPx(measurer: TextMeasurer, text: String, style: TextStyle): Float =
    measurer
        .measure(text = AnnotatedString(text), style = style, softWrap = false, maxLines = 1)
        .size
        .width
        .toFloat()

/**
 * 一個動作實際佔多寬。
 *
 * 算法要和 [ReaderAction]／[ReaderTextAction] 的內距一致（`defaultMinSize(48dp)` ＋ 左右各
 * `Space.s50`）：改一邊就要改另一邊，不然量到的和畫出來的會差一截， 「明明算得下卻被擠出去」就是這樣來的。
 */
private fun ReaderBarSlot.widthPx(
    measurer: TextMeasurer,
    labelStyle: TextStyle,
    valueStyle: TextStyle,
    density: Density,
): Float =
    with(density) {
        val pad = (Space.s50 * 2).toPx()
        fun cell(label: String, style: TextStyle) =
            maxOf(BAR_SLOT_MIN_WIDTH.toPx(), measureLabelPx(measurer, label, style) + pad)
        when (this@widthPx) {
            is ReaderBarSlot.Action -> cell(label, labelStyle)
            is ReaderBarSlot.TextScale -> {
                // 兩枚按鈕之間還有 s50 的間距；label 比 A− 寬時以 label 為準。
                val minus = maxOf(cell("A−", valueStyle), cell(label, labelStyle))
                val plus = maxOf(cell("A+", valueStyle), cell(label, labelStyle))
                minus + plus + Space.s50.toPx()
            }
        }
    }

/**
 * 決定底欄留哪些、收哪些。
 *
 * 從**後面**開始收：字號在最右、也最寬，收掉它通常就夠了；目錄／主題／排版是用得最多的， 留到最後。至少留一格，否則底欄會只剩一個「更多」，反而更難用。
 */
private fun fitBarSlots(
    slots: List<ReaderBarSlot>,
    availablePx: Float,
    moreWidthPx: Float,
    widthOf: (ReaderBarSlot) -> Float,
): Pair<List<ReaderBarSlot>, List<ReaderBarSlot>> {
    val widths = slots.map(widthOf)
    val total = widths.sum()
    if (total <= availablePx) return slots to emptyList()
    var keep = slots.size
    var used = total
    while (keep > 1 && used + moreWidthPx > availablePx) {
        keep--
        used -= widths[keep]
    }
    return slots.take(keep) to slots.drop(keep)
}

@Composable
internal fun ReaderBottomBar(
    strings: AppStrings,
    settings: ReaderSettings,
    mode: ReaderMode,
    chapter: Int,
    chapterCount: Int,
    page: Int,
    pages: Int,
    fraction: Float,
    onOpenToc: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenLayout: () -> Unit,
    onOpenFonts: (() -> Unit)? = null,
    onToggleVertical: (() -> Unit)? = null,
    onTextScale: ((Int) -> Unit)? = null,
) {
    val fixedPages = onOpenFonts == null
    val total = chapterCount.coerceAtLeast(1)
    // 底欄放不下的動作；null 表示沒開「更多」。存的是當下那一組動作，
    // 這樣面板開著時切換語言或轉向也不會拿到另一組。
    var moreSheet by remember { mutableStateOf<List<ReaderBarSlot>?>(null) }

    AppSurface(color = MochiTheme.colorScheme.surface.copy(alpha = 0.98f)) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .appNavigationBarsPadding()
                    .padding(horizontal = Space.s200, vertical = Space.s150),
            verticalArrangement = Arrangement.spacedBy(Space.s125),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text =
                        if (fixedPages) strings.readerProgress(page, pages)
                        else strings.readerChapter(chapter + 1) + " / " + total,
                    style = MochiTheme.textStyles.labelMedium,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text =
                        if (fixedPages || mode.isScroll) {
                            "${(fraction.coerceIn(0f, 1f) * 100).roundToInt()}%"
                        } else {
                            strings.readerProgress(page, pages)
                        },
                    style = MochiTheme.textStyles.labelMedium,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
            MochiProgressBar(
                progress = (page.toFloat() / pages.coerceAtLeast(1)),
                modifier = Modifier.fillMaxWidth().height(3.dp),
            )
            // 先量再排：把六個動作需要的寬度加起來跟可用寬度比，放不下就把最後幾格
            // 收進右邊的「更多」。這樣任何一種語言都不會有一格被切在螢幕外。
            val measurer = rememberTextMeasurer()
            val labelStyle = MochiTheme.textStyles.labelSmall
            val valueStyle = MochiTheme.textStyles.titleMedium
            val density = LocalDensity.current
            val slots =
                listOf(
                    ReaderBarSlot.Action(AppIcons.List, strings.readerContents, onOpenToc),
                    ReaderBarSlot.Action(AppIcons.Palette, strings.theme, onOpenThemes),
                    ReaderBarSlot.Action(AppIcons.Tune, strings.readerLayout, onOpenLayout),
                ) +
                    if (onOpenFonts == null || onToggleVertical == null || onTextScale == null)
                        emptyList()
                    else
                        listOf(
                            ReaderBarSlot.Action(AppIcons.TextFields, strings.font, onOpenFonts),
                            ReaderBarSlot.Action(
                                AppIcons.SwapHoriz,
                                if (settings.vertical) strings.horizontalLayout
                                else strings.verticalLayoutLabel,
                                onToggleVertical,
                            ),
                            ReaderBarSlot.TextScale(strings.readerFontSize),
                        )
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val widthOf: (ReaderBarSlot) -> Float = {
                    it.widthPx(measurer, labelStyle, valueStyle, density)
                }
                val moreWidth =
                    ReaderBarSlot.Action(AppIcons.MoreVert, strings.more) {}
                        .widthPx(measurer, labelStyle, valueStyle, density)
                val (visible, overflow) =
                    fitBarSlots(
                        slots = slots,
                        availablePx = constraints.maxWidth.toFloat(),
                        moreWidthPx = moreWidth,
                        widthOf = widthOf,
                    )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    visible.forEach { slot ->
                        when (slot) {
                            is ReaderBarSlot.Action ->
                                ReaderAction(
                                    icon = slot.icon,
                                    label = slot.label,
                                    onClick = slot.onClick,
                                )
                            is ReaderBarSlot.TextScale ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Space.s50),
                                ) {
                                    ReaderTextAction(
                                        text = "A−",
                                        label = strings.readerFontSize,
                                        enabled =
                                            settings.textScale >
                                                AppSettingsPreferences.MIN_TEXT_SCALE,
                                        onClick = {
                                            onTextScale?.invoke(
                                                -AppSettingsPreferences.TEXT_SCALE_STEP
                                            )
                                        },
                                    )
                                    ReaderTextAction(
                                        text = "A+",
                                        label = "${settings.textScale}%",
                                        enabled =
                                            settings.textScale <
                                                AppSettingsPreferences.MAX_TEXT_SCALE,
                                        onClick = {
                                            onTextScale?.invoke(
                                                AppSettingsPreferences.TEXT_SCALE_STEP
                                            )
                                        },
                                    )
                                }
                        }
                    }
                    if (overflow.isNotEmpty()) {
                        ReaderAction(
                            icon = AppIcons.MoreVert,
                            label = strings.more,
                            onClick = { moreSheet = overflow },
                        )
                    }
                }
            }
        }
    }

    if (moreSheet != null) {
        var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
        AppSheet(
            onDismiss = {
                moreSheet = null
                pendingAction?.invoke()
            }
        ) { moreSheetState ->
            ReaderMoreSheet(
                strings = strings,
                slots = moreSheet.orEmpty(),
                textScale = settings.textScale,
                onAction = { action ->
                    if (moreSheetState.isVisible) {
                        pendingAction = action
                        moreSheetState.hide()
                    }
                },
                onTextScale = { onTextScale?.invoke(it) },
            )
        }
    }
}

/**
 * 字型面板：系統字型 + 使用者匯入的字型，點一列就換。
 *
 * 選擇只套用到本書目前的排版方向。 匯入與刪除留在設定頁（見 FontSettingsScreen），面板只負責挑。
 *
 * **本函式自己包 `AppSheetBody`（含標題與捲動），呼叫點不要再包一層。** 這一組面板的兩種寫法（自己包 vs 呼叫點包）混得很容易出錯： 兩邊都包就是兩份 48dp
 * 頂部內距，標題會被推到面板一半的位置。
 */
@Composable
private fun ReaderFontSheet(
    title: String,
    current: String,
    onPick: (String) -> Unit,
    onOpenFontSettings: () -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val fonts = remember { FontStore.list(context) }
    // 字型較多或可用高度較小時，讓整份清單都能捲到（AppSheetBody 內建 verticalScroll）。
    AppSheetBody(title = title) {
        ReaderFontRow(
            label = strings.systemFont,
            selected = current == FontStore.SYSTEM || current.isBlank(),
            family = null,
            onClick = { onPick(FontStore.SYSTEM) },
        )
        fonts.forEach { font ->
            ReaderFontRow(
                label = font.displayName,
                selected = current == font.fileName,
                family = noteFontFamily(font.fileName),
                onClick = { onPick(font.fileName) },
            )
        }
        AppTextButton(onClick = onOpenFontSettings) {
            MochiIonicon(
                name = AppIcons.Settings,
                contentDescription = null,
                modifier = Modifier.size(Space.s250),
            )
            Spacer(Modifier.size(Space.s100))
            Text(strings.fontImport)
        }
    }
}

@Composable
private fun ReaderFontRow(
    label: String,
    selected: Boolean,
    family: FontFamily?,
    onClick: () -> Unit,
) {
    // 裸 `clickable` 用的是 Compose 預設 indication（一整塊平的黑色矩形），
    // 跟 App 其他地方一律 Mochi 的按壓語義衝突。走 `MochiListRow`：列高、左側
    // checkbox 的位置、按壓回饋全部由 Mochi 決定，整列仍是同一個可點區域。
    MochiListRow(
        title = label,
        onClick = onClick,
        leading = { MochiCheckbox(checked = selected, onCheckedChange = null) },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ReaderAction(icon: String, label: String, onClick: () -> Unit) {
    // 底欄的每一格都是按鈕：用 Mochi 的頂欄圖示鈕（44dp 圓鈕），
    // 而不是自繪 Column + 預設 indication。圖示與說明文字疊在同一個內容槽裡，
    // 語義（contentDescription）仍由 `MochiBarIconButton` 的參數帶進去。
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        MochiIconButton(
            onClick = onClick,
            // Mochi 的頂欄圖示鈕是 44dp 圓鈕；它的 `navId` 是給共享頂欄轉場用的，
            // 不是無障礙文字，所以說明改用 `semantics` 掛在 modifier 上。
            modifier = Modifier.semantics { contentDescription = label },
            colors = MochiButtonDefaults.barColors(),
            size = MochiButtonDefaults.BarItemSize,
        ) {
            MochiIonicon(
                name = icon,
                contentDescription = null,
                tint = MochiTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = label,
            style = MochiTheme.textStyles.labelSmall,
            color = MochiTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun ReaderTextAction(text: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    // A−／A+ 也是按鈕：`MochiButton` 的 Text 樣式，禁用時由元件自己降透明度
    // 並停止播放按壓動畫（自繪的 `clickable(enabled = false)` 做不到這件事）。
    MochiButton(
        cornerRadius = Space.s125,
        onClick = onClick,
        enabled = enabled,
        style = MochiButtonStyle.Text,
        contentPadding = PaddingValues(horizontal = Space.s100, vertical = Space.s50),
        minHeight = Space.s600,
        content = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // 大字那行是「A−」／「A+」本身，小字那行才是它的说明（字号／百分比）。
                // 两行都要画：只剩小字的话，按钮上根本看不出在干什么。
                AppText(
                    text = text,
                    style = MochiTheme.textStyles.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MochiTheme.colorScheme.onSurface,
                )
                Text(
                    text = label,
                    style = MochiTheme.textStyles.labelSmall,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        },
    )
}

/**
 * 「更多」面板：底欄放不下的動作收到這裡。
 *
 * 用 sheet 而不是下拉選單——這裡是設定性質的內容（字號還要連續點幾下）， M3 把 sheet 定位給次要任務與設定，下拉選單則留給短清單的一次性選擇。
 * 每一列沿用底欄那一格的名字，不另外造詞，換語言時也不會多一份要翻譯的字串。
 */
@Composable
private fun ReaderMoreSheet(
    strings: AppStrings,
    slots: List<ReaderBarSlot>,
    textScale: Int,
    onAction: (() -> Unit) -> Unit,
    onTextScale: (Int) -> Unit,
) {
    // 同 ReaderFontSheet：本函式自己包 AppSheetBody（含 48dp 頂部內距與捲動），
    // 呼叫點不要再包。原本這裡是 `Column(navigationBarsPadding().padding(bottom))`，
    // 第一行落在面板 y = 0，會同時被 48dp 圓角裁掉、又壓在抓握條底下。
    AppSheetBody(title = strings.more, titleStyle = MochiTheme.textStyles.titleMedium) {
        slots.forEach { slot ->
            when (slot) {
                is ReaderBarSlot.Action ->
                    MochiListRow(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            // 先關面板再開下一個：兩個 sheet 疊在一起會互相搶返回鍵。
                            onAction(slot.onClick)
                        },
                        leading = {
                            MochiIonicon(
                                name = slot.icon,
                                contentDescription = null,
                                tint = MochiTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        title = slot.label,
                    )

                is ReaderBarSlot.TextScale ->
                    MochiListRow(
                        leading = {
                            MochiIonicon(
                                name = AppIcons.TextFields,
                                contentDescription = null,
                                tint = MochiTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ReaderTextAction(
                                    text = "A−",
                                    label = strings.readerFontSize,
                                    enabled = textScale > AppSettingsPreferences.MIN_TEXT_SCALE,
                                    onClick = {
                                        onTextScale(-AppSettingsPreferences.TEXT_SCALE_STEP)
                                    },
                                )
                                ReaderTextAction(
                                    text = "A+",
                                    label = "$textScale%",
                                    enabled = textScale < AppSettingsPreferences.MAX_TEXT_SCALE,
                                    onClick = {
                                        onTextScale(AppSettingsPreferences.TEXT_SCALE_STEP)
                                    },
                                )
                            }
                        },
                        subtitle = "$textScale%",
                        title = slot.label,
                    )
            }
        }
    }
}

/** 目錄面板。 */
@Composable
internal fun ReaderToc(
    toc: List<TocEntry>,
    chapter: Int,
    emptyHint: String,
    fallback: (Int) -> String,
    onPick: (TocEntry) -> Unit,
    initialIndex: Int = 0,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = emptyHint,
            style = MochiTheme.textStyles.titleMedium,
            modifier = Modifier.padding(Space.s200),
        )
        if (toc.isEmpty()) {
            Text(
                text = "—",
                style = MochiTheme.textStyles.bodyMedium,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.s200, vertical = Space.s100),
            )
        } else {
            LazyColumn(
                state = rememberLazyListState(initialIndex),
                contentPadding = appScrollPadding(bottom = Space.s300),
            ) {
                itemsIndexed(toc) { _, entry ->
                    val selected = entry.chapter == chapter && entry.anchor == null
                    // 目錄的每一列都是按鈕：走 MochiListRow，不要自繪 Row + 裸 clickable
                    // （預設 indication 會是一整塊平的黑色矩形，跟其他列完全不同語義）。
                    MochiListRow(
                        title =
                            entry.title.takeIf { it.isNotBlank() } ?: fallback(entry.chapter + 1),
                        onClick = { onPick(entry) },
                        modifier =
                            Modifier.fillMaxWidth()
                                .padding(start = (entry.depth.coerceIn(0, 4) * 16).dp),
                        leading =
                            if (selected) {
                                { MochiIonicon(name = AppIcons.Check, contentDescription = null) }
                            } else {
                                null
                            },
                    )
                }
            }
        }
    }
}

@Composable
internal fun ReaderThemePicker(
    current: ReadingTheme,
    palettes: Map<ReadingTheme, ReadingColors>,
    chinese: Boolean,
    title: String,
    onPick: (ReadingTheme) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = Space.s200, vertical = Space.s200)) {
        Text(text = title, style = MochiTheme.textStyles.titleMedium)
        Spacer(Modifier.height(Space.s200))
        // 六套排成 3×2，不是一列六個。
        // 360dp 的手機扣掉邊距只剩 328dp，一列六個的話每個不到 46dp，
        // 名字會被壓成「素…」；兩列三個，圓點才留得住 52dp。
        ReadingTheme.entries.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.s150),
            ) {
                row.forEach { theme ->
                    ThemeSwatch(
                        theme = theme,
                        colors = palettes[theme] ?: ReadingColors.PAPER,
                        selected = theme == current,
                        chinese = chinese,
                        onPick = onPick,
                        modifier = Modifier.weight(1f),
                    )
                }
                // 最後一行不滿三個時補等重的空白，圓點才不會被拉寬、和上一行對不齊。
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(Space.s200))
    }
}

/**
 * 一個主題圓點。
 *
 * 底紙、正文、波紋全部跟著莫奈配色走：圓點畫的就是「選了以後書長什麼樣」， 不是另一套示意色。所以換壁紙之後，這裡六顆會一起換色——它們本來就同源。
 */
@Composable
private fun ThemeSwatch(
    theme: ReadingTheme,
    colors: ReadingColors,
    selected: Boolean,
    chinese: Boolean,
    onPick: (ReadingTheme) -> Unit,
    modifier: Modifier = Modifier,
) {
    val paper = ComposeColor(0xFF000000L or (colors.background and 0xFFFFFF))
    val ink = ComposeColor(0xFF000000L or (colors.foreground and 0xFFFFFF))
    // 「預設」的底紙就是 App 的底，和面板同色，只靠邊框會看不出那是一顆圓。
    // 給它一圈主色，順便說明「這個是跟著主色走的」。
    val ring =
        if (selected || theme == ReadingTheme.DEFAULT) {
            MochiTheme.colorScheme.primary
        } else {
            MochiTheme.colorScheme.outlineVariant
        }
    val rowInteraction = remember { MutableInteractionSource() }
    // 波紋的圓角要跟著**看得見的形狀**：這一格是 52dp 的圓點 + 下面一行名字，
    // 不是長條。整格用 12dp 圓角時，按住會在圓點四角冒出一圈方形遮罩；
    // 改成膠囊（`percent = 50`）後，遮罩在圓點處收成圓、在名字那一行收成膠囊，
    // 與格子的輪廓一致（docs/CONVENTIONS.md 第 12.4 節「形狀一致」）。
    val cellShape = MochiCapsule
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            modifier
                // 圓點與文字共用一個 selectable 和一組回縮／圓角波紋，
                // 點文字也有反饋，且不會在圓點內再疊第二套動畫。
                .pressRipple(interactionSource = rowInteraction, shape = cellShape)
                // 用 selectable 而不是 clickable：這是單選，TalkBack 要能唸出「已選中」。
                .selectable(
                    selected = selected,
                    interactionSource = rowInteraction,
                    indication = null,
                    role = Role.RadioButton,
                ) {
                    onPick(theme)
                }
                .padding(vertical = Space.s50),
    ) {
        Box(
            modifier =
                Modifier.size(52.dp)
                    .clip(CircleShape)
                    // 語意與點擊都交給外面那一列，TalkBack 只唸一次。
                    .clearAndSetSemantics {}
                    .background(paper, CircleShape)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = ring,
                        shape = CircleShape,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "文", color = ink, style = MochiTheme.textStyles.titleMedium)
        }
        Spacer(Modifier.height(Space.s75))
        Text(
            text = theme.label(LocalAppStrings.current),
            style = MochiTheme.textStyles.labelSmall,
            color =
                if (selected) MochiTheme.colorScheme.primary
                else MochiTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 排版面板：翻頁方式、行距、頁邊留白、直角引號。
 *
 * 這幾項是「同一本書、同一個字級下，看起來還是差很多」的主因， 所以跟主題分開——主題是配色，這裡是版面本身。
 *
 * **本函式自己包 `AppSheetBody`，呼叫點不要再包一層。**（同 [ReaderFontSheet]）
 */
@Composable
internal fun ReaderLayoutSheet(
    strings: AppStrings,
    settings: ReaderSettings,
    pdf: Boolean,
    onChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
) {
    AppSheetBody(
        title = strings.readerLayout,
        // 排版面板的標題本來就是 titleMedium，間距也比其他面板鬆一級。
        titleStyle = MochiTheme.textStyles.titleMedium,
        spacing = Space.s200,
    ) {
        ReaderLayoutControls(strings, settings, pdf, onChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReaderLayoutControls(
    strings: AppStrings,
    settings: ReaderSettings,
    pdf: Boolean,
    onChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
) {
    fun onMode(mode: ReaderMode) = onChange { it.copy(mode = mode) }
    val middle = SettingPosition(first = false, last = false)
    val last = SettingPosition(first = false)
    Column(verticalArrangement = Arrangement.spacedBy(Space.s25)) {
        // 模式名稱會隨語言與字級變長，放不下時換行，避免選項被裁掉。
        FlowRow(
            modifier =
                Modifier.fillMaxWidth()
                    .settingSurface(SettingPosition(last = false))
                    .padding(horizontal = Space.s200, vertical = Space.s150),
            horizontalArrangement = Arrangement.spacedBy(Space.s100),
            verticalArrangement = Arrangement.spacedBy(Space.s100),
        ) {
            AppChip(
                selected = settings.mode == ReaderMode.PAGED,
                onClick = { onMode(ReaderMode.PAGED) },
                label = strings.readerModePaged,
            )
            // 直排的內容在橫向上展開，豎著滾沒有可滾的餘量，所以不提供這一檔。
            if (!settings.vertical) {
                AppChip(
                    selected = settings.mode == ReaderMode.SCROLL_VERTICAL,
                    onClick = { onMode(ReaderMode.SCROLL_VERTICAL) },
                    label = strings.readerModeScrollVertical,
                )
            }
            AppChip(
                selected = settings.mode == ReaderMode.SCROLL_HORIZONTAL,
                onClick = { onMode(ReaderMode.SCROLL_HORIZONTAL) },
                label = strings.readerModeScrollHorizontal,
            )
        }
        if (pdf)
            AnimatedVisibility(
                visible = settings.mode != ReaderMode.SCROLL_VERTICAL,
                enter =
                    fadeIn(AppMotion.defaultEffects()) +
                        expandVertically(AppMotion.defaultSpatial()),
                exit = fadeOut(AppMotion.fastEffects()) + shrinkVertically(AppMotion.fastSpatial()),
            ) {
                SegmentedSettingRow(
                    middle,
                    toggleRow(null, strings.pdfRightToLeft, settings.pdfRightToLeft) { rtl ->
                        onChange { it.copy(pdfRightToLeft = rtl) }
                    },
                )
            }
        if (!pdf)
            MochiListRow(
                title = strings.readerLineHeight,
                modifier = Modifier.settingSurface(middle),
                trailing = {
                    MochiStepper(
                        modifier =
                            Modifier.semantics { contentDescription = strings.readerLineHeight },
                        value = settings.lineHeightTenths,
                        range =
                            AppSettingsPreferences.MIN_LINE_HEIGHT_TENTHS..AppSettingsPreferences
                                    .MAX_LINE_HEIGHT_TENTHS,
                        step = AppSettingsPreferences.LINE_HEIGHT_STEP,
                        format = { (it / 10f).toString() },
                        onValueChange = { value ->
                            val delta = value - settings.lineHeightTenths
                            onChange { it.copy(lineHeightTenths = it.lineHeightTenths + delta) }
                        },
                    )
                },
            )
        MochiListRow(
            title = strings.readerMargin,
            modifier = Modifier.settingSurface(if (pdf) last else middle),
            trailing = {
                MochiStepper(
                    modifier = Modifier.semantics { contentDescription = strings.readerMargin },
                    value = settings.margin,
                    range = AppSettingsPreferences.marginRange(pdf),
                    step = AppSettingsPreferences.MARGIN_STEP,
                    onValueChange = { value ->
                        val delta = value - settings.margin
                        onChange { it.copy(margin = it.margin + delta) }
                    },
                )
            },
        )
        if (!pdf)
            SegmentedSettingRow(
                last,
                toggleRow(null, strings.readerCornerQuotes, settings.cornerQuotes) { enabled ->
                    onChange { it.copy(cornerQuotes = enabled) }
                },
            )
    }
}

@Composable
internal fun ReaderMessage(title: String, body: String, onBack: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(Space.s300),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = MochiTheme.textStyles.titleMedium,
                color = MochiTheme.colorScheme.error,
            )
            Spacer(Modifier.height(Space.s150))
            AppText(
                text = body,
                style = MochiTheme.textStyles.bodyMedium,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Space.s300))
            MochiIconButton(style = MochiButtonStyle.Text, onClick = onBack) {
                MochiIonicon(name = AppIcons.ArrowBack, contentDescription = null)
            }
        }
    }
}

/**
 * 閱讀計時的節拍。
 *
 * 5 秒一次：夠細到「翻兩頁就走」也記得到，又不會讓統計檔一天多出幾千行 （同一天同一本書本來就會累加成一行，這裡只是控制寫入頻率）。
 */
private const val READ_TICK_MS = 5_000L

/**
 * 「正在開啟…」最多顯示多久（毫秒）。
 *
 * [ReaderScreen] 等到頁內腳本回呼 onReady 才收掉載入中（見 onLoaded）—— 這樣白屏那段也有轉圈頂著。但腳本一旦出錯（書檔壞章、內嵌 JS 例外），
 * 那個回呼永遠不會來，畫面就會停在轉圈。這個上限是兜底： 到點無條件放行，寧可看到半成品也不要無限等待。
 */
private const val OPENING_WATCHDOG_MS = 8_000L
