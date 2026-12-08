package com.yuzlyn.mdeditor

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import ui.feice.mochi.theme.MochiTheme
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.AppSurfaceFill
import com.yuzlyn.mdeditor.ui.theme.contentColorFor
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.core.animation.doOnEnd
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import com.yuzlyn.mdeditor.ui.navigation.Author
import com.yuzlyn.mdeditor.ui.navigation.DarkModeSettings
import com.yuzlyn.mdeditor.ui.navigation.Dictionaries
import com.yuzlyn.mdeditor.ui.navigation.FontSettings
import com.yuzlyn.mdeditor.ui.navigation.Help
import com.yuzlyn.mdeditor.ui.navigation.LanguageSettings
import com.yuzlyn.mdeditor.ui.navigation.LayoutSettings
import com.yuzlyn.mdeditor.ui.navigation.NoteBackgroundSettings
import com.yuzlyn.mdeditor.ui.navigation.NoteEditor
import com.yuzlyn.mdeditor.ui.navigation.Home
import com.yuzlyn.mdeditor.ui.navigation.PdfViewer
import com.yuzlyn.mdeditor.ui.navigation.Profile
import com.yuzlyn.mdeditor.ui.navigation.Reader
import com.yuzlyn.mdeditor.ui.navigation.Search
import com.yuzlyn.mdeditor.ui.navigation.Settings
import com.yuzlyn.mdeditor.ui.navigation.StatsSettings
import com.yuzlyn.mdeditor.ui.navigation.Support
import com.yuzlyn.mdeditor.ui.navigation.ThemeSettings
import com.yuzlyn.mdeditor.ui.screen.AuthorScreen
import com.yuzlyn.mdeditor.ui.screen.DarkModeSettingsScreen
import com.yuzlyn.mdeditor.ui.screen.DictionarySettingsScreen
import com.yuzlyn.mdeditor.ui.screen.EditorScreen
import com.yuzlyn.mdeditor.ui.screen.FontSettingsScreen
import com.yuzlyn.mdeditor.ui.screen.HelpScreen
import com.yuzlyn.mdeditor.ui.screen.HomeSection
import com.yuzlyn.mdeditor.ui.screen.NoteBackgroundSettingsScreen
import com.yuzlyn.mdeditor.ui.screen.SupportScreen
import com.yuzlyn.mdeditor.ui.screen.LanguageSettingsScreen
import com.yuzlyn.mdeditor.ui.screen.LayoutSettingsScreen
import com.yuzlyn.mdeditor.ui.screen.MainScreen
import com.yuzlyn.mdeditor.ui.screen.PdfViewerScreen
import com.yuzlyn.mdeditor.data.book.BookLibrary
import com.yuzlyn.mdeditor.ui.component.HomeDrawer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import com.yuzlyn.mdeditor.ui.component.HomeNav
import com.yuzlyn.mdeditor.ui.component.LocalSideBarPresent
import com.yuzlyn.mdeditor.ui.component.HomeSideBar
import com.yuzlyn.mdeditor.ui.component.SideBarSearch
import com.yuzlyn.mdeditor.ui.component.useExpandedSideBar
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.library.LibraryScreen
import com.yuzlyn.mdeditor.ui.reader.ReaderScreen
import com.yuzlyn.mdeditor.ui.screen.ProfileScreen
import com.yuzlyn.mdeditor.ui.screen.SearchScreen
import com.yuzlyn.mdeditor.ui.screen.SettingsScreen
import com.yuzlyn.mdeditor.ui.screen.ThemeSettingsScreen
import com.yuzlyn.mdeditor.ui.stats.StatsScreen
import com.yuzlyn.mdeditor.ui.stats.StatsSettingsScreen
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.HomeTarget
import com.yuzlyn.mdeditor.data.settings.LauncherGlyph
import com.yuzlyn.mdeditor.data.settings.NoteLayout
import com.yuzlyn.mdeditor.data.settings.SeedColor
import com.yuzlyn.mdeditor.data.settings.SplashCache
import com.yuzlyn.mdeditor.data.settings.ThemeMode
import com.yuzlyn.mdeditor.ui.component.SplashOverlay
import com.yuzlyn.mdeditor.ui.theme.LauncherIcon
import com.yuzlyn.mdeditor.ui.theme.MDEditorTheme
import com.yuzlyn.mdeditor.ui.viewmodel.FileViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.yuzlyn.mdeditor.ui.theme.AppMotion

class MainActivity : ComponentActivity() {

    private val fileViewModel: FileViewModel by viewModels()

    /**
     * 開屏第一幀要用的主題快照。
     *
     * 系統的起始視窗只能用編譯期資源，跟不上 App 內的亮暗、莫奈取色與自選字形；
     * 真正的開屏由 Compose 畫（見 `ui/component/SplashOverlay.kt`），
     * 而第一幀時 DataStore 還沒讀回來，所以先照上次套用的結果畫。
     */
    private lateinit var splashCache: SplashCache
    private lateinit var splashSnapshot: SplashCache.Snapshot

    /** 只有真正的冷啟動才播開屏；轉屏、分屏、改日夜模式重建時不要再閃一次。 */
    private var playSplash = false

    /**
     * 別的 App 遞過來、還沒處理的檔案。
     *
     * 從 QQ／微信／檔案管理器「用其他應用程式開啟」時，系統只給一份**一次性的**
     * 讀取授權；這裡先把 Uri 接住，Compose 那邊一收到就複製進書庫，
     * 之後從書庫打開才不會因為授權失效而開不起來。
     */
    private val externalOpen = mutableStateOf<Uri?>(null)

    /**
     * 已經開著的時候又遞來一本書：清單裡的 `singleTop` 會把 Intent 送到這裡。
     * 直接換成那一本，不重建 Activity，正在讀的那本進度照常保存。
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewedFile(intent)?.let { externalOpen.value = it }
    }

    /** `ACTION_VIEW` 帶的那個檔案；不是「用其他應用程式開啟」就回 null。 */
    private fun viewedFile(intent: Intent?): Uri? =
        intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // 啟動看門狗：真機「打開就卡住」時，`adb logcat -s MDStart` 能直接看出
        // 卡在建造 ViewModel、還是卡在讀設定——不必再靠猜。
        Log.i("MDStart", "onCreate")
        enableEdgeToEdge()
        // 系統的起始視窗到第一幀就交棒，不再扣著等設定：它只有靜態底色與寫死的圖示，
        // 等得越久越容易看到「跟 App 不一樣的開屏」。真正的開屏由下面 Compose 畫。
        splashCache = SplashCache(this)
        splashSnapshot = splashCache.read(
            night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        )
        playSplash = savedInstanceState == null
        // 只在真正第一次建立時讀 Intent：轉屏、程序重建都還帶著同一份，
        // 每讀一次就會再打開一次同一本書。外部開啟一律走 exported 的 VIEW 篩選器，
        // 其他 Intent 不會帶 data，這裡拿到 null 就等於什麼都沒發生。
        if (savedInstanceState == null) externalOpen.value = viewedFile(intent)
        // 給 setContent 裡的 DisposableEffect 用：Activity 生命週期由它掛載圖示同步。
        val activityLifecycle = lifecycle
        setContent {
            LaunchedEffect(Unit) { Log.i("MDStart", "first-frame") }
            val fileViewModel = this@MainActivity.fileViewModel
            val settingsState by fileViewModel.settingsState.collectAsState()
            val appSettings = settingsState.settings
            val settingsLoaded = settingsState.loaded
            // Nav3 會把 entryProvider 的結果留在已建立的 entry 上；外層設定若只被 lambda 捕獲，
            // 改設定不會傳進畫面（排版切換看似完全沒反應就是這個原因）。
            // 用 State 包一層、在 entry 內容裡讀 .value，entry 才會訂閱到後續更新。
            val liveSettings = rememberUpdatedState(appSettings)
            // 桌面图标跟随 App 内主色：
            // - 固定种子色 → 精确同色（七套别名里挑一套）
            // - 莫奈取色   → 主色由壁纸决定，只能取色轮上最近的一格
            //
            // **只记下来，不在当下切换别名。** 切换别名会把「当前入口」禁用掉，
            // 系统就只能把正在用的界面收走——用户看到的就是「改个主题色，App 突然退出又重开」。
            // 图标不是急着看的东西，等退到后台（ON_STOP）再落，那时即便当前入口被禁也无人察觉。
            val iconContext = LocalContext.current
            val resourcesRef = LocalResources.current
            var pendingLauncherSync by remember { mutableStateOf<LauncherSync?>(null) }
            var appliedLauncherSync by remember { mutableStateOf<LauncherSync?>(null) }
            LaunchedEffect(
                appSettings.themeMode,
                appSettings.seedColor,
                appSettings.launcherGlyph
            ) {
                // 莫奈取色要读一整套系统资源，放到后台线程算；算完只是存着，不碰别名。
                val monetPrimary = withContext(Dispatchers.Default) {
                    if (
                        appSettings.themeMode == ThemeMode.MONET &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    ) {
                        // 取色失败时 Theme 会回落到种子色派生，图标也得跟着回落，否则两边又错位。
                        // 這裡直接用同一個系統資源（`system_accent1_500`）取得壁紙主色，
                        // 與 `Theme.kt` 走同一條路徑，兩邊的「莫奈主色」保證是同一個值。
                        runCatching {
                            // 走 LocalResources 讀系統色：`LocalContext.current.getColor(...)`
                            // 不會隨 Configuration 失效，lint 的 LocalContextGetResourceValueCall
                            // 就是在擋這個陳舊值問題。
                            val id = resourcesRef.getIdentifier(
                                "system_accent1_500", "color", "android"
                            )
                            // getColor 回傳的就是 ARGB Int，不必再經過 Compose 的 Color。
                            if (id == 0) null else resourcesRef.getColor(id, null)
                        }.getOrNull()
                    } else {
                        null
                    }
                }
                pendingLauncherSync = LauncherSync(
                    seed = appSettings.seedColor,
                    monetPrimary = monetPrimary,
                    glyph = appSettings.launcherGlyph
                )
            }
            DisposableEffect(activityLifecycle) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event != Lifecycle.Event.ON_STOP) return@LifecycleEventObserver
                    val pending = pendingLauncherSync ?: return@LifecycleEventObserver
                    if (pending == appliedLauncherSync) return@LifecycleEventObserver
                    // 已经 ON_STOP，界面看不见了；这里改完就算进程被系统回收也无所谓。
                    if (pending.monetPrimary != null) {
                        LauncherIcon.syncMonet(iconContext, pending.monetPrimary, pending.glyph)
                    } else {
                        LauncherIcon.sync(iconContext, pending.seed, pending.glyph)
                    }
                    appliedLauncherSync = pending
                }
                activityLifecycle.addObserver(observer)
                onDispose { activityLifecycle.removeObserver(observer) }
            }
            MDEditorTheme(settings = appSettings) {
                val strings = LocalAppStrings.current
                AppSurface(modifier = Modifier.fillMaxSize(),color = MochiTheme.colorScheme.surface) {
                    val notes by fileViewModel.notes.collectAsState()
                    val stats by fileViewModel.stats.collectAsState()
                    val notebookTags by fileViewModel.notebookTags.collectAsState()
                    val profile by fileViewModel.profile.collectAsState()
                    val hasFolderSelected by fileViewModel.hasSelectedFolder.collectAsState()
                    val isImporting by fileViewModel.isImporting.collectAsState()
                    val importError by fileViewModel.importError.collectAsState()

                    // 開屏：第一幀先照上次套用的主題快照畫（見 SplashCache），
                    // 設定讀回來後換成即時配色，設定就緒再淡出——這樣亮暗、莫奈取色
                    // 與自選字形在開屏這一段就和 App 內完全一致。
                    var splashGone by remember { mutableStateOf(!playSplash) }
                    var splashFinish by remember { mutableStateOf(false) }
                    // 最短顯示時間從「第一幀畫出來」起算：冷啟動本身已經佔掉幾百毫秒，
                    // 若從 onCreate 起算，App 自己這一段往往只剩一瞬，等於沒播。
                    val splashShownAt = remember { SystemClock.uptimeMillis() }
                    if (settingsLoaded) {
                        val surfaceColor = MochiTheme.colorScheme.surface.toArgb()
                        SideEffect {
                            // 只記底色與字形：開屏標誌就是桌面上那顆別名圖示，
                            // 由系統元件管理，不必（也不能）快照顏色。
                            splashCache.writeSurface(surfaceColor)
                            splashCache.writeGlyph(appSettings.launcherGlyph)
                        }
                    }
                    LaunchedEffect(settingsLoaded) {
                        if (!settingsLoaded) return@LaunchedEffect
                        // 設定讀得比最短時間快時才需要補；慢了就立刻接上淡出。
                        val elapsed = SystemClock.uptimeMillis() - splashShownAt
                        delay((SPLASH_MIN_MS - elapsed).coerceAtLeast(0L))
                        splashFinish = true
                    }
                    // 同 liveSettings：entry 內容要自己訂閱，畫面才會跟著資料更新。
                    val liveNotes = rememberUpdatedState(notes)
                    val liveStats = rememberUpdatedState(stats)
                    val liveNotebookTags = rememberUpdatedState(notebookTags)
                    val liveProfile = rememberUpdatedState(profile)
                    val liveFolder = rememberUpdatedState(hasFolderSelected)
                    val liveImporting = rememberUpdatedState(isImporting)
                    val liveImportError = rememberUpdatedState(importError)

                    // 啟動頁由設定決定（全部筆記／書庫）。DataStore 是異步的，
                    // 先等第一份真實設定再建根頁——否則會先畫一幀預設主頁再跳過去。
                    //
                    // 用 rememberSaveable 而不是 remember：轉屏、系統日夜切換、改系統語言
                    // 都會重建 Activity。只要 current page 沒被保存，重建後就會退回「啟動頁」
                    // 設定（多半是書庫）——使用者明明在全部筆記，一回來卻站在書庫，
                    // 接著按排版切換，改的自然是書庫。這就是「切換有時失效、切到的卻是書庫」。
                    var homeTarget by rememberSaveable { mutableStateOf<HomeTarget?>(null) }
                    // 抽屜狀態放在兩個主頁之上。
                    //
                    // 抽屜是每個主頁各畫一份的，但「開著沒開著」不能各記一份：
                    // 在筆記頁點「書庫」時，若書庫那一頁以為抽屜是關的，它會從
                    // 畫面外再滑進來一次；而且舊的那份一被銷毀，抽屜就瞬間消失、
                    // 新頁面直接閃進來——就是「切過去沒有動畫」。
                    // 共用一份狀態，新的那份就會接著舊的進度繼續滑出去。
                    // 用 State 物件，而不是 `by` 委派值：讀取點移到 HomeDrawer 內部，
                    // MainActivity 的組合就不會因為開關抽屜而重組。以前 `open = drawerOpen`
                    // 在這一層讀，每次開抽屜都會重算整個主內容（NavDisplay 的 entryProvider
                    // 也會重建），動畫第一幀同時要付整頁重組的成本——看起來就是「一開就卡一下」。
                    val drawerOpen = remember { mutableStateOf(false) }
                    // 筆記主頁內部的「全部筆記 / 筆記本」兩段。提到主頁之上，是因為
                    // 抽屜要能從**任何一頁**直接跳到「筆記本」；若它還留在 MainScreen
                    // 裡面，書庫那一頁就點不到。
                    var homeSection by rememberSaveable { mutableStateOf(HomeSection.NOTES) }
                    // 筆記頁目前在看的筆記本；null = 全部筆記。同樣提到上面：
                    // 從抽屜點「全部筆記」就該真的回到全部，而不是還停在上一本的過濾。
                    var notesTag by rememberSaveable { mutableStateOf<String?>(null) }
                    // 書庫的「資料夾」面板同理：在筆記頁按下它，要先切到書庫再掀開面板。
                    var libraryFolderPanel by remember { mutableStateOf(false) }
                    // 根頁一開始就在返回棧裡。畫面的渲染不能等 DataStore 那一次讀取：
                    // 它只要拋一次例外（檔案損壞、被別的實例佔用、磁碟忙），
                    // 就再也沒有人把根頁推進返回棧，介面就永遠停在空白——看起來就是卡死。
                    val backStack = remember { mutableStateListOf<NavKey>(Home) }
                    // 被点开的那张卡片在窗口里的矩形。编辑器「从卡片放大、缩回卡片」
                    // 就是靠它；没有卡片起点的入口（搜索页、统计页）这里会是 null，
                    // 转场自动退回原本的横向推入。
                    val cardOpen = remember { com.yuzlyn.mdeditor.ui.component.CardOpenState() }
                    // 返回去抖的时间戳：见 onBack 的说明。
                    var lastBackAt by remember { mutableLongStateOf(0L) }
                    // 兩個主頁各自保留自己的狀態：切去書庫再回來，筆記列表的捲動位置還在。
                    val homeStateHolder = rememberSaveableStateHolder()
                    // 抽屜的每一列都走這裡：換頁、換段、關抽屜三件事一起做。
                    //
                    // 抽屜現在只畫一份、站在兩個主頁之上，關它只是把同一個節點滑出去；
                    // 和換頁發生在同一幀也不會斷，所以不必再「等新頁面組出來才敢關」。
                    // 舊版每一步都要錯開時機（先換頁、再收抽屜），正是抽屜被畫了兩份的代價。
                    fun goHome(
                        target: HomeTarget,
                        section: HomeSection = HomeSection.NOTES,
                        openFolderPanel: Boolean = false
                    ) {
                        homeTarget = target
                        // 統計頁用不到這兩個，關掉總開關時它們也不該半開著。
                        if (target.isStats) libraryFolderPanel = false
                        if (target == HomeTarget.NOTES) {
                            homeSection = section
                            // 「全部筆記」＝真的全部：連上一本的過濾一起清掉。
                            if (section == HomeSection.NOTES) notesTag = null
                        }
                        libraryFolderPanel = openFolderPanel
                        drawerOpen.value = false
                    }

                    /**
                     * 側欄點下去時用的導覽：**先把疊在首頁之上的頁面收掉**。
                     *
                     * 側欄現在每一頁都看得見（設定、說明、作者、名片…），那些頁面是壓在
                     * 返回棧上的。以前抽屜只出現在首頁，`goHome` 換掉 homeTarget 就等於換頁；
                     * 現在若只換 homeTarget、不動返回棧，使用者按「統計」卻還停在「說明」——
                     * 看起來就是「側欄按了沒反應」。
                     */
                    fun goHomeFromAnywhere(
                        target: HomeTarget,
                        section: HomeSection = HomeSection.NOTES,
                        openFolderPanel: Boolean = false
                    ) {
                        // 一次清掉而不是逐個 pop：連續變更會在同一帧裡推給 Nav3 好幾次，
                        // 它的場景表跟不上，回到首頁時會留下一個「有 key、沒內容」的空場景。
                        if (backStack.size > 1) {
                            backStack.subList(1, backStack.size).clear()
                        }
                        goHome(target, section, openFolderPanel)
                    }

                    /** 疊一頁上去（設定／說明／作者／名片）：同樣先回到首頁，避免頁面疊在同一頁上。 */
                    fun pushPage(key: NavKey) {
                        if (backStack.size > 1) {
                            backStack.subList(1, backStack.size).clear()
                        }
                        backStack.add(key)
                    }

                    // 刪掉一個筆記本的全部筆記後，notesTag 會留在一個已經不存在分類上：
                    // 列表從此空白，新建的筆記落在別的分類也看不到，看起來像「新增沒反應」。
                    LaunchedEffect(notebookTags, notesTag) {
                        val tag = notesTag ?: return@LaunchedEffect
                        // 標籤清單空的時候代表筆記還沒讀回來（或剛好全部刪光），
                        // 這時不能清：轉屏重建時 notesTag 會先於筆記清單恢復。
                        if (notebookTags.isNotEmpty() && tag !in notebookTags) notesTag = null
                    }

                    LaunchedEffect(settingsLoaded) {
                        if (settingsLoaded && homeTarget == null) {
                            // 直接取同一份已就緒設定，不再重讀 DataStore；否則畫面會先落在
                            // 預設筆記頁，下一次讀取完成又突然跳去書庫。
                            homeTarget = appSettings.homeTarget
                            Log.i("MDStart", "startPage=${appSettings.homeTarget}")
                        }
                    }
                    // 書庫：匯入的電子書留在 App 目錄裡，標題列／抽屜都能再打開。
                    val bookLibrary = remember { BookLibrary(this@MainActivity) }
                    val navScope = rememberCoroutineScope()
                    // 從別的 App 遞進來的檔案（QQ／微信／檔案管理器）。
                    // 走跟書庫匯入完全一樣的一條路：Intent 只給一次性授權，
                    // 不在這一刻複製一份進 App 目錄，下次啟動就再也打不開了。
                    val externalPending = externalOpen.value
                    LaunchedEffect(externalPending) {
                        val source = externalPending ?: return@LaunchedEffect
                        // 先清掉再處理：重組時不能因為同一個 Uri 再開一次。
                        externalOpen.value = null
                        fileViewModel.openDocument(
                            source = source,
                            onBook = { bookUri, name ->
                                navScope.launch {
                                    val entry = runCatching {
                                        bookLibrary.import(bookUri.toUri(), name)
                                    }.getOrNull()
                                    backStack.add(
                                        Reader(
                                            uri = entry?.let {
                                                bookLibrary.uriOf(it).toString()
                                            } ?: bookUri,
                                            displayName = entry?.displayName ?: name
                                        )
                                    )
                                }
                            },
                            // 這個入口沒有卡片（是清單列），明寫 null 覆蓋上一次的卡片矩形。
                            onNote = { noteId ->
                                cardOpen.capture(null)
                                backStack.add(NoteEditor(noteId))
                            }
                        )
                    }
                    // 書庫抽屜裡的「更換資料夾」是筆記的儲存位置，選擇器留在這裡共用。
                    val notesFolderLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.OpenDocumentTree()
                    ) { uri -> if (uri != null) fileViewModel.onFolderSelected(uri) }
                    val toggleNoteLayout = {
                        fileViewModel.updateAppSettings { current ->
                            current.copy(
                                noteLayout = if (current.noteLayout == NoteLayout.MASONRY) {
                                    NoteLayout.LIST
                                } else {
                                    NoteLayout.MASONRY
                                }
                            )
                        }
                    }

                    // 動效 token 一律在這裡先讀成 `val`。
                    //
                    // 為什麼不能像以前那樣在 `transitionSpec { }` 裡面讀：那些 lambda 是
                    // NavDisplay 在**轉場當下**才呼叫的，不在組合範圍內；而 Mochi 的
                    // `MochiTheme.motionScheme` 是 @Composable getter，只能在組合範圍內讀。
                    // 在這裡讀完再讓 lambda 捕獲，曲線與數值完全相同，只是換成一次讀取。
                    //
                    // 型別也要當場指定：Mochi 的 token 靜態型別固定是 `FiniteAnimationSpec<Float>`，
                    // 位移要 `IntOffset`、透明度要 `Float`，所以透過 `AppMotion` 轉成目標型別
                    // （同一組阻尼比／勁度重建的 spring，不是另一套參數）。
                    val wideSidebar = useExpandedSideBar()
                    val defaultEffects = AppMotion.defaultEffects<Float>()
                    val slowSpatial = AppMotion.slowSpatial<IntOffset>()
                    val slowEffects = AppMotion.slowEffects<Float>()
                    val fastEffects = AppMotion.fastEffects<Float>()
                    // 返回只讓「被關掉的那一頁」動，下層完全不動；同一條 slow spring
                    // 在進頁時有兩層一起走、還有新內容的入場分散注意力，在返回時卻只剩
                    // 一張紙慢慢滑出去——看起來就是「等它走完」。所以返回改用 fast：
                    // M3 的退出本來就比進場短，這裡把差距做足，兩種方向才不會一快一慢。
                    val popSpatial = AppMotion.fastSpatial<IntOffset>()

                    // 轉場只寫一份，每個 NavEntry 掛同一組，行為才會一致。
                    // 進頁：位移走 spatial、透明度走 effects，再疊一個 0.96→1 的放大。
                    // 只位移會像「換頁」，加上縮放才有「一層紙被推上來」的實體感——
                    // 這就是作者頁那種入場感的來源。
                    val pushTransition = NavDisplay.transitionSpec {
                        // 只做「位移 + 淡入」，**不再對整屏縮放**。
                        //
                        // 縮放整屏（0.96）會讓 Compose 為這一層建一個離屏圖層，
                        // 動畫期間每一幀都要把 2560×1600 的內容重新光柵化一次再取樣：
                        // 文字會發糊，中低階機的 UI 執行緒直接吃掉 8–12ms。
                        // M3 的 shared axis X 本來就只有位移與透明度，縮放是我們自己多加的。
                        val enter = slideIntoContainer(
                            AnimatedContentTransitionScope.SlideDirection.Left,
                            slowSpatial
                        ) + fadeIn(slowEffects)
                        val exit = slideOutOfContainer(
                            AnimatedContentTransitionScope.SlideDirection.Left,
                            slowSpatial
                        ) + fadeOut(fastEffects)
                        enter togetherWith exit
                    }
                    // 返回：**下層頁面完全不動**。
                    // 首頁是滿版容器（左側欄、頂欄都貼著螢幕邊緣），只要它跟著轉場位移，
                    // 左緣就會離開螢幕、露出一條背景——預測性返回（手指往左滑）時這條縫
                    // 會持續一整個手勢，看起來就是「左邊往右挪了一下」。
                    // 所以只讓被關掉的那一頁向右滑走，下層永遠滿版、貼齊邊緣。
                    val popTransition = NavDisplay.popTransitionSpec {
                        // 返回同理：只有「被關掉那一頁」往右滑走 + 淡出，不再縮小。
                        EnterTransition.None togetherWith (
                            slideOutOfContainer(
                                AnimatedContentTransitionScope.SlideDirection.Right,
                                popSpatial
                            ) + fadeOut(fastEffects)
                            )
                    }
                    val predictivePopTransition = NavDisplay.predictivePopTransitionSpec {
                        EnterTransition.None togetherWith (
                            slideOutOfContainer(
                                AnimatedContentTransitionScope.SlideDirection.Right,
                                popSpatial
                            ) + fadeOut(fastEffects)
                            )
                    }
                    // 這個版本只把規格掛在 NavEntry 的 metadata 上不會生效（實測：直接硬切）。
                    // 同樣的動作再寫一份成真正的 lambda，交給 NavDisplay 當全域預設。
                    // 這個版本只把規格掛在 NavEntry 的 metadata 上不會生效（實測：直接硬切）。
                    // 所以全域預設必須自己給；而且給「淡入淡出」——
                    // 這是所有頁面的保底轉場，有自己 metadata 的頁面照自己的規格走。
                    val pushSpec: AnimatedContentTransitionScope<Scene<NavKey>>.() -> ContentTransform = {
                        fadeIn(slowEffects) togetherWith fadeOut(fastEffects)
                    }
                    val popSpec: AnimatedContentTransitionScope<Scene<NavKey>>.() -> ContentTransform = {
                        fadeIn(slowEffects) togetherWith fadeOut(fastEffects)
                    }
                    val predictiveSpec:
                        AnimatedContentTransitionScope<Scene<NavKey>>.(Int) -> ContentTransform =
                        { _ -> fadeIn(slowEffects) togetherWith fadeOut(fastEffects) }
                    val pageTransition =
                        pushTransition + popTransition + predictivePopTransition

                    // ── 平板（側欄在位）的轉場 ────────────────────────────────
                    //
                    // M3 把「同層級、非父子」的換頁交給 fade through：舊內容淡出、
                    // 新內容淡入並從 0.98 回到 1，**不做水平位移**。
                    //
                    // 為什麼平板要換一套：右窗格有 900dp 宽，水平滑移等於整塊畫面橫向
                    // 搬一次家；而且側欄一直站在左邊，「我還在同一個 App、同一個位置」
                    // 已經由它交代完了，再滑一次只會讓眼睛重新對焦。
                    // 手機沒有側欄、畫面窄，滑移＋放大是「一層紙被推上來」的實體感，保留原樣。
                    //
                    // 三條規則與手機那套一致：位置/大小走 spatial、透明度走 effects、
                    // 出場比入場快；沒有任何 tween，全部是彈簧，手勢中途可以打斷。
                    // 平板：**只改透明度**，一个几何变换都不做。
                    //
                    // 右窗格 1205×753dp，任何缩放/位移都要每帧重绘整块画布；
                    // 只做 alpha 混合时，两个场景的光栅结果都是现成的，
                    // GPU 合成层直接混（实测 GPU 2–5ms），低效能装置也稳。
                    val tabletEnter = fadeIn(defaultEffects)
                    val tabletExit = fadeOut(fastEffects)
                    val tabletPush = NavDisplay.transitionSpec {
                        tabletEnter togetherWith tabletExit
                    }
                    val tabletPop = NavDisplay.popTransitionSpec {
                        // 返回時下層同樣「淡回來」，不退場、不位移：
                        // 側欄與右窗格的邊界因此不會在動畫期間露出縫。
                        fadeIn(defaultEffects) togetherWith fadeOut(fastEffects)
                    }
                    val tabletPredictivePop = NavDisplay.predictivePopTransitionSpec {
                        fadeIn(defaultEffects) togetherWith fadeOut(fastEffects)
                    }
                    // 入口與 NavEntry 都讀這一組：平板一套、手機一套，互不影響。
                    val pageMetadata = if (wideSidebar) {
                        tabletPush + tabletPop + tabletPredictivePop
                    } else {
                        pageTransition
                    }
                    // 首頁自己作為「進場方」時只淡入淡出，不位移、不縮放。
                    val homeTransition = NavDisplay.transitionSpec {
                        fadeIn(slowEffects) togetherWith fadeOut(fastEffects)
                    } + NavDisplay.popTransitionSpec {
                        fadeIn(slowEffects) togetherWith fadeOut(fastEffects)
                    } + NavDisplay.predictivePopTransitionSpec {
                        fadeIn(slowEffects) togetherWith fadeOut(fastEffects)
                    }
                    // 首頁自己作為進出場方時，平板同樣走 fade through（與右窗格其他頁一致）。
                    val homeMetadata = if (wideSidebar) {
                        tabletPush + tabletPop + tabletPredictivePop
                    } else {
                        homeTransition
                    }

                    // 平板橫屏：側欄站在**導覽之上**，不再由主頁各自持有。
                    // 這樣進「統計」「設定」「說明」時左邊那條不會收起來，
                    // 只有右邊的內容區在切頁——側欄是這一層的常駐家具，不是某一頁的一部分。
                    //
                    // 頁面動作（排版／排序）仍只屬於主頁：在設定頁按了沒有意義，
                    // 所以 sideBar 會依 currentKey 決定要不要顯示那兩顆。
                    var sortSheetRequest by remember { mutableStateOf(false) }
                    // 書庫的搜尋條件提到這一層：側欄在頁面之外，得能直接寫回去。
                    var libraryQuery by rememberSaveable { mutableStateOf("") }
                    val rootTarget = homeTarget ?: HomeTarget.NOTES
                    // 選中狀態跟著**當前目的地**走：在首頁是筆記/筆記本/書庫/統計，
                    // 壓棧到設定或說明時，亮的是那一列而不是還亮著「全部筆記」。
                    // 設定底下那幾頁（主題、字體、字典…）都算「設定」。
                    val currentKey = backStack.lastOrNull()
                    val onHome = currentKey is Home
                    val onSettingsPage = currentKey is Settings || currentKey is ThemeSettings ||
                            currentKey is FontSettings || currentKey is Dictionaries ||
                            currentKey is NoteBackgroundSettings ||
                            currentKey is DarkModeSettings ||
                            currentKey is LanguageSettings || currentKey is LayoutSettings
                    val onHelpPage = currentKey is Help
                    val onAuthorPage = currentKey is Author || currentKey is Support
                    val homeNav = HomeNav(
                        // 用「等於」而不是「不是書庫」：多了統計這一頁之後，
                        // `!isLibrary` 在統計頁也成立，會同時點亮兩列。
                        notesSelected = onHome && rootTarget == HomeTarget.NOTES &&
                                homeSection == HomeSection.NOTES,
                        notebookSelected = onHome && rootTarget == HomeTarget.NOTES &&
                                homeSection == HomeSection.NOTEBOOKS,
                        librarySelected = onHome && rootTarget.isLibrary,
                        // 統計設定是從統計頁進去的，亮著的仍是「統計」。
                        statsSelected = (onHome && rootTarget.isStats) || currentKey is StatsSettings,
                        settingsSelected = onSettingsPage,
                        helpSelected = onHelpPage,
                        authorSelected = onAuthorPage,
                        showStats = appSettings.statsEnabled,
                        onOpenNotes = {
                            goHomeFromAnywhere(HomeTarget.NOTES, HomeSection.NOTES)
                        },
                        onOpenNotebooks = {
                            goHomeFromAnywhere(HomeTarget.NOTES, HomeSection.NOTEBOOKS)
                        },
                        onOpenLibrary = { goHomeFromAnywhere(HomeTarget.LIBRARY) },
                        onOpenStats = { goHomeFromAnywhere(HomeTarget.STATS) },
                        onManageFolders = {
                            goHomeFromAnywhere(HomeTarget.LIBRARY, openFolderPanel = true)
                        },
                        onOpenSettings = {
                            drawerOpen.value = false
                            pushPage(Settings)
                        },
                        onOpenHelp = {
                            drawerOpen.value = false
                            pushPage(Help)
                        },
                        onOpenAuthor = {
                            drawerOpen.value = false
                            pushPage(Author)
                        }
                    )

                    if (backStack.isNotEmpty()) {
                    // 沉浸页（编辑器／阅读器／PDF）不交给 NavDisplay：
                    // 它们必须盖住**整个窗口**（含侧栏区域），而在 NavDisplay 里，
                    // 侧栏就只能卸载，右窗格宽度 945→1205dp 的跳变会让首页的网格整块重测，
                    // 和新场景的首次布局挤在同一帧——实测那一帧 30–50ms，就是「打开笔记卡一下」。
                    // 现在首页与侧栏原封不动地留在下面，沉浸页作为根层浮层淡入淡出。
                    val displayStack by remember {
                        derivedStateOf { backStack.filter { it.keepsSideBar() } }
                    }
                    val immersiveKey = currentKey?.takeIf { !it.keepsSideBar() }
                    // 侧栏不再因为进了沉浸页而卸载：它只是被浮层盖住，
                    // 退出时原样露出来（位置、选中项、滚动都在）。
                    val sidebarVisible = wideSidebar && currentKey != null
                    Box(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        // 側欄的開關**收在一個固定 key 的槽位裡**。
                        //
                        // 這是「退出全屏後內容一片空白」的根因：之前 `if (側欄) {…}` 直接
                        // 排在 Row 的第一個子節點，條件翻轉時整排子節點的槽位順序跟著變，
                        // 後面的內容區（NavDisplay）會被當成新的節點重建——返回那一幀正好
                        // 是「退出全屏」與「側欄回來」同時發生，重建就把畫面洗成空白。
                        // 給槽位一個固定 key，槽位永遠存在（只是裡面畫不畫側欄），
                        // 後面的子節點位置就不會動。
                        key("home-sidebar-slot") {
                        if (sidebarVisible && currentKey != null) {
                            HomeSideBar(
                                avatarPath = profile.avatarPath,
                                nickname = profile.nickname,
                                nav = homeNav,
                                layout = appSettings.noteLayout,
                                onToggleLayout = toggleNoteLayout,
                                onOpenSort = {
                                    // 只在前兩頁送出請求；否則旗標會留在那裡，
                                    // 下次回到筆記頁時突然跳出一個沒人按過的排序面板。
                                    if (currentKey is Home && !rootTarget.isStats) {
                                        sortSheetRequest = true
                                    }
                                },
                                onOpenProfile = { pushPage(Profile) },
                                // 排版／排序只屬於「筆記／筆記本／書庫」；統計雖然也畫在
                                // Home 這個目的地裡，但那兩個動作在那裡沒有作用（排序面板
                                // 就長在筆記頁上），所以一起關掉，只留搜尋。
                                pageTools = currentKey is Home && !rootTarget.isStats,
                                search = if (currentKey is Home && rootTarget.isLibrary) {
                                    // 書庫：就地過濾，關鍵字直接寫回這一層的狀態。
                                    SideBarSearch.Field(
                                        query = libraryQuery,
                                        placeholder = strings.bookSearch,
                                        onQueryChange = { libraryQuery = it }
                                    )
                                } else {
                                    // 其餘頁面（含筆記頁）：跳去搜尋頁。
                                    SideBarSearch.Entry(
                                        label = strings.searchNotes,
                                        onClick = { backStack.add(Search) }
                                    )
                                }
                            )
                        }
                        }
                        Box(modifier = Modifier.weight(1f)) {
                    // 侧栏在位时，页面顶栏的返回箭头由 BackNavigationIcon 自己收起。
                    CompositionLocalProvider(LocalSideBarPresent provides sidebarVisible) {
                    NavDisplay(
                        backStack = displayStack,
                        // 全域預設轉場。實測：只把規格掛在 NavEntry 的 metadata 上，
                        // 這個版本不吃——頁面直接硬切。NavDisplay 自己也要有一份。
                        transitionSpec = pushSpec,
                        popTransitionSpec = popSpec,
                        predictivePopTransitionSpec = predictiveSpec,
                        onBack = {
                            // 去抖：一次「退出全屏」連點兩下返回，第二下會在同一段轉場裡再 pop 一次，
                            // Nav3 的場景表來不及跟上——回到首頁只看見一片空白，
                            // 要再切一次頁才恢復（實機已復現）。
                            // 350ms 內的重複返回一律忽略；真人不會在半秒內故意連退兩頁。
                            val now = SystemClock.uptimeMillis()
                            if (now - lastBackAt >= BACK_DEBOUNCE_MS) {
                                lastBackAt = now
                                if (backStack.size > 1) {
                                    backStack.removeLastOrNull()
                                } else {
                                    // 根頁按返回就是離開 App，不要留一個空的返回棧。
                                    finish()
                                }
                            }
                        },
                        entryProvider = { key ->
                            when (key) {
                                is Home -> NavEntry(
                                    key,
                                    metadata = homeMetadata
                                ) {
                                    val appSettings = liveSettings.value
                                    val notes = liveNotes.value
                                    val stats = liveStats.value
                                    val notebookTags = liveNotebookTags.value
                                    val profile = liveProfile.value
                                    val hasFolderSelected = liveFolder.value
                                    val isImporting = liveImporting.value
                                    val importError = liveImportError.value
                                    // 讀到之前先按預設渲染：DataStore 正常是幾十毫秒，
                                    // 但就算它慢或卡住，畫面也已經在，不會是一片空白。
                                    val target = homeTarget ?: HomeTarget.NOTES
                                    // 兩個主頁 + **一份**抽屜。
                                    //
                                    // 抽屜畫在主頁之上、只畫一次：內容不會隨頁面變形，
                                    // 切頁時也不會被銷毀重建（重建就等於動畫從頭播一次，
                                    // 看起來就是「切過去沒有動畫」）。
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        homeStateHolder.SaveableStateProvider(target.id) {
                                            if (target.isStats) {
                                                StatsScreen(
                                                    snapshot = stats,
                                                    settings = appSettings,
                                                    profile = profile,
                                                    // 侧栏在的时候，这一页不需要汉堡钮。
                                                    //
                                                    // 这里必须**当场**用 useExpandedSideBar() 重新算：
                                                    // Nav3 会把 entry 的内容 lambda 留住，入口外算好的
                                                    // `wideSidebar` 只是被捕获的普通值——转屏后不会重算，
                                                    // 竖屏就会既没有侧栏、也没有汉堡钮（等于没有导航入口）。
                                                    showMenu = !useExpandedSideBar(),
                                                    onOpenProfile = { backStack.add(Profile) },
                                                    onOpenDrawer = { drawerOpen.value = true },
                                                    onOpenStatsSettings = {
                                                        backStack.add(StatsSettings)
                                                    },
                                                    onEnableStats = {
                                                        fileViewModel.updateAppSettings {
                                                            it.copy(statsEnabled = true)
                                                        }
                                                    },
                                                    onOpenBook = { uri, name ->
                                                        backStack.add(Reader(uri, name))
                                                    },
                                                    onOpenNote = { noteId ->
                                                        // 統計頁的卡片不是筆記卡；明寫 null 覆蓋舊矩形。
                                                        cardOpen.capture(null)
                                                        backStack.add(NoteEditor(noteId))
                                                    }
                                                )
                                            } else if (target.isLibrary) {
                                                LibraryScreen(
                                                    avatarPath = profile.avatarPath,
                                                    layout = appSettings.noteLayout,
                                                    // 搜尋狀態提到根層：平板側欄在頁面之外，
                                                    // 那裡要能直接把關鍵字寫回來。
                                                    query = libraryQuery,
                                                    onQueryChange = { libraryQuery = it },
                                                    // 側欄的「排序」只是發一個請求，
                                                    // 面板本身仍留在這一頁（它有自己的排序狀態）。
                                                    sortRequest = sortSheetRequest,
                                                    onSortRequestHandled = { sortSheetRequest = false },
                                                    cardShape = appSettings.cardShape,
                                                    // 面板由抽屜那一列控制：在筆記頁按「資料夾」
                                                    // 也是先切到書庫、再掀開它。
                                                    showFolderPanel = libraryFolderPanel,
                                                    onDismissFolderPanel = {
                                                        libraryFolderPanel = false
                                                    },
                                                    onOpenDrawer = { drawerOpen.value = true },
                                                    onToggleLayout = toggleNoteLayout,
                                                    onOpenProfile = { backStack.add(Profile) },
                                                    onOpenBook = { uri, name ->
                                                        backStack.add(Reader(uri, name))
                                                    }
                                                )
                                            } else {
                                                MainScreen(
                                                    notes = notes,
                                                    notebookTags = notebookTags,
                                                    hasFolderSelected = hasFolderSelected,
                                                    isImporting = isImporting,
                                                    settings = appSettings,
                                                    // 直接把 transform 交給 ViewModel：它在 DataStore 鎖內
                                                    // 讀最新值再改，連續點擊不會互相覆蓋。
                                                    onSettingsChange = { transform ->
                                                        fileViewModel.updateAppSettings(transform)
                                                    },
                                                    avatarPath = profile.avatarPath,
                                                    sortRequest = sortSheetRequest,
                                                    onSortRequestHandled = { sortSheetRequest = false },
                                                    // 段（全部筆記／筆記本）放在主頁之上，
                                                    // 抽屜才能從任何一頁切進來。
                                                    section = homeSection,
                                                    onSectionChange = { homeSection = it },
                                                    selectedTag = notesTag,
                                                    onSelectTag = { notesTag = it },
                                                    onNoteClick = { note ->
                                                        backStack.add(NoteEditor(note.id))
                                                    },
                                                    // 卡片矩形交给转场层：编辑器要从这一张卡片
                                                    // 放大展开，关闭时再缩回去（见下方的
                                                    // immersive 转场）。没有矩形时传 null，
                                                    // 那条路径（搜索页、统计页）就走普通转场。
                                                    onNoteOpen = { _, rect -> cardOpen.capture(rect) },
                                                    onCreateNewNote = { title, tag ->
                                                        fileViewModel.createNewNote(title, tag) { id ->
                                                            // 建好就直接打開：以前只把檔案寫進去，
                                                            // 若當前正在看某個筆記本、新筆記又落在別的
                                                            // 筆記本，畫面上完全沒有變化，看起來就是
                                                            // 「按了新增沒反應」。
                                                            if (id != null) {
                                                                if (notesTag != null &&
                                                                    notesTag != tag
                                                                ) {
                                                                    notesTag = null
                                                                }
                                                                homeSection = HomeSection.NOTES
                                                                // 新筆記還沒有卡片，明寫 null：
                                                                // 否則會沿用上一次開合過的那張卡的位置。
                                                                cardOpen.capture(null)
                                                                backStack.add(NoteEditor(id))
                                                            }
                                                        }
                                                    },
                                                    onFolderSelected = { uri ->
                                                        fileViewModel.onFolderSelected(uri)
                                                    },
                                                    onDeleteNotes = { ids ->
                                                        ids.forEach { id ->
                                                            fileViewModel.deleteNote(id)
                                                        }
                                                    },
                                                    onOpenSearch = { backStack.add(Search) },
                                                    onOpenProfile = { backStack.add(Profile) },
                                                    onOpenDrawer = { drawerOpen.value = true },
                                                    importError = importError,
                                                    onImportErrorShown = {
                                                        fileViewModel.clearImportError()
                                                    },
                                                    onImportDocument = { uri ->
                                                        fileViewModel.openDocument(
                                                            source = uri,
                                                            // 電子書：開原生閱讀器，不進編輯器、也不轉成筆記。
                                                            onBook = { bookUri, name ->
                                                                // 先收進書庫再打開：書原本只是 SAF 的一個
                                                                // 臨時授權，回到主頁就沒有入口，授權過期
                                                                // 還會打不開。複製一份到 App 目錄才是持久的。
                                                                navScope.launch {
                                                                    val entry = runCatching {
                                                                        bookLibrary.import(
                                                                            bookUri.toUri(),
                                                                            name
                                                                        )
                                                                    }.getOrNull()
                                                                    backStack.add(
                                                                        Reader(
                                                                            uri = entry?.let {
                                                                                bookLibrary.uriOf(it)
                                                                                    .toString()
                                                                            } ?: bookUri,
                                                                            displayName = entry?.displayName
                                                                                ?: name
                                                                        )
                                                                    )
                                                                }
                                                            },
                                                            onNote = { noteId ->
                                                                // 書庫裡的筆記列同樣不是卡片；明寫 null。
                                                                cardOpen.capture(null)
                                                                backStack.add(NoteEditor(noteId))
                                                            }
                                                        )
                                                    }
                                                )
                                            }
                                        }

                                    }
                                }

                                is Settings -> NavEntry(
                                    key,
                                    metadata = pageMetadata
                                ) {
                                    val appSettings = liveSettings.value
                                    SettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onOpenTheme = { backStack.add(ThemeSettings) },
                                        onOpenDarkMode = { backStack.add(DarkModeSettings) },
                                        onOpenFont = { backStack.add(FontSettings) },
                                        onOpenDictionaries = { backStack.add(Dictionaries) },
                                        onOpenNoteBackground = {
                                            backStack.add(NoteBackgroundSettings)
                                        },
                                        // 「更換資料夾」從側欄／抽屜搬進設定。
                                        onChangeFolder = { notesFolderLauncher.launch(null) },
                                        onOpenLanguage = { backStack.add(LanguageSettings) },
                                        onOpenLayout = { backStack.add(LayoutSettings) },
                                        onOpenStats = { backStack.add(StatsSettings) },
                                        onBack = { backStack.removeLastOrNull() }
                                    )
                                }

                                is FontSettings -> NavEntry(
                                    key,
                                    metadata = pageMetadata
                                ) {
                                    val appSettings = liveSettings.value
                                    FontSettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onBack = { backStack.removeLastOrNull() }
                                    )
                                }

                                is Dictionaries -> NavEntry(
                                    key,
                                    metadata = pageMetadata
                                ) {
                                    DictionarySettingsScreen(
                                        onBack = { backStack.removeLastOrNull() }
                                    )
                                }

                                is NoteBackgroundSettings -> NavEntry(
                                    key,
                                    metadata = pageMetadata
                                ) {
                                    val appSettings = liveSettings.value
                                    NoteBackgroundSettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onBack = { backStack.removeLastOrNull() }
                                    )
                                }

                                is ThemeSettings -> NavEntry(
                                    key,
                                    metadata = pageMetadata
                                ) {
                                    val appSettings = liveSettings.value
                                    ThemeSettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onBack = { backStack.removeLastOrNull() }
                                    )
                                }

                                is DarkModeSettings -> NavEntry(
                                    key,
                                    metadata = pageMetadata
                                ) {
                                    val appSettings = liveSettings.value
                                    DarkModeSettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onBack = { backStack.removeLastOrNull() }
                                    )
                                }

                                is LanguageSettings -> NavEntry(
                                    key,
                                    metadata = pageMetadata
                                ) {
                                    val appSettings = liveSettings.value
                                    LanguageSettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onBack = { backStack.removeLastOrNull() }
                                    )
                                }

                                is LayoutSettings -> NavEntry(
                                    key,
                                    metadata = pageMetadata
                                ) {
                                    val appSettings = liveSettings.value
                                    LayoutSettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onBack = { backStack.removeLastOrNull() }
                                    )
                                }

                                is Help -> NavEntry(
                                    key,
                                    metadata = pageMetadata
                                ) {
                                    HelpScreen(
                                        language = liveSettings.value.language.resolved(),
                                        onBack = { backStack.removeLastOrNull() },
                                        onOpenAuthor = { backStack.add(Author) }
                                    )
                                }

                                is Search -> NavEntry(
                                    key,
                                    metadata = pageMetadata
                                ) {
                                    SearchScreen(
                                        notes = liveNotes.value,
                                        onOpenNote = { noteId ->
                                            // 搜尋結果是清單列，沒有卡片矩形；明寫 null，
                                            // 才不會沿用上一次從卡片打開留下的位置。
                                            cardOpen.capture(null)
                                            backStack.add(NoteEditor(noteId))
                                        },
                                        onBack = { backStack.removeLastOrNull() }
                                    )
                                }

                                is StatsSettings -> NavEntry(
                                    key,
                                    metadata = pageMetadata
                                ) {
                                    val appSettings = liveSettings.value
                                    StatsSettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onClear = { fileViewModel.clearStats() },
                                        onBack = { backStack.removeLastOrNull() }
                                    )
                                }

                                is Author -> NavEntry(
                                    key,
                                    metadata = pageMetadata
                                ) {
                                    AuthorScreen(
                                        onBack = { backStack.removeLastOrNull() },
                                        onOpenSupport = { backStack.add(Support) }
                                    )
                                }

                                is Support -> NavEntry(
                                    key,
                                    metadata = pageMetadata
                                ) {
                                    SupportScreen(onBack = { backStack.removeLastOrNull() })
                                }

                                is Profile -> NavEntry(
                                    key,
                                    metadata = pageMetadata
                                ) {
                                    ProfileScreen(
                                        profile = liveProfile.value,
                                        onProfileChange = { transform ->
                                            fileViewModel.updateProfile(transform)
                                        },
                                        onBack = { backStack.removeLastOrNull() }
                                    )
                                }

                                else -> NavEntry(key) { }
                            }
                        }
                    )
                    }
                    }
                    }
                    // 沉浸页浮层：盖住整窗（含侧栏）。只做透明度，不动几何——
                    // 下面那一层根本没变，也没有需要重绘的网格。
                    //
                    // 返回键放在浮层外面：`AnimatedContent` 在退场动画期间仍持有旧内容，
                    // 把 BackHandler 写在内容里，那 200ms 内再按一次会**又**pop 一次。
                    if (immersiveKey != null) {
                        BackHandler { backStack.removeLastOrNull() }
                    }
                    // `AnimatedContent` 的 `transitionSpec` 是**普通 lambda**（轉場當下才呼叫），
                    // 不在組合範圍內；Mochi 的動效 token 是 @Composable getter，
                    // 所以位移用的兩條 `IntOffset` spec 必須先在這裡讀成 val 再讓 lambda 捕獲。
                    // 曲線與數值完全相同，只是把「每幀讀一次」換成「組合時讀一次」。
                    val immersiveSpatialIn = AppMotion.defaultSpatial<IntOffset>()
                    val immersiveSpatialOut = AppMotion.fastSpatial<IntOffset>()
                    // 卡片放大的缩放走 spatial spring（尺寸轴），不是 tween：
                    // 中途反向（打开到一半就按返回）时会带着当前速度转回去。
                    // 进场用 default、退场用 fast，与既有「退场更快」的节奏一致。
                    val immersiveScaleIn = AppMotion.defaultSpatial<Float>()
                    val immersiveScaleOut = AppMotion.fastSpatial<Float>()
                    // 整窗尺寸：把卡片的像素矩形换算成 `TransformOrigin` 的 0–1 归一化坐标。
                    // 卡片坐标本来就是窗口坐标（`boundsInWindow()`），两者同一个基准，
                    // 不需要再减状态栏或加上任何内距。
                    val windowInfo = LocalWindowInfo.current
                    // 卡片起点的矩形：编辑器打开时从它放大、关闭时缩回它。
                    //
                    // 读成 val 再让 transitionSpec 捕获，理由同上面那几条：那个 lambda
                    // 是转场当下才呼叫的，不在组合范围内。
                    val cardOrigin = cardOpen.bounds
                    // 缩放比例 = 卡片高度 / 满屏高度。用「实测比例」而不是固定 0.9 之类的
                    // 常数：小卡片就从小尺寸长出来，大卡片几乎不动，视觉上永远是
                    // 「这一张长大的」，而不是「所有笔记都从同一个角落冒出来」。
                    //
                    // 约束在 0.15–1 之间：卡片特别小（只有一行摘要的列表卡）时比例会接近 0，
                    // 缩到 0 会让转场头几帧像凭空出现；封顶 1 是防止卡片比屏幕还大。
                    val windowHeight = windowInfo.containerSize.height.toFloat()
                    val originScale = cardOrigin?.let { rect ->
                        if (rect.height <= 0f || windowHeight <= 0f) {
                            0.85f
                        } else {
                            (rect.height / windowHeight).coerceIn(0.15f, 1f)
                        }
                    }
                    // 缩放的支点落在**卡片中心**，不是画面中心。
                    //
                    // `TransformOrigin` 是 0–1 的归一化坐标；卡片矩形的中心换算成
                    // 相对整窗的比例后交给它，放大时看起来才是「这张卡在自己身上长大」。
                    // 少了这一步，无论点哪一张都会从屏幕中央（视觉上接近左上）放大
                    // ——正是使用者这次要修掉的那个现象。
                    val originPivot = cardOrigin?.let { rect ->
                        val w = windowInfo.containerSize.width
                        val h = windowInfo.containerSize.height
                        if (rect.width <= 0f || rect.height <= 0f || w <= 0 || h <= 0) {
                            null
                        } else {
                            TransformOrigin(
                                rect.center.x / w.toFloat(),
                                rect.center.y / h.toFloat()
                            )
                        }
                    }
                    AnimatedContent(
                        targetState = immersiveKey,
                        transitionSpec = {
                            // 有卡片起点（从笔记卡片进编辑器）就走「从那张卡片放大」；
                            // 其余入口保持原样：平板只淡入淡出，手机淡入 + 1/6 屏横向位移。
                            //
                            // 为什么这条分支优先于平板那条：平板从卡片打开同样是
                            // 「这一张长大的」，与窄屏是同一个视觉语义，不该因为屏宽换动作。
                            if (cardOrigin != null) {
                                (
                                    scaleIn(
                                        animationSpec = immersiveScaleIn,
                                        initialScale = originScale ?: 0.85f,
                                        transformOrigin = originPivot
                                            ?: androidx.compose.ui.graphics.TransformOrigin.Center
                                    ) + fadeIn(defaultEffects)
                                    ).togetherWith(
                                    // 关闭：缩回卡片。用 fast 那组，与「退场比进场快」的
                                    // 既有节奏一致；同时淡出，缩到一半就不会是一块实心矩形。
                                    scaleOut(
                                        animationSpec = immersiveScaleOut,
                                        targetScale = originScale ?: 0.85f,
                                        transformOrigin = originPivot
                                            ?: androidx.compose.ui.graphics.TransformOrigin.Center
                                    ) + fadeOut(fastEffects)
                                )
                            } else if (wideSidebar) {
                                fadeIn(defaultEffects) togetherWith fadeOut(fastEffects)
                            } else {
                                (
                                    slideInHorizontally(
                                        animationSpec = immersiveSpatialIn,
                                        initialOffsetX = { it / 6 }
                                    ) + fadeIn(defaultEffects)
                                    ).togetherWith(
                                    slideOutHorizontally(
                                        animationSpec = immersiveSpatialOut,
                                        targetOffsetX = { it / 6 }
                                    ) + fadeOut(fastEffects)
                                )
                            }
                        },
                        label = "immersive"
                    ) { destination ->
                        if (destination == null) {
                            Spacer(modifier = Modifier)
                        } else {
                            ImmersiveDestination(
                                key = destination,
                                viewModel = fileViewModel,
                                settings = liveSettings.value,
                                onPop = {
                                    backStack.removeLastOrNull()
                                    // **不要**在这里 cardOpen.clear()。
                                    //
                                    // 返回的转场正是靠这个矩形「缩回那张卡」，而 clear() 会
                                    // 立刻触发重组；转场是同一帧里起跑的，很容易读到已经
                                    // 清空的值，于是退场就退回成淡出——看起来就是「返回时
                                    // 没有缩回卡片」。
                                    //
                                    // 改成「每次打开都显式覆盖」：卡片入口写矩形，
                                    // 其余入口（搜索页、统计页、新建笔记）写 null。
                                    // 这样既不会读到上一次的旧位置，也不影响正在播的退场。
                                },
                                onPush = { backStack.add(it) }
                            )
                        }
                    }

                    // 抽屜在側欄之上：它是模態的，開著時整片都要變暗。
                    HomeDrawer(
                        open = drawerOpen,
                        nav = homeNav,
                        onDismiss = { drawerOpen.value = false }
                    )
                    }
                    }

                    // 開屏疊在最上層：底色取當前主題（莫奈或種子色都成立），
                    // 標誌用使用者選的字形畫在 primary 上，和桌面圖示是同一套。
                    if (!splashGone) {
                        SplashOverlay(
                            // 桌面上那顆圖示：字形是使用者選的，底色是他那套配色。
                            icon = if (playSplash) {
                                remember(iconContext) {
                                    LauncherIcon.currentIconDrawable(iconContext)
                                }
                            } else {
                                null
                            },
                            glyph = if (settingsLoaded) {
                                appSettings.launcherGlyph
                            } else {
                                splashSnapshot.glyph
                            },
                            surface = if (settingsLoaded) {
                                MochiTheme.colorScheme.surface
                            } else {
                                Color(splashSnapshot.surface)
                            },
                            finish = splashFinish,
                            onFinished = { splashGone = true }
                        )
                    }
                }
            }
}
    }
}

/**
 * 開屏設定讀取上限。
 *
 * DataStore 正常是幾十毫秒，但它的檔案可能損壞、可能被別的實例佔著、磁碟也可能正忙。
 * 這種時候寧可先按預設主頁進去，也不能讓使用者盯著一片空白。
 */
/**
 * 開屏最短顯示時間（從 onCreate 起算）。
 *
 * 從 App 自己的第一幀起算的保底時間：設定讀得比它快時，開屏不會只閃一幀就消失；
 * 比它慢就立刻接上淡出，不會多扣時間。
 */
private const val SPLASH_MIN_MS = 300L


/**
 * 待寫入桌面的圖示狀態。
 *
 * [monetPrimary] 不為 null 表示走莫奈取色（由壁紙決定的主色，只能取色輪上最近的一格）；
 * 為 null 則用 [seed] 那七顆固定種子色之一，可以精確同色。
 *
 * 存在的理由：切換圖示必須改 `activity-alias`，而改別名會影響「當前入口」，
 * 所以不能在使用者還在用時做——先把目標狀態記在這裡，等 App 退到後台再落。
 */
private data class LauncherSync(
    val seed: SeedColor,
    val monetPrimary: Int?,
    val glyph: LauncherGlyph
)

/**
 * 側欄在哪些目的地保留。
 *
 * **只收在「沉浸式內容頁」**：編輯器、閱讀器、PDF。這三頁要的是整塊畫布，
 * 左邊再站一條 256dp 的導覽就是干擾；其餘頁面（首頁、統計、設定、說明、作者、名片、搜尋）
 * 都屬於「在 App 裡逛」，側欄一直都在，右邊換內容。
 */
private fun NavKey.keepsSideBar(): Boolean = when (this) {
    is NoteEditor, is Reader, is PdfViewer -> false
    else -> true
}

/**
 * 返回去抖窗口。
 *
 * 一次「退出全屏」連點兩下返回時，第二下會落在同一段轉場裡，Nav3 的場景表來不及跟上：
 * 首頁會留下一個「有 key、沒有內容」的空場景，要再切一次頁才畫得出來（實機已復現）。
 * 350ms 覆蓋得了連點的間隔，又短到不影響正常的「退一頁、再退一頁」。
 */
private const val BACK_DEBOUNCE_MS = 350L

/**
 * 沉浸式目的地（编辑器／阅读器／PDF）的唯一出口。
 *
 * 这三页不能放在 `NavDisplay` 里：它们要盖住整个窗口（含 256dp 侧栏），
 * 一旦交给 NavDisplay，侧栏就必须卸载，右窗格宽度随之 945→1205dp，
 * 首页网格整块重测、新页面首次布局——两件事挤在同一帧，实测 30–50ms。
 * 现在它们画在根层浮层里，下面的首页与侧栏一个像素都没动。
 */
@Composable
private fun ImmersiveDestination(
    key: NavKey,
    viewModel: FileViewModel,
    settings: AppSettings,
    onPop: () -> Unit,
    onPush: (NavKey) -> Unit
) {
    when (key) {
        is NoteEditor -> EditorScreen(
            noteId = key.noteId,
            viewModel = viewModel,
            onNavigateBack = onPop,
            // PDF 汇入的笔记可以回到原始版面看一眼。
            onOpenSourcePdf = { uri -> onPush(PdfViewer(uri)) },
            onOpenNoteBackground = { onPush(NoteBackgroundSettings) }
        )

        is Reader -> ReaderScreen(
            uriString = key.uri,
            displayName = key.displayName,
            settings = settings,
            onChange = { next -> viewModel.updateAppSettings { next } },
            onBack = onPop,
            onOpenFontSettings = { onPush(FontSettings) },
            onOpenDictionaries = { onPush(Dictionaries) },
            // 統計：書的 key 就是打開它用的 Uri，排行榜點回來時才接得上同一本。
            onReading = { seconds ->
                viewModel.recordReading(key = key.uri, name = key.displayName, seconds = seconds)
            }
        )

        is PdfViewer -> PdfViewerScreen(uriString = key.uri, onBack = onPop)

        else -> Unit
    }
}
