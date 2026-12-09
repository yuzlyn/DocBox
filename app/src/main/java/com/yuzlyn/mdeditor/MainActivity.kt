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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import ui.feice.mochi.theme.MochiTheme
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation3.runtime.NavKey
import com.yuzlyn.mdeditor.ui.component.AppNavHost
import com.yuzlyn.mdeditor.ui.component.MochiRoutes
import com.yuzlyn.mdeditor.ui.component.rememberAppNavigator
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
                    // ── 全量：Mochi 導航器是唯一的導航狀態源 ───────────────────
                    //
                    // 以前是 `backStack: MutableList<NavKey>` + Nav3 的 `NavDisplay`。
                    // 現在 19 個目的地全部走 Mochi：`MochiNavHost` 會把所有 entry
                    // 疊在同一次組合裡，下面那頁不會卸載（側欄、捲動位置原樣保留），
                    // 上層頁面天然蓋住整窗——沉浸頁也不再需要手工浮層。
                    //
                    // 根頁一開始就在棧裡：渲染不能等 DataStore 那次讀取，
                    // 它只要拋一次例外（檔案損壞、被別的實例佔用、磁碟忙），
                    // 就再也沒有人把根頁推進去，介面會永遠停在空白。
                    val noteNavigator = rememberAppNavigator()
                    // `NavKey` 視圖：20 幾個入口仍按類型判斷（`is Home`、`is Reader`…），
                    // 比 route 字串清楚得多，所以在這裡做一層派生。
                    // `current` 讀的是 Mochi 內部的 `SnapshotStateList`，可被觀察。
                    val currentKey: NavKey? =
                        MochiRoutes.decode(noteNavigator.current)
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
                        // 回到根頁：`popTo(0)` 一次清到索引 0（根頁永遠在那裡）。
                        // 不要逐個 pop：連續 pop 會在同一帧裡推給 Mochi 好幾次轉場，
                        // 表面上就是「側欄按了，畫面抖一下才回來」。
                        noteNavigator.popTo(0)
                        goHome(target, section, openFolderPanel)
                    }

                    /** 疊一頁上去（設定／說明／作者／名片）：同樣先回到首頁，避免頁面疊在同一頁上。 */
                    fun pushPage(key: NavKey) {
                        // 與以前一致：先清到根頁，再推。`from = null` 表示「不是從某張卡打開」，
                        // Mochi 會走一般的推入轉場，不會去找源元素。
                        if (noteNavigator.canPop) noteNavigator.popTo(0)
                        noteNavigator.push(MochiRoutes.encode(key), from = null)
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
                                    noteNavigator.push(
                                        MochiRoutes.encode(
                                            Reader(
                                                uri = entry?.let {
                                                    bookLibrary.uriOf(it).toString()
                                                } ?: bookUri,
                                                displayName = entry?.displayName ?: name
                                            )
                                        ),
                                        from = null
                                    )
                                }
                            },
                            onNote = { noteId ->
                                noteNavigator.push(MochiRoutes.encode(NoteEditor(noteId)), from = null)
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

                    // 動效 token 由 `AppNavHost` 裡的 `MochiNavDefaults.spec()` 統一提供。
                    //
                    // 這裡以前替 Nav3 的 `NavDisplay` 拼過一整套 transitionSpec（平板 fade
                    // through、手機滑移＋縮放），但換成 `MochiNavHost` 之後那幾組 `val`
                    // **一個呼叫端都沒有**：轉場其實全走 Mochi 官方那一套（源元素形變＋側推），
                    // 留著只會讓人誤以為平板真的走過 fade。整段刪掉，轉場只有一份。
                    val wideSidebar = useExpandedSideBar()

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

                    // ── 側欄是「這一層的家具」，不是某一頁的一部分 ─────────────
                    //
                    // 側欄必須留在 `MochiNavHost` **外面**（Row 的兄弟節點，host 放右邊
                    // 的 `weight` Box），不能像前一版那樣畫在 `home` 這一頁裡面。
                    //
                    // 為什麼（實測，2560×1600、340dpi、橫屏：側欄 256dp、右窗格 948dp）：
                    // 側欄原本的顯示條件含 `currentKey is Home`。push 任何一頁的**同一幀**
                    // `currentKey` 就變了，側欄於是从 home 那一頁被拿掉，右窗格由 948dp
                    // 撐成 1204dp——首頁網格連同每一張卡全部重排。畫面上就是
                    // 「點側欄按鈕先閃一下再跳」；而這一下重排正好落在 note→editor
                    // 的源元素形變開頭，卡片來源矩形跟著移動，形變就不像手機、
                    // 退出時卡片還會被重新排到別的位置（「卡片形狀變一下」）。
                    //
                    // 放到 host 外面之後，導航只發生在右窗格：側欄永遠不動、首頁網格
                    // 也永遠不重排，設定／說明／作者這些頁面也跟首頁一樣「左邊那條
                    // 一直都在」。這才是 AGENTS.md #14 要的 Row 兄弟節點。
                    //
                    // `weight` 必須掛在 Row 的**直接子節點**（Box）上：
                    // `CompositionLocalProvider` 不是 `RowScope`，包在外面會讓 weight
                    // 失效（歷史上那次「內容只剩 24dp」就是這樣來的）。
                    val sidebarShown = wideSidebar
                    Box(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (sidebarShown) {
                            HomeSideBar(
                                avatarPath = liveProfile.value.avatarPath,
                                nickname = liveProfile.value.nickname,
                                nav = homeNav,
                                layout = liveSettings.value.noteLayout,
                                onToggleLayout = toggleNoteLayout,
                                onOpenSort = {
                                    // 排版與排序是首頁的動作：設定／說明／統計上按了沒意義。
                                    if (onHome && !rootTarget.isStats) {
                                        sortSheetRequest = true
                                    }
                                },
                                onOpenProfile = { pushPage(Profile) },
                                pageTools = onHome && !rootTarget.isStats,
                                search = if (onHome && rootTarget.isLibrary) {
                                    SideBarSearch.Field(
                                        query = libraryQuery,
                                        placeholder = strings.bookSearch,
                                        onQueryChange = { libraryQuery = it }
                                    )
                                } else {
                                    SideBarSearch.Entry(
                                        label = strings.searchNotes,
                                        onClick = {
                                            noteNavigator.push(
                                                MochiRoutes.encode(Search),
                                                from = null
                                            )
                                        }
                                    )
                                }
                            )
                        }
                        // `clipToBounds()` 不是裝飾，是**必須**的：
                        //
                        // Mochi 的側推會把「下面那一頁」往左推 0.3×窗格寬（實測 605px）。
                        // 宿主現在只佔右窗格，那一頁被推出去的部分就會**畫到側欄上**，
                        // 更糟的是它自己的 `pointerInput`（MochiNavHost.kt:436「整页都算命中」）
                        // 也跟著壓在側欄上面——側欄看起來正常，卻整條點不動
                        // （實測：設定頁上點全部筆記／書庫／說明／搜尋／頭像，一帧都不重繪）。
                        // 裁在窗格邊界上之後，畫與命中都回到右窗格裡。
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clipToBounds()
                        ) {
                        // 側欄在位時，頁面頂欄的返回箭頭由 BackNavigationIcon 自己收起。
                        CompositionLocalProvider(LocalSideBarPresent provides sidebarShown) {
                    AppNavHost(
                        navigator = noteNavigator,
                        content = { route ->
                    // `when (val key = …)` 把解出來的 `NavKey` 綁成 `key`，
                    // 下游分支才能照舊寫 `key = key`（`ImmersiveDestination` 要吃它）。
                    when (val key = MochiRoutes.decode(route)) {
                                is Home -> {
                                    val appSettings = liveSettings.value
                                    val notes = liveNotes.value
                                    val stats = liveStats.value
                                    val notebookTags = liveNotebookTags.value
                                    val profile = liveProfile.value
                                    val hasFolderSelected = liveFolder.value
                                    // 平板的右窗格用一般側推開筆記，不做「從卡片長大」的源元素
                                    // 形變：那條轉場的容器會掃過右邊那張卡，把它切出一道硬邊
                                    // （2560×1600 實測；1280×800 也重現，窗格越寬越明顯）。
                                    // 這裡在組合範圍內讀，轉屏會跟著重算。
                                    val morphFromCard = !useExpandedSideBar()
                                    val isImporting = liveImporting.value
                                    val importError = liveImportError.value
                                    // 讀到之前先按預設渲染：DataStore 正常是幾十毫秒，
                                    // 但就算它慢或卡住，畫面也已經在，不會是一片空白。
                                    val target = homeTarget ?: HomeTarget.NOTES
                                    // 這一頁只負責右窗格的內容：側欄由上面那一層的 Row 持有，
                                    // 導航時它不會被卸載、也不會跟著轉場移動（見上方說明）。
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
                                                    onOpenProfile = { noteNavigator.push(MochiRoutes.encode(Profile), from = null) },
                                                    onOpenDrawer = { drawerOpen.value = true },
                                                    onOpenStatsSettings = {
                                                        noteNavigator.push(MochiRoutes.encode(StatsSettings), from = null)
                                                    },
                                                    onEnableStats = {
                                                        fileViewModel.updateAppSettings {
                                                            it.copy(statsEnabled = true)
                                                        }
                                                    },
                                                    onOpenBook = { uri, name, sourceKey ->
                                                        // 與筆記卡片同一個機制：有源 key 就從那張卡
                                                        // 放大，沒有就走普通推入。
                                                        noteNavigator.push(
                                                            route = MochiRoutes.encode(Reader(uri, name)),
                                                            from = sourceKey
                                                        )
                                                    },
                                                    onOpenNote = { noteId ->
                                                        noteNavigator.push(MochiRoutes.encode(NoteEditor(noteId)), from = null)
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
                                                    onOpenProfile = { noteNavigator.push(MochiRoutes.encode(Profile), from = null) },
                                                    onOpenBook = { uri, name, sourceKey ->
                                                        noteNavigator.push(
                                                            route = MochiRoutes.encode(Reader(uri, name)),
                                                            from = sourceKey
                                                        )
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
                                                        // 走 Mochi 的源元素導航：來源 key 就是卡片上
                                                        // `noteSource(key)` 掛的那個 id，Mochi 靠它把
                                                        // 「哪張卡」和「打開哪一頁」配對。
                                                        //
                                                        // **平板不這樣開。** 源元素形變的載體是「容器從
                                                        // 卡片長大」，它會一路掃過右邊那張卡：實測
                                                        // 2560×1600 時容器從 380px 長到 2016px，隔壁卡片
                                                        // 被切出一道硬邊（回報的「第二張卡片被截」）。
                                                        // 這是形變本身的幾何，不是排版錯——同一份程式在
                                                        // 1280×800 手機窗格也重現，只是窗格越寬越明顯。
                                                        // 平板的右窗格本來就是「換一頁」的容器，走一般
                                                        // 側推更乾淨；手機保留「從卡片放大」。
                                                        // 用上面在組合範圍讀到的 `morphFromCard`：
                                                        // 手機（false）才傳來源 key，平板走一般推入。
                                                        noteNavigator.push(
                                                            route = MochiRoutes.encode(
                                                                NoteEditor(note.id)
                                                            ),
                                                            from = if (morphFromCard) {
                                                                note.id
                                                            } else {
                                                                null
                                                            }
                                                        )
                                                    },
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
                                                                noteNavigator.push(MochiRoutes.encode(NoteEditor(id)), from = null)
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
                                                    onOpenSearch = { noteNavigator.push(MochiRoutes.encode(Search), from = null) },
                                                    onOpenProfile = { noteNavigator.push(MochiRoutes.encode(Profile), from = null) },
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
                                                                    noteNavigator.push(
                                                                        MochiRoutes.encode(
                                                                            Reader(
                                                                                uri = entry?.let {
                                                                                    bookLibrary.uriOf(it)
                                                                                        .toString()
                                                                                } ?: bookUri,
                                                                                displayName = entry?.displayName
                                                                                    ?: name
                                                                            )
                                                                        ),
                                                                        from = null
                                                                    )
                                                                }
                                                            },
                                                            onNote = { noteId ->
                                                                noteNavigator.push(MochiRoutes.encode(NoteEditor(noteId)), from = null)
                                                            }
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                }

                                is Settings -> {
                                    val appSettings = liveSettings.value
                                    SettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onOpenTheme = { noteNavigator.push(MochiRoutes.encode(ThemeSettings), from = null) },
                                        onOpenDarkMode = { noteNavigator.push(MochiRoutes.encode(DarkModeSettings), from = null) },
                                        onOpenFont = { noteNavigator.push(MochiRoutes.encode(FontSettings), from = null) },
                                        onOpenDictionaries = { noteNavigator.push(MochiRoutes.encode(Dictionaries), from = null) },
                                        onOpenNoteBackground = {
                                            noteNavigator.push(MochiRoutes.encode(NoteBackgroundSettings), from = null)
                                        },
                                        // 「更換資料夾」從側欄／抽屜搬進設定。
                                        onChangeFolder = { notesFolderLauncher.launch(null) },
                                        // 「書庫資料夾」也從側欄導覽組搬進設定，跟上面那張並排。
                                        // 它本質上是動作（跳書庫 + 彈面板），所以走同一個
                                        // `goHomeFromAnywhere`，行為跟原本側欄那一列完全一致。
                                        onManageLibraryFolders = {
                                            goHomeFromAnywhere(
                                                HomeTarget.LIBRARY,
                                                openFolderPanel = true
                                            )
                                        },
                                        onOpenLanguage = { noteNavigator.push(MochiRoutes.encode(LanguageSettings), from = null) },
                                        onOpenLayout = { noteNavigator.push(MochiRoutes.encode(LayoutSettings), from = null) },
                                        onOpenStats = { noteNavigator.push(MochiRoutes.encode(StatsSettings), from = null) },
                                        onBack = { noteNavigator.pop() }
                                    )
                                }

                                is FontSettings -> {
                                    val appSettings = liveSettings.value
                                    FontSettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onBack = { noteNavigator.pop() }
                                    )
                                }

                                is Dictionaries -> {
                                    DictionarySettingsScreen(
                                        onBack = { noteNavigator.pop() }
                                    )
                                }

                                is NoteBackgroundSettings -> {
                                    val appSettings = liveSettings.value
                                    NoteBackgroundSettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onBack = { noteNavigator.pop() }
                                    )
                                }

                                is ThemeSettings -> {
                                    val appSettings = liveSettings.value
                                    ThemeSettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onBack = { noteNavigator.pop() }
                                    )
                                }

                                is DarkModeSettings -> {
                                    val appSettings = liveSettings.value
                                    DarkModeSettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onBack = { noteNavigator.pop() }
                                    )
                                }

                                is LanguageSettings -> {
                                    val appSettings = liveSettings.value
                                    LanguageSettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onBack = { noteNavigator.pop() }
                                    )
                                }

                                is LayoutSettings -> {
                                    val appSettings = liveSettings.value
                                    LayoutSettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onBack = { noteNavigator.pop() }
                                    )
                                }

                                is Help -> {
                                    HelpScreen(
                                        language = liveSettings.value.language.resolved(),
                                        onBack = { noteNavigator.pop() },
                                        onOpenAuthor = { noteNavigator.push(MochiRoutes.encode(Author), from = null) }
                                    )
                                }

                                is Search -> {
                                    SearchScreen(
                                        notes = liveNotes.value,
                                        onOpenNote = { noteId ->
                                            noteNavigator.push(MochiRoutes.encode(NoteEditor(noteId)), from = null)
                                        },
                                        onBack = { noteNavigator.pop() }
                                    )
                                }

                                is StatsSettings -> {
                                    val appSettings = liveSettings.value
                                    StatsSettingsScreen(
                                        settings = appSettings,
                                        onChange = { next ->
                                            fileViewModel.updateAppSettings { next }
                                        },
                                        onClear = { fileViewModel.clearStats() },
                                        onBack = { noteNavigator.pop() }
                                    )
                                }

                                is Author -> {
                                    AuthorScreen(
                                        onBack = { noteNavigator.pop() },
                                        onOpenSupport = { noteNavigator.push(MochiRoutes.encode(Support), from = null) }
                                    )
                                }

                                is Support -> {
                                    SupportScreen(onBack = { noteNavigator.pop() })
                                }

                                is Profile -> {
                                    ProfileScreen(
                                        profile = liveProfile.value,
                                        onProfileChange = { transform ->
                                            fileViewModel.updateProfile(transform)
                                        },
                                        onBack = { noteNavigator.pop() }
                                    )
                                }

                                // 沉浸頁（編輯器／閱讀器／PDF）同樣只是一條 route。
                                // 以前它們要走另一層 `AnimatedContent` 浮層，因為 Nav3 裡
                                // 「蓋住整個窗口含側欄」沒法表達；`MochiNavHost` 的上層 entry
                                // 本來就蓋住整窗，所以這裡跟其他頁面一樣平鋪即可。
                                is NoteEditor -> ImmersiveDestination(
                                    key = key,
                                    viewModel = fileViewModel,
                                    settings = liveSettings.value,
                                    onPop = { noteNavigator.pop() },
                                    onPush = { noteNavigator.push(MochiRoutes.encode(it), from = null) }
                                )

                                // **Reader 不在宿主里渲染**，见下方 `readerOverlayKey`。
                                //
                                // `MochiNavHost` 给每一个 entry 都挂了内建的
                                // `fullSwipeBack`（无边缘限制、也无法在单页关闭），
                                // 而阅读器的直排正文本身就是靠横向滑动翻页的——
                                // 两者抢同一个手势：拦了就不能翻页，不拦就退出到书库。
                                // 这不是参数能调和的问题，只能把它挪出宿主。
                                //
                                // 导航状态仍然由 `MochiNavigator` 管（`push`/`pop` 不变），
                                // 只是渲染位置换到宿主外层：那一层没有 `fullSwipeBack`，
                                // 阅读器的手势就完全属于自己，系统手势也照常可用。
                                is Reader -> Unit

                                is PdfViewer -> ImmersiveDestination(
                                    key = key,
                                    viewModel = fileViewModel,
                                    settings = liveSettings.value,
                                    onPop = { noteNavigator.pop() },
                                    onPush = { noteNavigator.push(MochiRoutes.encode(it), from = null) }
                                )

                                // `MochiRoutes.decode` 只回它認得的目的地，走不到這裡。
                                else -> Unit
                            }
                        }
                    )
                    // 返回键：全量之后所有目的地都在同一个 `MochiNavigator` 上，
                    // 所以返回只有一条规则——能 pop 就 pop，到根页才退出 App。
                    //
                    // 以前分两套（Nav3 的去抖 + 沉浸层浮层的一条），是因为编辑器
                    // 不在 Nav3 的栈里；现在栈只有一份，两套合并成一套。
                    //
                    // 去抖仍然保留：一次「退出全屏」连点两下返回，第二下会在同一段
                    // 转场里再 pop 一次——真人不会在半秒内故意连退两页。
                    if (noteNavigator.canPop) {
                        BackHandler {
                            val now = SystemClock.uptimeMillis()
                            if (now - lastBackAt >= BACK_DEBOUNCE_MS) {
                                lastBackAt = now
                                noteNavigator.pop()
                            }
                        }
                    }

                    // 阅读器浮层：**画在 `AppNavHost` 外层**，不进宿主。
                    //
                    // 原因见上面 `is Reader -> Unit` 那段的说明：`MochiNavHost` 给每个
                    // entry 都挂了内建 `fullSwipeBack`，与阅读器的直排横向翻页抢同一个手势，
                    // 无法在单页关闭。挪到宿主外层后：
                    //  - 正文横滑只归 WebView，不再触发返回；
                    //  - 系统全面屏手势与三大金刚键照常可用（我们不再设排除区、
                    //    也不再 consume 任何事件）。
                    //
                    // 导航状态仍由同一个 `MochiNavigator` 维护：`readerKey` 是从它
                    // 当前路由解出来的，`pop` 也走同一个栈。
                    val readerKey = currentKey as? Reader
                    if (readerKey != null) {
                        // **必须套一层 `fillMaxSize` 的 Box。**
                        //
                        // 阅读器是 `AppNavHost` 之后的兄弟节点，没有这层的话它
                        // 不会撑满窗口（ReaderScreen 内部的根 Box 虽然也是
                        // fillMaxSize，但它拿到的约束来自外层、不是窗口）。
                        // 更要紧的是：没有这层遮挡，下面的书库网格会继续参与
                        // 每一帧的绘制——瀑布流十几张卡、每张都有 `pressRipple`
                        // 的绘制回调，正是「打开书很卡」的直接来源。
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MochiTheme.colorScheme.surface)
                        ) {
                            ReaderScreen(
                                uriString = readerKey.uri,
                                displayName = readerKey.displayName,
                                settings = liveSettings.value,
                                onChange = { next -> fileViewModel.updateAppSettings { next } },
                                onBack = { noteNavigator.pop() },
                                onOpenFontSettings = {
                                    noteNavigator.push(MochiRoutes.encode(FontSettings), from = null)
                                },
                                onOpenDictionaries = {
                                    noteNavigator.push(MochiRoutes.encode(Dictionaries), from = null)
                                },
                                onReading = { seconds ->
                                    fileViewModel.recordReading(
                                        key = readerKey.uri,
                                        name = readerKey.displayName,
                                        seconds = seconds
                                    )
                                }
                            )
                        }
                    }
                        }   // CompositionLocalProvider(LocalSideBarPresent)
                        }   // Box(weight(1f))：右窗格
                    }       // Row：側欄 + 右窗格

                    // 抽屜在側欄之上：它是模態的，開著時整片都要變暗。
                    // 放在 Row 外面（根層），才會連側欄一起壓暗。
                    HomeDrawer(
                        open = drawerOpen,
                        nav = homeNav,
                        onDismiss = { drawerOpen.value = false }
                    )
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
 * 返回去抖窗口。
 *
 * 一次「退出全屏」連點兩下返回時，第二下會落在同一段轉場裡，棧的場景表來不及跟上：
 * 首頁會留下一個「有 key、沒有內容」的空場景，要再切一次頁才畫得出來（實機已復現）。
 * 350ms 覆蓋得了連點的間隔，又短到不影響正常的「退一頁、再退一頁」。
 */
private const val BACK_DEBOUNCE_MS = 350L

/**
 * 沉浸式目的地（編輯器／閱讀器／PDF）的唯一出口。
 *
 * 這三頁和一般頁面一樣走 `MochiNavHost`：它們要的是整塊畫布，而現在畫布就是
 * **右窗格**（側欄是 Row 的兄弟節點，見上方說明）。側欄不會因為進出這三頁而
 * 卸載或改變寬度，首頁網格也就不會重排——note→editor 的源元素形變從頭到尾
 * 都對著同一張卡。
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
