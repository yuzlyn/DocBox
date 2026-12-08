package com.yuzlyn.mdeditor.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.basic.MochiSheet
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.AppSurfaceFill
import com.yuzlyn.mdeditor.ui.theme.contentColorFor
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.MochiToastState
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.rememberMochiSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.book.Book
import com.yuzlyn.mdeditor.data.book.BookOpener
import com.yuzlyn.mdeditor.data.book.ReaderFontCss
import com.yuzlyn.mdeditor.data.book.ReaderMode
import com.yuzlyn.mdeditor.data.book.ReadingProgress
import com.yuzlyn.mdeditor.data.book.ReadingProgressStore
import com.yuzlyn.mdeditor.data.book.ReadingColors
import com.yuzlyn.mdeditor.data.book.ReadingTheme
import com.yuzlyn.mdeditor.data.book.TocEntry
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences
import com.yuzlyn.mdeditor.ui.i18n.AppStrings
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.i18n.bookMessage
import com.yuzlyn.mdeditor.ui.i18n.label
import com.yuzlyn.mdeditor.data.fonts.FontStore
import com.yuzlyn.mdeditor.ui.component.pressRipple
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.noteFontFamily
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.yuzlyn.mdeditor.ui.theme.AppChip
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import com.yuzlyn.mdeditor.ui.theme.rememberAppSnackbarHostState
import com.yuzlyn.mdeditor.ui.theme.AppSnackbarHost
import com.yuzlyn.mdeditor.ui.theme.AppSheetBody
import com.yuzlyn.mdeditor.ui.theme.AppText

/**
 * 原生閱讀器。
 *
 * 這裡**不是**編輯器：打開的是書，底欄就只有閱讀需要的東西——目錄、主題、
 * 排版（翻頁方式／行距／頁邊留白）、直排橫排、字級。沒有存檔、沒有 Markdown、
 * 沒有工具列，書的內容也不會被改寫。
 *
 * 版面是「一整頁書 + 兩層浮動控制列」，而且**控制列預設是收起來的**：
 * 打開就是書頁，點一下中間才叫出上下的控制列。
 */
@Composable
fun ReaderScreen(
    uriString: String,
    displayName: String?,
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    onBack: () -> Unit,
    /** 每看了一小段就回報秒數；統計頁的「讀了多久」全靠它。 */
    onReading: (Long) -> Unit = {},
    /** 面板裡的「管理字型」跳到設定頁去匯入或刪除。 */
    onOpenFontSettings: () -> Unit = {},
    /** 查詞面板裡的「詞庫管理」跳到設定頁。 */
    onOpenDictionaries: () -> Unit = {}
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    // 書頁本身不參與動效，只有上下兩條控制列會進出；兩條都吃同一組
    // effects/spatial 規格，否則同一手勢叫出來的控制列會一快一慢。
    val motion = MochiTheme.motionScheme
    // 跟隨系統時 settings.language 是 SYSTEM，得先換算，否則中文書會走西文斷行。
    val chinese = settings.language.resolved().let {
        it == AppLanguage.ZH_CN || it == AppLanguage.ZH_TW
    }
    val progressStore = remember { ReadingProgressStore(context) }
    // 統計計時用：只在畫面真的在前景時累加。若只開一個 while + delay，
    // 切到背景、鎖屏的時間也會被算成閱讀——睡一覺起來就「讀了八小時」。
    val screenLifecycle = LocalLifecycleOwner.current.lifecycle

    var book by remember { mutableStateOf<Book?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var opening by remember { mutableStateOf(true) }
    var progressKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(book == null) {
        if (book == null) return@LaunchedEffect
        screenLifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(READ_TICK_MS)
                onReading(READ_TICK_MS / 1000)
            }
        }
    }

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
    // WebView 在根容器裡的位置與大小：選單要貼著選取，不能假設書頁從 (0,0) 開始
    // （寬螢幕會限寬 840dp 並置中，左右兩側是底色）。
    var webOrigin by remember { mutableStateOf(Offset.Zero) }
    var webSize by remember { mutableStateOf(IntSize.Zero) }
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val snackbar = rememberAppSnackbarHostState()
    val uiScope = rememberCoroutineScope()
    val density = LocalDensity.current
    // 選單的 y 上限要扣掉狀態列；WebView 自己已經吃了 statusBars，這裡取的是同一份值。
    val statusTopPx = WindowInsets.statusBars.getTop(density)

    val theme = settings.readingTheme
    val mode = settings.readingMode
    // 主題的顏色不再寫死在主題裡：由當下的莫奈配色派生，所以連它一起記進 key。
    val palettes = rememberReadingPalettes()
    val colors = palettes[theme] ?: ReadingColors.PAPER
    val fontCss = remember(settings.readerFont) { ReaderFontCss.css(settings.readerFont) }
    val style = remember(
        colors,
        settings.readerVertical,
        settings.readerTextScale,
        settings.readerMargin,
        settings.readerLineHeightTenths,
        settings.readerCornerQuotes,
        mode,
        fontCss
    ) {
        theme.style(
            colors = colors,
            textScale = settings.readerTextScale,
            vertical = settings.readerVertical,
            margin = settings.readerMargin,
            lineHeight = settings.readingLineHeight,
            mode = mode,
            cornerQuotes = settings.readerCornerQuotes,
            fontFamilyCss = fontCss
        )
    }

    LaunchedEffect(uriString) {
        opening = true
        error = null
        runCatching {
            withContext(Dispatchers.IO) {
                BookOpener.open(context, uriString.toUri(), displayName)
            }
        }.onSuccess { opened ->
            book = opened
            val key = progressStore.keyOf(opened)
            progressKey = key
            val saved = progressStore.load(key)
            if (saved != null && saved.chapter in 0 until opened.chapterCount) {
                chapter = saved.chapter
                anchor = saved.anchor
                pendingFraction = saved.fraction
            }
        }.onFailure {
            // 資料層給的是錯誤碼，句子在這裡按語言組；不認得的例外用籠統那句。
            error = it.bookMessage(strings, strings.readerOpenFailed)
        }
        opening = false
    }

    // 離開這一頁就存進度、關掉書（ZipFile / RandomAccessFile 都要放掉，
    // 不然下次開啟會卡檔案鎖）。
    val latestProgress by rememberUpdatedState(
        ReadingProgress(chapter = chapter, anchor = null, fraction = fraction)
    )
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

    val background = ComposeColor(0xFF000000L or (colors.background and 0xFFFFFF))

    fun persistNow() {
        val key = progressKey ?: return
        progressStore.save(key, ReadingProgress(chapter, null, fraction))
    }

    // 直排閱讀時，把左右邊緣排除出系統的返回手勢區。
    //
    // 這台機器是手勢導航（`navigation_mode=2`，API 37）：從螢幕左右邊緣往內滑
    // ＝系統返回。直排模式下正文本來就橫向展開、手指常常從邊緣起滑，
    // 於是「想滑內容」變成「退出到書庫」。
    //
    // 這**不是** Compose 手勢、也不是 `MochiNavHost` 的 `fullSwipeBack`：
    // 系統在應用收到事件之前就接管了，任何 `pointerInput` 攔截都拿不到它
    // （早先用 `awaitEachGesture` + `consume()` 就是這樣失敗的——擋不住退出，
    // 反而把 WebView 的滑動也吃掉了，變成「滑不動」）。
    //
    // 用 `View.setSystemGestureExclusionRects` 在**視窗層**設定排除區，
    // 而不是 `Modifier.systemGestureExclusion`（後者對同一節點是「後者取代前者」，
    // 左右兩條串起來只剩一條生效；而且 WebView 不一定採納 Compose 節點上的設定）。
    //
    // **但光設排除區還不夠**：官方文件寫明
    // 「the system will put a limit of **200dp on the vertical extent** of the
    //  exclusions it takes into account. The limit does not apply while the
    //  navigation bar is stickily hidden.」
    // 實測也印證了：請求整條邊，系統只給底部 `(0,1776,72,2376)`——正好 200dp。
    //
    // 所以直排時一併進入 **immersive sticky**（把系統列黏性隱藏）：
    // 限制一解除，整條邊才真的排除得掉。橫排閱讀不需要，退出時立刻還原。
    //
    // 只在直排時做：橫排閱讀沒有「要滑內容」的需求，不必侵占系統手勢區，
    // 也不該無故把系統列藏起來。
    val readerWindowView = LocalView.current
    val edgeDensity = LocalDensity.current
    val exclusionDp = EDGE_EXCLUSION_DP
    androidx.compose.runtime.LaunchedEffect(
        readerWindowView,
        settings.readerVertical,
        exclusionDp
    ) {
        // 先等一帧：`LaunchedEffect` 首次执行时布局往往还没落定，
        // 立刻设排除区可能被随后的测量覆盖掉。
        kotlinx.coroutines.android.awaitFrame()
        // 先清空：换书、切直排/横排时都要重设，否则旧书的排除区会残留。
        setExclusionRects(readerWindowView, emptyList())
        if (settings.readerVertical) {
            val edgePx = with(edgeDensity) { exclusionDp.dp.toPx() }.toInt()
            // 高度用 `displayMetrics`（整块屏幕），与排版进度无关。
            val metrics = readerWindowView.resources.displayMetrics
            val h = metrics.heightPixels
            val w = metrics.widthPixels
            if (h > 0 && w > 0) {
                // 设在 `rootView` 上：系统读的是窗口层 view 的排除区。
                setExclusionRects(
                    readerWindowView,
                    listOf(
                        android.graphics.Rect(0, 0, edgePx, h),
                        android.graphics.Rect(w - edgePx, 0, w, h)
                    )
                )
            }
        }
    }

    // 離開這一頁時把排除區清掉。
    // 必須是獨立的 `DisposableEffect`（不能塞進上面的 `LaunchedEffect` 裡）——
    // `LaunchedEffect` 的 block 是掛起協程，不是 @Composable 作用域。
    //
    // 清的是 `rootView`（上面设排除区用的就是这个），不是 `readerWindowView`：
    // 两个不是同一个 view，清错了等于没清，排除区会残留到后续页面、
    // 让那些页面的边缘返回也失效。
    androidx.compose.runtime.DisposableEffect(readerWindowView) {
        onDispose {
            setExclusionRects(readerWindowView, emptyList())
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            // **只吞掉「從左右邊緣 24dp 內起手」的橫向拖曳。**
            //
            // 為什麼需要這層，即使已經設了 `systemGestureExclusionRects`：
            // 排除區管得住**系統**的邊緣返回，但管不住 `MochiNavHost` 內建的
            // `fullSwipeBack`——那是 Compose 手勢，掛在每一個 entry 上，
            // 而且 Mochi 沒給「單頁關掉它」的開關。
            //
            // 為什麼筆記頁沒事、只有書有事：筆記的內容全在 Compose 裡，
            // 排除區一讓位就自然有效；書的內容是 WebView（Android View），
            // 宿主的 `fullSwipeBack` 掛在它外層的 Compose 節點上，照樣收得到邊緣滑動。
            //
            // **必須用 `Main` pass，不能用 `Initial`**：
            // `fullSwipeBack` 的迴圈裡有 `change.isConsumed` 判斷，被標記為已消費的
            // 事件它會跳過。而 `Initial` 是從父到子傳遞——宿主先拿到，此時還沒被
            // 標記，於是它照樣開始返回手勢；輪到這裡才 consume 已經來不及。
            // `Main` 是從子到父，這裡先標記，宿主那一輪就會跳過。
            //
            // 為什麼不會像更早那版那樣「滑不動」：那版從 `awaitFirstDown` 起整段接管，
            // 等於把整屏手勢都吃掉；這版只在「起手在邊緣 24dp 內且方向以橫向為主」
            // 時才 consume，中間區域、縱向滾動、點按一律不碰，WebView 完全不受影響。
            .then(
                if (settings.readerVertical) {
                    val edgePx = with(edgeDensity) { exclusionDp.dp.toPx() }
                    val slop = with(edgeDensity) { 8.dp.toPx() }
                    Modifier.pointerInput(edgePx) {
                        awaitPointerEventScope {
                            while (true) {
                                val down = awaitPointerEvent(PointerEventPass.Main)
                                val first = down.changes.firstOrNull() ?: continue
                                if (!first.pressed) continue
                                // 起手不在邊緣就完全不介入（continue 會繼續等下一輪）。
                                val x0 = first.position.x
                                val atEdge = x0 <= edgePx || x0 >= size.width - edgePx
                                if (!atEdge) continue

                                var decided = false
                                var swallow = false
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val ch = event.changes.firstOrNull { it.id == first.id }
                                        ?: break
                                    if (!ch.pressed) break
                                    if (!decided) {
                                        val dx = kotlin.math.abs(ch.position.x - x0)
                                        val dy = kotlin.math.abs(
                                            ch.position.y - first.position.y
                                        )
                                        if (dx > slop || dy > slop) {
                                            decided = true
                                            // 橫向為主 → 這是「想滑內容」，
                                            // 吃掉它，`fullSwipeBack` 收不到。
                                            swallow = dx > dy
                                        }
                                    }
                                    if (swallow) ch.consume()
                                }
                            }
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        when {
            error != null -> ReaderMessage(
                title = strings.readerOpenFailed,
                body = error.orEmpty(),
                onBack = onBack
            )

            current == null -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MochiProgressRing(progress = null, )
                    Spacer(Modifier.height(Space.s200))
                    Text(
                        text = strings.readerOpening,
                        color = ComposeColor(colors.foreground),
                        style = MochiTheme.textStyles.bodyMedium
                    )
                }
            }

            else -> BookReaderView(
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
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                selectionController = selectionController,
                // 只讓書頁避開狀態列／導覽列，左右留白交給書自己的版面——
                // 一旦在外層加水平內縮，翻頁看起來就會像「書在框裡滑」而不是整頁翻。
                // 寬螢幕把 WebView 置中並限寬，背景仍鋪滿；JS 分頁會依實際 clientWidth 重排。
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = 840.dp)
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .onGloballyPositioned { coordinates ->
                        webOrigin = coordinates.positionInRoot()
                        webSize = coordinates.size
                    }
            )
        }

        AnimatedVisibility(
            visible = chromeVisible && current != null,
            // 進場走 default（full-screen 元素）、退場走 fast：先清場再回到書頁，
            // 和抽屜／多選頂欄同一套節奏；預設的 AnimatedVisibility 規格不在 motionScheme 上。
            enter = fadeIn(AppMotion.defaultSpatial<Float>()) +
                    slideInVertically(animationSpec = AppMotion.defaultSpatial<androidx.compose.ui.unit.IntOffset>()) { -it },
            exit = fadeOut(AppMotion.fastSpatial<Float>()) +
                    slideOutVertically(animationSpec = AppMotion.fastSpatial<androidx.compose.ui.unit.IntOffset>()) { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            ReaderTopBar(
                title = displayName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
                    ?: current?.metadata?.title.orEmpty(),
                subtitle = chapterTitle(current, chapter, strings.readerChapter(chapter + 1)),
                onBack = {
                    persistNow()
                    onBack()
                }
            )
        }

        AnimatedVisibility(
            visible = chromeVisible && current != null,
            enter = fadeIn(AppMotion.defaultSpatial<Float>()) +
                    slideInVertically(animationSpec = AppMotion.defaultSpatial<androidx.compose.ui.unit.IntOffset>()) { it },
            exit = fadeOut(AppMotion.fastSpatial<Float>()) +
                    slideOutVertically(animationSpec = AppMotion.fastSpatial<androidx.compose.ui.unit.IntOffset>()) { it },
            modifier = Modifier.align(Alignment.BottomCenter)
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
                onToggleVertical = {
                    val toVertical = !settings.readerVertical
                    onChange(
                        settings.copy(
                            readerVertical = toVertical,
                            // 直排的長處是連續讀，切成直排時預設改成滾動；
                            // 想要直排翻頁也可以在「排版」裡改回來。
                            readerMode = if (toVertical) {
                                ReaderMode.defaultFor(true).id
                            } else {
                                settings.readerMode
                            }
                        )
                    )
                },
                onTextScale = { delta ->
                    val next = (settings.readerTextScale + delta).coerceIn(
                        AppSettingsPreferences.MIN_TEXT_SCALE,
                        AppSettingsPreferences.MAX_TEXT_SCALE
                    )
                    if (next != settings.readerTextScale) {
                        onChange(settings.copy(readerTextScale = next))
                    }
                }
            )
        }

        // 選取選單：只畫在書頁之上，不佔版面。任何面板打開時先收起來，
        // 否則它會浮在 ModalBottomSheet 底下、看起來像卡住的殘影。
        val picked = selection
        if (picked != null &&
            lookupText == null && !showToc && !showThemes && !showLayout && !showFonts
        ) {
            ReaderSelectionMenu(
                selection = picked,
                origin = webOrigin,
                viewport = webSize,
                statusBarTop = statusTopPx,
                onCopy = {
                    // 選取文字可能超過腳本回報的 4000 字上限；複製要拿完整的那一份。
                    selectionController.readText { full ->
                        val value = full ?: picked.text
                        if (value.isNotEmpty()) {
                            clipboard.setText(AnnotatedString(value))
                            uiScope.launch { snackbar.showSnackbar(strings.copied) }
                        }
                        selectionController.clear()
                        selection = null
                    }
                },
                onSelectAll = { selectionController.selectAll() },
                onLookUp = { lookupText = picked.text }
            )
        }

        AppSnackbarHost(hostState = snackbar)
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
            }
        )
    }

    if (showToc && current != null) {
        // `MochiSheet` 是受控元件：只傳 state 不會顯示，必須在條件成立時 show()。
        val tocSheetState = rememberMochiSheetState()
        LaunchedEffect(Unit) { tocSheetState.show() }
        MochiSheet(onDismiss = { showToc = false }, state = tocSheetState) {
            // 面板本體走 AppSheetBody：它保證第一列退到面板上方 48dp 圓角內側。
            // 目錄本身是 LazyColumn，所以 scroll = false，避免與 verticalScroll 疊加。
            // 標題由 ReaderToc 自己畫（它會把「目錄」與「沒有目錄」用同一行交代），
            // 這裡傳 null，否則面板上會出現兩次同樣的標題。
            AppSheetBody(title = null, scroll = false) {
                ReaderToc(
                    toc = current.toc,
                    chapter = chapter,
                    emptyHint = strings.readerContents,
                    fallback = strings.readerChapter,
                    onPick = { entry ->
                        showToc = false
                        if (entry.chapter in 0 until current.chapterCount) {
                            // 一律走 locate：目標章不在 DOM 裡時腳本會就地換內容，
                            // 就在當前章時只是重新定位，都不會重載文件。
                            locateChapter = entry.chapter
                            locateFraction = 0f
                            locateAnchor = entry.anchor
                            locateToken++
                        }
                    }
                )
            }
        }
    }

    if (showThemes) {
        // `MochiSheet` 是受控元件：只傳 state 不會顯示，必須在條件成立時 show()。
        val themesSheetState = rememberMochiSheetState()
        LaunchedEffect(Unit) { themesSheetState.show() }
        MochiSheet(onDismiss = { showThemes = false }, state = themesSheetState) {
            // 標題由 ReaderThemePicker 自己畫，AppSheetBody 傳 null 避免重複。
            AppSheetBody(title = null, scroll = false) {
                ReaderThemePicker(
                    current = theme,
                    palettes = palettes,
                    chinese = chinese,
                    title = strings.theme,
                    onPick = { picked ->
                        showThemes = false
                        onChange(settings.copy(readerTheme = picked.id))
                    }
                )
            }
        }
    }

    if (showFonts) {
        // `MochiSheet` 是受控元件：只傳 state 不會顯示，必須在條件成立時 show()。
        val fontsSheetState = rememberMochiSheetState()
        LaunchedEffect(Unit) { fontsSheetState.show() }
        MochiSheet(onDismiss = { showFonts = false }, state = fontsSheetState) {
            // 標題與 `AppSheetBody` 都由 ReaderFontSheet 自己包（見該函式）。
            // 呼叫點**不要**再套一層 AppSheetBody：那是兩份 48dp 頂部內距，
            // 標題會被推到面板一半的位置。
            ReaderFontSheet(
                title = strings.font,
                current = settings.readerFont,
                onPick = { fileName ->
                    showFonts = false
                    onChange(settings.copy(readerFont = fileName))
                },
                onOpenFontSettings = {
                    showFonts = false
                    onOpenFontSettings()
                }
            )
        }
    }

    if (showLayout) {
        // `MochiSheet` 是受控元件：只傳 state 不會顯示，必須在條件成立時 show()。
        val layoutSheetState = rememberMochiSheetState()
        LaunchedEffect(Unit) { layoutSheetState.show() }
        MochiSheet(onDismiss = { showLayout = false }, state = layoutSheetState) {
            // 標題與 `AppSheetBody` 都由 ReaderLayoutSheet 自己包（見該函式）。
            ReaderLayoutSheet(
                strings = strings,
                settings = settings,
                onMode = { picked -> onChange(settings.copy(readerMode = picked.id)) },
                onLineHeight = { tenths ->
                    onChange(settings.copy(readerLineHeightTenths = tenths))
                },
                onMargin = { dp -> onChange(settings.copy(readerMargin = dp)) },
                onCornerQuotes = { on -> onChange(settings.copy(readerCornerQuotes = on)) }
            )
        }
    }
}

/** 目錄裡沒有這一章時退成「第 N 章」。 */
private fun chapterTitle(book: Book?, chapter: Int, fallback: String): String? {
    val entry = book?.toc?.firstOrNull { it.chapter == chapter && it.anchor == null }
    return entry?.title?.takeIf { it.isNotBlank() } ?: fallback
}

@Composable
private fun ReaderTopBar(title: String, subtitle: String?, onBack: () -> Unit) {
    AppSurface(color = MochiTheme.colorScheme.surface.copy(alpha = 0.97f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                // 只保留下限，讓較大的系統字級能撐高頂欄，避免標題與副標題被裁切。
                .heightIn(min = 56.dp)
                .padding(horizontal = Space.s50),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MochiIconButton( style = MochiButtonStyle.Text,onClick = onBack,) {
                MochiIonicon(
name = AppIcons.ArrowBack, contentDescription = null
)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MochiTheme.textStyles.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MochiTheme.textStyles.bodySmall,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(Space.s200))
        }
    }
}

/**
 * 底欄的一個動作。
 *
 * 底欄項目數是固定的，但**標籤長度隨語言變**：法文「Mise en page」是中文「排版」的三倍寬，
 * 英文「Layout」也不一樣。等分排法只要遇到最長的那種語言就會把最後一格擠出螢幕，
 * 所以這裡先能量到寬度，再決定誰留在底欄、誰收進「更多」。
 */
private sealed interface ReaderBarSlot {
    val label: String

    data class Action(
        val icon: String,
        override val label: String,
        val onClick: () -> Unit
    ) : ReaderBarSlot

    /** 字號是 A−／A+ 兩枚按鈕並排，寬度是兩枚各取較寬者再加起來。 */
    data class TextScale(override val label: String) : ReaderBarSlot
}

/** 底欄一格的最小可點寬度：M3 的觸控目標是 48dp，比圖示本身寬。 */
private val BAR_SLOT_MIN_WIDTH = 48.dp

private fun measureLabelPx(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle
): Float = measurer.measure(
    text = AnnotatedString(text),
    style = style,
    softWrap = false,
    maxLines = 1
).size.width.toFloat()

/**
 * 一個動作實際佔多寬。
 *
 * 算法要和 [ReaderAction]／[ReaderTextAction] 的內距一致（`defaultMinSize(48dp)` ＋
 * 左右各 `Space.s50`）：改一邊就要改另一邊，不然量到的和畫出來的會差一截，
 * 「明明算得下卻被擠出去」就是這樣來的。
 */
private fun ReaderBarSlot.widthPx(
    measurer: TextMeasurer,
    labelStyle: TextStyle,
    valueStyle: TextStyle,
    density: Density
): Float = with(density) {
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
 * 從**後面**開始收：字號在最右、也最寬，收掉它通常就夠了；目錄／主題／排版是用得最多的，
 * 留到最後。至少留一格，否則底欄會只剩一個「更多」，反而更難用。
 */
private fun fitBarSlots(
    slots: List<ReaderBarSlot>,
    availablePx: Float,
    moreWidthPx: Float,
    widthOf: (ReaderBarSlot) -> Float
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
private fun ReaderBottomBar(
    strings: AppStrings,
    settings: AppSettings,
    mode: ReaderMode,
    chapter: Int,
    chapterCount: Int,
    page: Int,
    pages: Int,
    fraction: Float,
    onOpenToc: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenLayout: () -> Unit,
    onOpenFonts: () -> Unit,
    onToggleVertical: () -> Unit,
    onTextScale: (Int) -> Unit
) {
    // 整本書的進度：第幾章加上章內比例，比只看單章更有意義。
    val total = chapterCount.coerceAtLeast(1)
    val overall = ((chapter + fraction.coerceIn(0f, 1f)) / total).coerceIn(0f, 1f)
    // 底欄放不下的動作；null 表示沒開「更多」。存的是當下那一組動作，
    // 這樣面板開著時切換語言或轉向也不會拿到另一組。
    var moreSheet by remember { mutableStateOf<List<ReaderBarSlot>?>(null) }

    AppSurface(color = MochiTheme.colorScheme.surface.copy(alpha = 0.98f)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = Space.s200, vertical = Space.s150),
            verticalArrangement = Arrangement.spacedBy(Space.s125)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = strings.readerChapter(chapter + 1) + " / " + total,
                    style = MochiTheme.textStyles.labelMedium,
                    color = MochiTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (mode.isScroll) {
                        "${(fraction.coerceIn(0f, 1f) * 100).roundToInt()}%"
                    } else {
                        strings.readerProgress(page, pages)
                    },
                    style = MochiTheme.textStyles.labelMedium,
                    color = MochiTheme.colorScheme.onSurfaceVariant
                )
            }
            MochiProgressBar(progress = (page.toFloat() / pages.coerceAtLeast(1)), modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp))
            // 先量再排：把六個動作需要的寬度加起來跟可用寬度比，放不下就把最後幾格
            // 收進右邊的「更多」。這樣任何一種語言都不會有一格被切在螢幕外。
            val measurer = rememberTextMeasurer()
            val labelStyle = MochiTheme.textStyles.labelSmall
            val valueStyle = MochiTheme.textStyles.titleMedium
            val density = LocalDensity.current
            val slots = listOf(
                ReaderBarSlot.Action(
                    AppIcons.List,
                    strings.readerContents,
                    onOpenToc
                ),
                ReaderBarSlot.Action(AppIcons.Palette, strings.theme, onOpenThemes),
                ReaderBarSlot.Action(AppIcons.Tune, strings.readerLayout, onOpenLayout),
                ReaderBarSlot.Action(AppIcons.TextFields, strings.font, onOpenFonts),
                ReaderBarSlot.Action(
                    AppIcons.SwapHoriz,
                    if (settings.readerVertical) strings.horizontalLayout
                    else strings.verticalLayoutLabel,
                    onToggleVertical
                ),
                ReaderBarSlot.TextScale(strings.readerFontSize)
            )
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val widthOf: (ReaderBarSlot) -> Float = {
                    it.widthPx(measurer, labelStyle, valueStyle, density)
                }
                val moreWidth = ReaderBarSlot.Action(AppIcons.MoreVert, strings.more) {}
                    .widthPx(measurer, labelStyle, valueStyle, density)
                val (visible, overflow) = fitBarSlots(
                    slots = slots,
                    availablePx = constraints.maxWidth.toFloat(),
                    moreWidthPx = moreWidth,
                    widthOf = widthOf
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    visible.forEach { slot ->
                        when (slot) {
                            is ReaderBarSlot.Action -> ReaderAction(
                                icon = slot.icon,
                                label = slot.label,
                                onClick = slot.onClick
                            )
                            is ReaderBarSlot.TextScale -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Space.s50)
                            ) {
                                ReaderTextAction(
                                    text = "A−",
                                    label = strings.readerFontSize,
                                    enabled = settings.readerTextScale >
                                        AppSettingsPreferences.MIN_TEXT_SCALE,
                                    onClick = {
                                        onTextScale(-AppSettingsPreferences.TEXT_SCALE_STEP)
                                    }
                                )
                                ReaderTextAction(
                                    text = "A+",
                                    label = "${settings.readerTextScale}%",
                                    enabled = settings.readerTextScale <
                                        AppSettingsPreferences.MAX_TEXT_SCALE,
                                    onClick = {
                                        onTextScale(AppSettingsPreferences.TEXT_SCALE_STEP)
                                    }
                                )
                            }
                        }
                    }
                    if (overflow.isNotEmpty()) {
                        ReaderAction(
                            icon = AppIcons.MoreVert,
                            label = strings.more,
                            onClick = { moreSheet = overflow }
                        )
                    }
                }
            }
        }
    }

    if (moreSheet != null) {
        // `MochiSheet` 是受控元件：只傳 state 不會顯示，必須在條件成立時 show()。
        val moreSheetState = rememberMochiSheetState()
        LaunchedEffect(Unit) { moreSheetState.show() }
        MochiSheet(onDismiss = { moreSheet = null },state = moreSheetState) {
            ReaderMoreSheet(
                strings = strings,
                slots = moreSheet.orEmpty(),
                textScale = settings.readerTextScale,
                onDismiss = { moreSheet = null },
                onTextScale = onTextScale
            )
        }
    }
}

/**
 * 字型面板：系統字型 + 使用者匯入的字型，點一列就換。
 *
 * 選完直接寫回 `AppSettings.readerFont`，所以下次開任何一本書都還是這個字；
 * 匯入與刪除留在設定頁（見 FontSettingsScreen），面板只負責挑。
 *
 * **本函式自己包 `AppSheetBody`（含標題與捲動），呼叫點不要再包一層。**
 * 這一組面板的兩種寫法（自己包 vs 呼叫點包）混得很容易出錯：
 * 兩邊都包就是兩份 48dp 頂部內距，標題會被推到面板一半的位置。
 */
@Composable
private fun ReaderFontSheet(
    title: String,
    current: String,
    onPick: (String) -> Unit,
    onOpenFontSettings: () -> Unit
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
            onClick = { onPick(FontStore.SYSTEM) }
        )
        fonts.forEach { font ->
            ReaderFontRow(
                label = font.displayName,
                selected = current == font.fileName,
                family = noteFontFamily(font.fileName),
                onClick = { onPick(font.fileName) }
            )
        }
        if (fonts.isEmpty()) {
            Text(
                text = strings.fontEmpty,
                style = MochiTheme.textStyles.bodySmall,
                color = MochiTheme.colorScheme.onSurfaceVariant,
            )
        }
        MochiButton(onClick = onOpenFontSettings, style = MochiButtonStyle.Text) {
            MochiIonicon(
name = AppIcons.Settings, contentDescription = null, modifier = Modifier.size(Space.s250)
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
    onClick: () -> Unit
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
            MochiIonicon(name = icon, contentDescription = null, tint = MochiTheme.colorScheme.onSurface)
        }
        Text(
            text = label,
            style = MochiTheme.textStyles.labelSmall,
            color = MochiTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun ReaderTextAction(
    text: String,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    // A−／A+ 也是按鈕：`MochiButton` 的 Text 樣式，禁用時由元件自己降透明度
    // 並停止播放按壓動畫（自繪的 `clickable(enabled = false)` 做不到這件事）。
    MochiButton(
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
                    color = MochiTheme.colorScheme.onSurface
                )
                Text(
                    text = label,
                    style = MochiTheme.textStyles.labelSmall,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        },
    )
}

/**
 * 「更多」面板：底欄放不下的動作收到這裡。
 *
 * 用 sheet 而不是下拉選單——這裡是設定性質的內容（字號還要連續點幾下），
 * M3 把 sheet 定位給次要任務與設定，下拉選單則留給短清單的一次性選擇。
 * 每一列沿用底欄那一格的名字，不另外造詞，換語言時也不會多一份要翻譯的字串。
 */
@Composable
private fun ReaderMoreSheet(
    strings: AppStrings,
    slots: List<ReaderBarSlot>,
    textScale: Int,
    onDismiss: () -> Unit,
    onTextScale: (Int) -> Unit
) {
    // 同 ReaderFontSheet：本函式自己包 AppSheetBody（含 48dp 頂部內距與捲動），
    // 呼叫點不要再包。原本這裡是 `Column(navigationBarsPadding().padding(bottom))`，
    // 第一行落在面板 y = 0，會同時被 48dp 圓角裁掉、又壓在抓握條底下。
    AppSheetBody(title = strings.more, titleStyle = MochiTheme.textStyles.titleMedium) {
        slots.forEach { slot ->
            when (slot) {
                is ReaderBarSlot.Action -> MochiListRow(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        // 先關面板再開下一個：兩個 sheet 疊在一起會互相搶返回鍵。
                        onDismiss()
                        slot.onClick()
                    },
                    leading = {
                        MochiIonicon(
name = slot.icon,
                            contentDescription = null,
                            tint = MochiTheme.colorScheme.onSurfaceVariant
)
                    },title = slot.label)

                is ReaderBarSlot.TextScale -> MochiListRow(leading = {
                        MochiIonicon(
name = AppIcons.TextFields,
                            contentDescription = null,
                            tint = MochiTheme.colorScheme.onSurfaceVariant
)
                    },trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ReaderTextAction(
                                text = "A−",
                                label = strings.readerFontSize,
                                enabled = textScale > AppSettingsPreferences.MIN_TEXT_SCALE,
                                onClick = { onTextScale(-AppSettingsPreferences.TEXT_SCALE_STEP) }
                            )
                            ReaderTextAction(
                                text = "A+",
                                label = "$textScale%",
                                enabled = textScale < AppSettingsPreferences.MAX_TEXT_SCALE,
                                onClick = { onTextScale(AppSettingsPreferences.TEXT_SCALE_STEP) }
                            )
                        }
                    },subtitle = "$textScale%",title = slot.label)
            }
        }
    }
}

/** 目錄面板。 */
@Composable
private fun ReaderToc(
    toc: List<TocEntry>,
    chapter: Int,
    emptyHint: String,
    fallback: (Int) -> String,
    onPick: (TocEntry) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = emptyHint,
            style = MochiTheme.textStyles.titleMedium,
            modifier = Modifier.padding(Space.s200)
        )
        if (toc.isEmpty()) {
            Text(
                text = "—",
                style = MochiTheme.textStyles.bodyMedium,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.s200, vertical = Space.s100)
            )
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = Space.s400)) {
                itemsIndexed(toc) { _, entry ->
                    val selected = entry.chapter == chapter && entry.anchor == null
                    // 目錄的每一列都是按鈕：走 MochiListRow，不要自繪 Row + 裸 clickable
                    // （預設 indication 會是一整塊平的黑色矩形，跟其他列完全不同語義）。
                    MochiListRow(
                        title = entry.title.takeIf { it.isNotBlank() }
                            ?: fallback(entry.chapter + 1),
                        onClick = { onPick(entry) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (entry.depth.coerceIn(0, 4) * 16).dp),
                        leading = if (selected) {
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
private fun ReaderThemePicker(
    current: ReadingTheme,
    palettes: Map<ReadingTheme, ReadingColors>,
    chinese: Boolean,
    title: String,
    onPick: (ReadingTheme) -> Unit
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
                horizontalArrangement = Arrangement.spacedBy(Space.s150)
            ) {
                row.forEach { theme ->
                    ThemeSwatch(
                        theme = theme,
                        colors = palettes[theme] ?: ReadingColors.PAPER,
                        selected = theme == current,
                        chinese = chinese,
                        onPick = onPick,
                        modifier = Modifier.weight(1f)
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
 * 底紙、正文、波紋全部跟著莫奈配色走：圓點畫的就是「選了以後書長什麼樣」，
 * 不是另一套示意色。所以換壁紙之後，這裡六顆會一起換色——它們本來就同源。
 */
@Composable
private fun ThemeSwatch(
    theme: ReadingTheme,
    colors: ReadingColors,
    selected: Boolean,
    chinese: Boolean,
    onPick: (ReadingTheme) -> Unit,
    modifier: Modifier = Modifier
) {
    val paper = ComposeColor(0xFF000000L or (colors.background and 0xFFFFFF))
    val ink = ComposeColor(0xFF000000L or (colors.foreground and 0xFFFFFF))
    // 「預設」的底紙就是 App 的底，和面板同色，只靠邊框會看不出那是一顆圓。
    // 給它一圈主色，順便說明「這個是跟著主色走的」。
    val ring = if (selected || theme == ReadingTheme.DEFAULT) {
        MochiTheme.colorScheme.primary
    } else {
        MochiTheme.colorScheme.outlineVariant
    }
    val rowInteraction = remember { MutableInteractionSource() }
    // 波紋的圓角要跟著**看得見的形狀**：這一格是 52dp 的圓點 + 下面一行名字，
    // 不是長條。整格用 12dp 圓角時，按住會在圓點四角冒出一圈方形遮罩；
    // 改成膠囊（`percent = 50`）後，遮罩在圓點處收成圓、在名字那一行收成膠囊，
    // 與格子的輪廓一致（docs/CONVENTIONS.md 第 12.4 節「形狀一致」）。
    val cellShape = RoundedCornerShape(percent = 50)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            // 圓點與文字共用一個 selectable 和一組回縮／圓角波紋，
            // 點文字也有反饋，且不會在圓點內再疊第二套動畫。
            .pressRipple(
                interactionSource = rowInteraction,
                shape = cellShape
            )
            // 用 selectable 而不是 clickable：這是單選，TalkBack 要能唸出「已選中」。
            .selectable(
                selected = selected,
                interactionSource = rowInteraction,
                indication = null,
                role = Role.RadioButton
            ) { onPick(theme) }
            .padding(vertical = Space.s50)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                // 語意與點擊都交給外面那一列，TalkBack 只唸一次。
                .clearAndSetSemantics { }
                .background(paper, CircleShape)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = ring,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "文",
                color = ink,
                style = MochiTheme.textStyles.titleMedium
            )
        }
        Spacer(Modifier.height(Space.s75))
        Text(
            text = theme.label(LocalAppStrings.current),
            style = MochiTheme.textStyles.labelSmall,
            color = if (selected) MochiTheme.colorScheme.primary
            else MochiTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * 排版面板：翻頁方式、行距、頁邊留白、直角引號。
 *
 * 這幾項是「同一本書、同一個字級下，看起來還是差很多」的主因，
 * 所以跟主題分開——主題是配色，這裡是版面本身。
 *
 * **本函式自己包 `AppSheetBody`，呼叫點不要再包一層。**（同 [ReaderFontSheet]）
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderLayoutSheet(
    strings: AppStrings,
    settings: AppSettings,
    onMode: (ReaderMode) -> Unit,
    onLineHeight: (Int) -> Unit,
    onMargin: (Int) -> Unit,
    onCornerQuotes: (Boolean) -> Unit
) {
    AppSheetBody(
        title = strings.readerLayout,
        // 排版面板的標題本來就是 titleMedium，間距也比其他面板鬆一級。
        titleStyle = MochiTheme.textStyles.titleMedium,
        spacing = Space.s200,
    ) {
        // 模式名稱會隨語言與字級變長，放不下時換行，避免選項被裁掉。
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.s100),
            verticalArrangement = Arrangement.spacedBy(Space.s100)
        ) {
            AppChip(selected = settings.readingMode == ReaderMode.PAGED, onClick = { onMode(ReaderMode.PAGED) }, label = strings.readerModePaged)
            // 直排的內容在橫向上展開，豎著滾沒有可滾的餘量，所以不提供這一檔。
            if (!settings.readerVertical) {
                AppChip(selected = settings.readingMode == ReaderMode.SCROLL_VERTICAL, onClick = { onMode(ReaderMode.SCROLL_VERTICAL) }, label = strings.readerModeScrollVertical)
            }
            AppChip(selected = settings.readingMode == ReaderMode.SCROLL_HORIZONTAL, onClick = { onMode(ReaderMode.SCROLL_HORIZONTAL) }, label = strings.readerModeScrollHorizontal)
        }
        ReaderStepper(
            label = strings.readerLineHeight,
            // 行高是技術數值（1.5 倍），用小數點而非逗號：Locale.ROOT 是常數，
            // 不會像 Locale.getDefault() 那樣在 Composable 裡取到不可觀測的值。
            value = String.format(Locale.ROOT, "%.1f", settings.readingLineHeight),
            canDecrease = settings.readerLineHeightTenths > AppSettingsPreferences.MIN_LINE_HEIGHT_TENTHS,
            canIncrease = settings.readerLineHeightTenths < AppSettingsPreferences.MAX_LINE_HEIGHT_TENTHS,
            onDecrease = {
                onLineHeight(
                    (settings.readerLineHeightTenths - AppSettingsPreferences.LINE_HEIGHT_STEP)
                        .coerceAtLeast(AppSettingsPreferences.MIN_LINE_HEIGHT_TENTHS)
                )
            },
            onIncrease = {
                onLineHeight(
                    (settings.readerLineHeightTenths + AppSettingsPreferences.LINE_HEIGHT_STEP)
                        .coerceAtMost(AppSettingsPreferences.MAX_LINE_HEIGHT_TENTHS)
                )
            }
        )
        ReaderStepper(
            label = strings.readerMargin,
            value = "${settings.readerMargin}",
            canDecrease = settings.readerMargin > AppSettingsPreferences.MIN_MARGIN,
            canIncrease = settings.readerMargin < AppSettingsPreferences.MAX_MARGIN,
            onDecrease = {
                onMargin(
                    (settings.readerMargin - AppSettingsPreferences.MARGIN_STEP)
                        .coerceAtLeast(AppSettingsPreferences.MIN_MARGIN)
                )
            },
            onIncrease = {
                onMargin(
                    (settings.readerMargin + AppSettingsPreferences.MARGIN_STEP)
                        .coerceAtMost(AppSettingsPreferences.MAX_MARGIN)
                )
            }
        )
        // 引號排法：開關而不是選項——只有「直角引號」和「書的原樣」兩種，
        // 而且預設就是前者，需要的人是把它關回去。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Space.s100),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.readerCornerQuotes,
                    style = MochiTheme.textStyles.bodyMedium
                )
                Text(
                    text = strings.readerCornerQuotesHint,
                    style = MochiTheme.textStyles.bodySmall,
                    color = MochiTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(Space.s100))
            MochiSwitch(checked = settings.readerCornerQuotes,onCheckedChange = onCornerQuotes)
        }
    }
}

@Composable
private fun ReaderStepper(
    label: String,
    value: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MochiTheme.textStyles.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        MochiButton(onClick = onDecrease,enabled = canDecrease,style = MochiButtonStyle.Text) { Text("−") }
        MochiButton(onClick = onIncrease,enabled = canIncrease,style = MochiButtonStyle.Text) { Text("+") }
    }
}

@Composable
private fun ReaderMessage(title: String, body: String, onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(Space.s300),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = MochiTheme.textStyles.titleMedium,
                color = MochiTheme.colorScheme.error
            )
            Spacer(Modifier.height(Space.s150))
            AppText(
                text = body,
                style = MochiTheme.textStyles.bodyMedium,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(Space.s300))
            MochiIconButton( style = MochiButtonStyle.Text,onClick = onBack) {
                MochiIonicon(
name = AppIcons.ArrowBack, contentDescription = null
)
            }
        }
    }
}

/**
 * 閱讀計時的節拍。
 *
 * 5 秒一次：夠細到「翻兩頁就走」也記得到，又不會讓統計檔一天多出幾千行
 * （同一天同一本書本來就會累加成一行，這裡只是控制寫入頻率）。
 */
private const val READ_TICK_MS = 5_000L

/**
 * 直排閱讀時，左右各排除多少 dp 給「內容橫滑」而不是系統返回。
 *
 * 24dp 是**邊緣返回手勢的起點帶**：系統只認邊緣往內的那一小段，
 * 再往外就不會被當成返回。左右合計 48dp，遠低於系統每應用約 200dp 的配額，
 * 不會被削減到失效。
 *
 * 為什麼不整屏排除：超額的部分系統會**靜默丟棄**，看起來就像「完全沒生效」；
 * 而且會讓使用者從任何位置往內滑都退不了頁，連正常的返回都變難。
 */
private const val EDGE_EXCLUSION_DP = 24

/**
 * 在**視窗層** view 上設定系統手勢排除區（低於 API 29 直接略過）。
 *
 * `setSystemGestureExclusionRects` 是 API 29 才有的，而本專案 minSdk 26；
 * 沒有這道版本守衛，lint 會直接報 `NewApi` error（error 必須為 0）。
 *
 * 設在 `rootView` 上而不是傳進來的 view：系統讀的是窗口層 view 的排除區，
 * 設在內層不會傳導上去。
 */
private fun setExclusionRects(view: android.view.View, rects: List<android.graphics.Rect>) {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return
    (view.rootView ?: view).systemGestureExclusionRects = rects
}

