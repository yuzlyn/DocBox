package com.yuzlyn.mdeditor.ui.screen

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.book.BookLibrary
import com.yuzlyn.mdeditor.data.fonts.FontStore
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.DarkModeOption
import com.yuzlyn.mdeditor.data.settings.HomeTarget
import com.yuzlyn.mdeditor.data.settings.ThemeMode
import com.yuzlyn.mdeditor.data.settings.WritingGuide
import com.yuzlyn.mdeditor.data.update.InstalledApp
import com.yuzlyn.mdeditor.data.update.RemoteRelease
import com.yuzlyn.mdeditor.data.update.UpdateChecker
import com.yuzlyn.mdeditor.data.update.UpdateResult
import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import com.yuzlyn.mdeditor.ui.component.ConstrainedContent
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.i18n.PROJECT_RELEASES_URL
import com.yuzlyn.mdeditor.ui.i18n.caretSpeed
import com.yuzlyn.mdeditor.ui.i18n.label
import com.yuzlyn.mdeditor.ui.i18n.updateError
import com.yuzlyn.mdeditor.ui.theme.AppAlertDialog
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.AppScaffold
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.appScrollPadding
import com.yuzlyn.mdeditor.ui.theme.topBarOffset
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.list.withMochiItemAnimation

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onOpenTheme: () -> Unit,
    onOpenDarkMode: () -> Unit,
    onOpenFont: () -> Unit,
    onOpenDictionaries: () -> Unit,
    onOpenNoteBackground: () -> Unit,
    /** 「更換資料夾」：筆記的存放位置。原本在側欄／抽屜，搬到設定裡。 */
    onChangeFolder: () -> Unit,
    /**
     * 「書庫資料夾」：管理書庫的資料夾（新增／改名／移除）。
     *
     * 原本是側欄導覽組裡的一列，但它其實是**動作**不是目的地 （點下去＝跳到書庫並彈出資料夾面板），而且永遠不帶選中狀態。 搬到設定裡跟筆記的存放位置並排，「筆記放哪裡 /
     * 書庫怎麼分類」放在一起才講得通。
     */
    onManageLibraryFolders: () -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenLayout: () -> Unit,
    onOpenCursor: () -> Unit,
    onOpenBookCovers: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenStats: () -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val systemDark = isSystemInDarkTheme()

    // 書庫掃描只在這裡跑。每一次掃描都要向每個連結的資料夾（可能在雲端硬碟）
    // 列一遍目錄，放進書庫頁面的進場路徑裡太慢——那一頁現在只讀已經存好的書目。
    val context = LocalContext.current
    val bookLibrary = remember { BookLibrary(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val toast = rememberMochiToastState()
    MochiToastHost(state = toast)
    var scanning by remember { mutableStateOf(false) }
    // 掃描進行中把右邊的箭頭換成載入指示：雲端資料夾可能要等好幾秒，
    // 沒有回饋的話使用者會以為按了沒反應，然後再按一次。
    // 用 M3E 的 LoadingIndicator 而不是轉圈圈：同一頁的「忙碌」只該有一種長相。
    //
    // Mochi 的 `MochiProgressRing` 第一個參數是不可空的 `progress`（沒有預設值），
    // 傳 null 才是不確定進度（轉圈）；這個參數一定要寫出來。
    val scanTrailing: (@Composable () -> Unit)? =
        if (scanning) {
            { MochiProgressRing(progress = null, modifier = Modifier.size(Space.s300)) }
        } else {
            null
        }

    fun scanLibrary() {
        if (scanning) return
        scope.launch {
            scanning = true
            val result = runCatching { bookLibrary.rescan() }
            scanning = false
            toast.show(
                result.fold(
                    onSuccess = { added ->
                        if (added > 0) strings.librarySyncAdded(added)
                        else strings.libraryScanNothing
                    },
                    onFailure = { strings.libraryScanFailed },
                )
            )
        }
    }

    // ── 檢查更新 ────────────────────────────────────────────────────────
    //
    // 僅使用者點擊此列時才向 GitHub 查詢版本。
    // 刻意不在啟動時自動檢查：使用者打開筆記本不該順便告訴 GitHub「我來了」，
    // 什麼時候連出去必須由他決定。這也是 INTERNET 權限留在清單裡的理由邊界。
    val uriHandler = LocalUriHandler.current
    val versionName = remember(context) { InstalledApp.versionName(context) }
    var checkingUpdate by remember { mutableStateOf(false) }
    // 只留一個「待確認的新版本」狀態，而不是「有沒有更新 + 版本號」兩個變數：
    // 兩個變數就有機會對不上（對話框關了、旗標還亮著），下次進設定頁又彈一次。
    var pendingRelease by remember { mutableStateOf<RemoteRelease?>(null) }

    fun checkForUpdates() {
        if (checkingUpdate) return
        scope.launch {
            checkingUpdate = true
            // finally 而不是 runCatching：離開頁面時協程會被取消，runCatching 會把
            // CancellationException 一起吞掉，取消就變成了「靜默繼續跑」。
            val result =
                try {
                    UpdateChecker().check(versionName)
                } finally {
                    checkingUpdate = false
                }
            when (result) {
                is UpdateResult.Available -> pendingRelease = result.release
                UpdateResult.UpToDate -> toast.show(strings.updateUpToDate)
                is UpdateResult.Failed -> {
                    // 失敗時附一個「開啟版本頁面」的動作：GitHub 的 API 在部分網路
                    // 環境下連不上，但網頁版通常還能開；與其讓使用者卡在一句錯誤訊息，
                    // 不如把唯一可行的替代路徑直接放在他手邊。
                    toast.show(
                        title = strings.updateError(result.error),
                        subtitle = strings.openReleasesPage,
                        durationMillis = 4_000L,
                        onClick = { runCatching { uriHandler.openUri(PROJECT_RELEASES_URL) } },
                    )
                }
            }
        }
    }

    val updateTrailing: (@Composable () -> Unit)? =
        if (checkingUpdate) {
            { MochiProgressRing(progress = null, modifier = Modifier.size(Space.s300)) }
        } else {
            null
        }

    val themeSubtitle =
        when (settings.themeMode) {
            ThemeMode.MONET -> strings.monet
            ThemeMode.CUSTOM_SEED -> strings.customMonet
            else -> "Catppuccin ${settings.themeMode.flavor} · ${settings.catAccent}"
        }
    // 副標題直接報「現在編輯用的是哪一種」，比寫一句「字型設定」有用。
    val fontSubtitle =
        listOf(settings.noteFont, settings.readerFont)
            .firstOrNull { it.isNotBlank() && it != FontStore.SYSTEM }
            ?.substringBeforeLast('.') ?: strings.systemFont
    val backgroundSubtitle =
        when {
            settings.noteBackground.isNotBlank() -> settings.noteBackground.substringAfterLast('/')
            else -> settings.background.label(strings)
        }
    // 深色模式副標題：跟隨系統時顯示實際跟隨到的深/淺狀態。
    val darkSubtitle =
        when (settings.darkMode) {
            DarkModeOption.FOLLOW_SYSTEM ->
                strings.followSystem + " · " + if (systemDark) strings.dark else strings.light
            DarkModeOption.DARK -> strings.dark
            DarkModeOption.LIGHT -> strings.light
        }

    val scroll = rememberLazyListState()
    AppScaffold(
        title = strings.settingsTitle,
        scrollOffset = scroll::topBarOffset,
        navigationIcon = { BackNavigationIcon(onBack, strings.back) },
    ) { topInset ->
        ConstrainedContent(maxWidth = 720.dp) {
            LazyColumn(
                state = scroll,
                modifier = Modifier.fillMaxSize(),
                contentPadding = appScrollPadding(Space.s200, top = topInset + Space.s200),
                flingBehavior = MochiScrollDefaults.flingBehavior(),
                verticalArrangement = Arrangement.spacedBy(Space.s400),
            ) {
                val sections = withMochiItemAnimation()
                sections.item(key = "appearance") {
                    SegmentedListGroup(
                        title = strings.theme,
                        rows =
                            listOfNotNull(
                                SettingsRow(
                                    icon = AppIcons.Palette,
                                    title = strings.theme,
                                    subtitle = themeSubtitle,
                                    onClick = onOpenTheme,
                                ),
                                if (settings.themeMode.flavor != null) null
                                else
                                    SettingsRow(
                                        icon = AppIcons.DarkMode,
                                        title = strings.darkMode,
                                        subtitle = darkSubtitle,
                                        onClick = onOpenDarkMode,
                                    ),
                                // 字型與筆記背景各有自己的子頁：一個管「字長什麼樣」，
                                // 一個管「紙長什麼樣」，都不適合擠在主題頁裡當一段選項。
                                SettingsRow(
                                    icon = AppIcons.TextFields,
                                    title = strings.font,
                                    subtitle = fontSubtitle,
                                    onClick = onOpenFont,
                                ),
                                SettingsRow(
                                    icon = AppIcons.Wallpaper,
                                    title = strings.noteBackgroundPage,
                                    subtitle = backgroundSubtitle,
                                    onClick = onOpenNoteBackground,
                                ),
                            ),
                    )
                }

                sections.item(key = "layout") {
                    SegmentedListGroup(
                        title = strings.layout,
                        rows =
                            listOf(
                                SettingsRow(
                                    icon = AppIcons.SwapVert,
                                    title = strings.defaultLayout,
                                    subtitle =
                                        if (settings.verticalLayout) {
                                            strings.verticalLayoutLabel
                                        } else {
                                            strings.horizontalLayout
                                        },
                                    onClick = onOpenLayout,
                                ),
                                // 行號是直接切換的開關，不像排版那樣再開一層子頁面。
                                toggleRow(
                                    icon = AppIcons.FormatListNumbered,
                                    title = strings.lineNumbersLabel,
                                    checked = settings.showLineNumbers,
                                    onCheckedChange = { checked ->
                                        onChange { it.copy(showLineNumbers = checked) }
                                    },
                                ),
                                SettingsRow(
                                    icon = AppIcons.Edit,
                                    title = strings.caretSection,
                                    subtitle =
                                        "${settings.caret.shape.label(strings)} · ${strings.caretSpeed(settings.caret.duration)}",
                                    onClick = onOpenCursor,
                                ),
                            ),
                    )
                }

                // 存放位置：筆記與書庫放在同一組、上下兩張卡片。
                //
                // 這兩件事是同一類（「我的東西放在哪、怎麼分類」），分開放會讓人
                // 在設定裡找兩次。順序固定「上筆記、下書庫」：筆記是本體，
                // 書庫是後來加的，閱讀順序也該照這個優先級。
                //
                // 「書庫資料夾」原本是側欄導覽組的一列，但它那個位置不對——
                // 點下去是「跳到書庫 + 彈出面板」的動作，跟上面幾個真正的目的地混在一起，
                // 而且它永遠不帶選中狀態，在一排有膠囊高光的列之間看起來像壞掉了。
                sections.item(key = "folders") {
                    SegmentedListGroup(
                        title = strings.folderSection,
                        rows =
                            listOf(
                                SettingsRow(
                                    icon = AppIcons.SdCard,
                                    title = strings.changeFolder,
                                    onClick = onChangeFolder,
                                ),
                                // 同一組的第二張卡片：書庫的資料夾管理。
                                // 用 `FolderOpen` 跟筆記那張的 `SdCard` 區分「存放位置」與「分類」。
                                SettingsRow(
                                    icon = AppIcons.FolderOpen,
                                    title = strings.libraryManageFolders,
                                    onClick = onManageLibraryFolders,
                                ),
                            ),
                    )
                }

                sections.item(key = "dictionaries") {
                    SegmentedListGroup(
                        title = strings.dictionaries,
                        rows =
                            listOf(
                                SettingsRow(
                                    icon = AppIcons.MenuBook,
                                    title = strings.dictionaryManage,
                                    onClick = onOpenDictionaries,
                                )
                            ),
                    )
                }

                // 啟動頁：兩個主頁（筆記、書庫）平級，這裡只是決定開 app 時落在哪一個。
                // 同樣是兩個值，直接列出來比再開一層子頁面快。
                sections.item(key = "start") {
                    SegmentedListGroup(
                        title = strings.startPage,
                        rows =
                            listOf(
                                    HomeTarget.NOTES to strings.startPageNotes,
                                    HomeTarget.LIBRARY to strings.startPageLibrary,
                                )
                                .map { (target, label) ->
                                    val selected = settings.homeTarget == target
                                    toggleRow(
                                        icon =
                                            when (target) {
                                                HomeTarget.NOTES -> AppIcons.Note
                                                else -> AppIcons.MenuBook
                                            },
                                        title = label,
                                        checked = selected,
                                        allowOff = false,
                                        onCheckedChange = { checked ->
                                            if (checked) onChange { it.copy(homeTarget = target) }
                                        },
                                    )
                                },
                    )
                }

                // 書庫掃描：連結的資料夾只在這裡掃。書庫頁每次開啟都重掃雲端資料夾太慢，
                // 而且書目本來就存著，掃與不掃看到的幾乎一樣。
                sections.item(key = "library") {
                    SegmentedListGroup(
                        title = strings.library,
                        rows =
                            listOf(
                                SettingsRow(
                                    icon = AppIcons.Image,
                                    title = strings.bookCovers,
                                    subtitle =
                                        if (settings.showBookCovers)
                                            settings.coverStyle.label(strings)
                                        else strings.coversHidden,
                                    onClick = onOpenBookCovers,
                                ),
                                SettingsRow(
                                    icon = AppIcons.AddLink,
                                    title = strings.sourceManage,
                                    onClick = onOpenSources,
                                ),
                                SettingsRow(
                                    icon = AppIcons.Refresh,
                                    title = strings.libraryScan,
                                    showChevron = false,
                                    trailing = scanTrailing,
                                    onClick = { scanLibrary() },
                                ),
                            ),
                    )
                }

                // 書寫輔助線只有三個值，直接列出來比再開一層子頁面快；
                // 這裡是「新筆記的預設」，單篇要改在編輯頁的「更多」裡。
                sections.item(key = "guides") {
                    SegmentedListGroup(
                        title = strings.writingGuide,
                        rows =
                            listOf(
                                    WritingGuide.NONE to strings.guideNone,
                                    WritingGuide.RULED to strings.guideRuled,
                                    WritingGuide.GRID to strings.guideGrid,
                                )
                                .map { (guide, label) ->
                                    val selected = settings.guide == guide
                                    toggleRow(
                                        icon =
                                            when (guide) {
                                                WritingGuide.NONE -> AppIcons.CheckBoxOutlineBlank
                                                WritingGuide.RULED -> AppIcons.FormatLineSpacing
                                                WritingGuide.GRID -> AppIcons.GridOn
                                            },
                                        title = label,
                                        checked = selected,
                                        allowOff = guide != WritingGuide.NONE,
                                        onCheckedChange = { checked ->
                                            onChange {
                                                it.copy(
                                                    writingGuide =
                                                        if (checked) guide.id
                                                        else WritingGuide.NONE.id
                                                )
                                            }
                                        },
                                    )
                                },
                    )
                }

                // 統計：主開關在子頁面裡，這裡只顯示狀態，不重複一個開關——
                // 兩個地方都能關的東西，遲早會出現「這裡是開、那裡是關」。
                sections.item(key = "stats") {
                    SegmentedListGroup(
                        title = strings.stats,
                        rows =
                            listOf(
                                SettingsRow(
                                    icon = AppIcons.Insights,
                                    title = strings.statsTitle,
                                    subtitle =
                                        if (settings.statsEnabled) {
                                            strings.statsEnabledLabel
                                        } else {
                                            strings.statsDisabled
                                        },
                                    onClick = onOpenStats,
                                )
                            ),
                    )
                }

                sections.item(key = "language") {
                    SegmentedListGroup(
                        title = strings.language,
                        rows =
                            listOf(
                                SettingsRow(
                                    icon = AppIcons.Translate,
                                    title = strings.language,
                                    // 跟隨系統時直接寫出系統目前是哪一語，不必再點進去確認。
                                    subtitle =
                                        if (settings.language == AppLanguage.SYSTEM) {
                                            strings.languageFollowSystemHint(
                                                AppLanguage.systemDefault().nativeName
                                            )
                                        } else {
                                            settings.language.nativeName
                                        },
                                    onClick = onOpenLanguage,
                                )
                            ),
                    )
                }

                // 關於：只有一列，卻刻意獨立成一組。它不改變任何行為，只是把
                // 「你現在裝的是哪一版」和「有沒有一版更新的」放在同一個位置；
                // 混進上面的語言或主題分組，會讓人以為點下去會改介面。
                sections.item(key = "about") {
                    SegmentedListGroup(
                        title = strings.about,
                        rows =
                            listOf(
                                SettingsRow(
                                    icon = AppIcons.SystemUpdate,
                                    title = strings.checkUpdate,
                                    subtitle =
                                        if (checkingUpdate) {
                                            strings.checkingUpdate
                                        } else {
                                            strings.currentVersion(versionName.ifBlank { "—" })
                                        },
                                    showChevron = false,
                                    // 與書庫掃描同一套回饋：整列仍是唯一入口，忙碌時右邊換成
                                    // LoadingIndicator，而不是另外長出一顆按鈕。
                                    trailing = updateTrailing,
                                    onClick = { checkForUpdates() },
                                )
                            ),
                    )
                }
            }
        }
    }

    // 新版本提示。用 AlertDialog 而不是自製圖層：更新是「打斷一次、要你決定」的
    // 訊息，不需要容器變形帶來的戲劇性；兩個按鈕（下載／稍後）也剛好對上它的語義。
    AppAlertDialog(
        visible = pendingRelease != null,
        onDismissRequest = { pendingRelease = null },
        title = strings.updateAvailableTitle,
        message = pendingRelease?.let { strings.updateAvailableBody(it.version.toString()) },
        confirmLabel = strings.downloadUpdate,
        cancelLabel = strings.later,
        destructive = false,
        onConfirm = {
            val release = pendingRelease ?: return@AppAlertDialog
            // 沒有 APK 附件時退回版本頁：寧可讓使用者自己找，
            // 也不要給一個不存在的下載連結。
            runCatching { uriHandler.openUri(release.apkUrl ?: release.pageUrl) }
        },
    )
}
