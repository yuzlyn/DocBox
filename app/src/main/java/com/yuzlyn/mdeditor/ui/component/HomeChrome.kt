package com.yuzlyn.mdeditor.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.settings.NoteLayout
import com.yuzlyn.mdeditor.ui.i18n.AppStrings
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.screen.Avatar
import com.yuzlyn.mdeditor.ui.theme.AppDivider
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.AppVerticalDivider
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.appNavigationBarsPadding
import com.yuzlyn.mdeditor.ui.theme.collapseTopBar
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonColors
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.navigation.MochiSidebarItem
import ui.feice.mochi.navigation.mochiNavOccluder
import ui.feice.mochi.theme.MochiTheme

/**
 * 兩個主頁（全部筆記、書庫）共用的外殼零件。
 *
 * 這些不是「通用元件」，而是**主頁這個層級**的固定語言：圓形淡色按鈕、 左側抽屜、加號展開的膠囊選單。放在一起才不會兩頁各寫一套、久了走形。
 */
val TopBarButtonSize = 44.dp
val TopBarButtonIconSize = 22.dp

@Composable
fun RailButton(
    icon: String,
    description: String,
    onClick: () -> Unit,
    emphasized: Boolean = false,
    /** 容器直徑（同時是觸控區；Mochi 的按壓只有縮放、不會加大命中範圍）。 */
    size: Dp = Space.s600,
    /** 圖示直徑。 */
    iconSize: Dp = Space.s300,
    colors: MochiButtonColors? = null,
) {
    // 選中／取消選中走 effects spring：顏色不能彈，換頁的那一下才不會「啪」地跳色。
    //
    // `animateColorAsState` 要的是 `AnimationSpec<Color>`；AppMotion 的 token 靜態型別是
    // `FiniteAnimationSpec<Float>`，所以型別參數必須明寫成 `Color`——這裡是唯一一處
    // 「顏色」而不是「透明度」的用法。
    val container by
        animateColorAsState(
            targetValue =
                if (emphasized) {
                    MochiTheme.colorScheme.secondaryContainer
                } else {
                    // 本 App 的主題把 surface / surfaceContainer* 全部映射成同一個顏色，
                    // 用 container 色階會「有遮罩但看不見」。改用 onSurface 的淡色疊加，
                    // 任何背景、任何紙色下都保證有圓形底。
                    MochiTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                },
            animationSpec = AppMotion.defaultEffects<Color>(),
            label = "rail-container",
        )
    val content by
        animateColorAsState(
            targetValue =
                if (emphasized) {
                    MochiTheme.colorScheme.onSecondaryContainer
                } else {
                    MochiTheme.colorScheme.onSurfaceVariant
                },
            animationSpec = AppMotion.defaultEffects<Color>(),
            label = "rail-content",
        )
    MochiIconButton(
        onClick = onClick,
        modifier = Modifier.size(size),
        style = MochiButtonStyle.Tonal,
        colors =
            colors
                ?: MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
                    .copy(container = container, content = content),
        behavior = MochiButtonDefaults.behavior(pressScale = PRESSED_SCALE, follow = Space.s0),
    ) {
        AnimatedIcon(icon = icon, description = description, iconSize = iconSize)
    }
}

@Composable
fun TopBarCircleButton(
    icon: String,
    description: String,
    onClick: () -> Unit,
    colors: MochiButtonColors? = null,
) {
    RailButton(
        icon = icon,
        description = description,
        onClick = onClick,
        size = TopBarButtonSize,
        iconSize = TopBarButtonIconSize,
        colors = colors,
    )
}

@Composable
private fun LayoutTools(
    noteLayout: NoteLayout,
    onToggleLayout: () -> Unit,
    onOpenSort: () -> Unit,
) {
    val strings = LocalAppStrings.current
    // 兩顆按鈕之間留 16dp：視覺圓只有 32dp，但 M3 的最小觸控區是 48dp，
    // 每顆各往外擴 8dp。間距只有 8dp 時兩個觸控區會重疊 8dp，
    // 點在排版鈕右緣會打到排序鈕——就是「切換有時沒反應」的另一個來源。
    Row(
        horizontalArrangement = Arrangement.spacedBy(Space.s200),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(
            icon =
                if (noteLayout == NoteLayout.MASONRY) {
                    AppIcons.ViewList
                } else {
                    AppIcons.GridView
                },
            description = strings.toggleLayout,
            onClick = onToggleLayout,
        )
        CircleIconButton(icon = AppIcons.Sort, description = strings.sort, onClick = onOpenSort)
    }
}

@Composable
internal fun homeContentTopInset(showOnWide: Boolean = false): Dp {
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return resolveContentTopInset(
        resolveTopBarInset(status, Space.s700, Space.s100),
        status,
        LocalSideBarPresent.current && !showOnWide,
    )
}

/** 筆記、筆記本與書庫使用當前版面的網格。多選時即使在清單深處或有側欄也能操作。 */
@Composable
internal fun ScrollingHomeBar(
    grid: LazyStaggeredGridState?,
    selecting: Boolean,
    showOnWide: Boolean = false,
    content: @Composable (Boolean) -> Unit,
) {
    val enterSlide = AppMotion.slowSpatial<IntOffset>()
    val enterFade = AppMotion.slowEffects<Float>()
    val exitSlide = AppMotion.fastSpatial<IntOffset>()
    val exitFade = AppMotion.fastEffects<Float>()
    AnimatedVisibility(
        visible = !LocalSideBarPresent.current || selecting || showOnWide,
        enter =
            fadeIn(AppMotion.defaultEffects()) +
                slideInVertically(AppMotion.defaultSpatial()) { -it / 3 },
        exit = fadeOut(exitFade) + slideOutVertically(exitSlide) { -it / 3 },
    ) {
        AnimatedContent(
            targetState = selecting,
            modifier =
                Modifier.fillMaxWidth().collapseTopBar {
                    when {
                        selecting || grid == null -> 0
                        grid.firstVisibleItemIndex > 0 -> Int.MAX_VALUE
                        else -> grid.firstVisibleItemScrollOffset
                    }
                },
            transitionSpec = {
                (slideInVertically(enterSlide) { -it / 3 } + fadeIn(enterFade)) togetherWith
                    (slideOutVertically(exitSlide) { -it / 3 } + fadeOut(exitFade))
            },
            label = "home-top-bar",
        ) {
            content(it)
        }
    }
}

@Composable
internal fun FolderTopBar(
    title: String,
    layout: NoteLayout,
    onBack: () -> Unit,
    onToggleLayout: () -> Unit,
    onOpenSort: () -> Unit,
    onScan: () -> Unit,
) {
    val strings = LocalAppStrings.current
    AppSurface(modifier = Modifier.mochiNavOccluder(), color = MochiTheme.colorScheme.surface) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = Space.s100, end = Space.s200, bottom = Space.s100)
                    .height(Space.s700),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s200),
        ) {
            BackNavigationIcon(onBack, strings.back)
            Text(
                title,
                modifier = Modifier.weight(1f),
                style = MochiTheme.textStyles.titleLarge,
                color = MochiTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            CircleIconButton(
                icon = AppIcons.Refresh,
                description = strings.libraryScan,
                onClick = onScan,
            )
            if (!LocalSideBarPresent.current) LayoutTools(layout, onToggleLayout, onOpenSort)
        }
    }
}

@Composable
internal fun HomeTopBar(
    searchLabel: String,
    avatarPath: String,
    noteLayout: NoteLayout,
    onToggleLayout: () -> Unit,
    onOpenSort: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenProfile: () -> Unit,
    onMenu: () -> Unit,
) {
    val strings = LocalAppStrings.current
    // 返回時仍可捲動書架。讓 Mochi 把整條頂欄畫在跟著手勢移動的來源卡片上方。
    AppSurface(modifier = Modifier.mochiNavOccluder(), color = MochiTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(Space.s700),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 外框仍是 56dp 的正方形熱區，搜尋膠囊寬度不會隨手勢變動。
                Box(modifier = Modifier.size(Space.s700), contentAlignment = Alignment.Center) {
                    // 和側欄按鈕同一種圓形遮罩，切到平板時不會覺得換了一套控制項；
                    // 差別只在這裡的兩顆是「靜止小、按住回到原本大小」。
                    TopBarCircleButton(
                        icon = AppIcons.Menu,
                        description = strings.menu,
                        onClick = onMenu,
                    )
                }
                val searchInteraction = remember { MutableInteractionSource() }
                // 搜尋欄是膠囊形：`AppSurface` 的 shape 只裁底色，
                // 這裡直接把 `shape = CircleShape` 交給它，底色與內容才會是同一個圓。
                AppSurface(
                    shape = CircleShape,
                    color = MochiTheme.colorScheme.surfaceContainerLow,
                    modifier =
                        Modifier.weight(1f)
                            // 左右各讓 4dp：膠囊和兩側圓鈕之間留一道縫，
                            // 三顆圓形遮罩才不會黏成一整條。
                            .padding(horizontal = Space.s50)
                            .height(Space.s700)
                            // 膠囊形搜尋欄同樣改用自繪波紋，遮罩才會貼著圓角收邊。
                            .pressRipple(interactionSource = searchInteraction, shape = CircleShape)
                            .clickable(
                                interactionSource = searchInteraction,
                                indication = null,
                                onClick = onOpenSearch,
                            ),
                ) {
                    Row(
                        modifier =
                            Modifier.fillMaxSize().padding(start = Space.s250, end = Space.s100),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (useGlobalSearch()) strings.searchEverything else searchLabel,
                            style = MochiTheme.textStyles.bodyLarge,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        LayoutTools(noteLayout, onToggleLayout, onOpenSort)
                    }
                }
                Box(modifier = Modifier.size(Space.s700), contentAlignment = Alignment.Center) {
                    Avatar(
                        avatarPath = avatarPath,
                        size = TopBarButtonSize,
                        touchSize = TopBarButtonSize,
                        contentDescription = strings.profileTitle,
                        onClick = onOpenProfile,
                    )
                }
            }
            // 搜尋欄下方留白，讓頂欄下緣有呼吸空間。
            Spacer(modifier = Modifier.height(Space.s100))
        }
    }
}

/**
 * 多選頂欄用的小圓鈕：關閉、刪除、分享、匯出**全部走同一組尺寸與手感**。
 *
 * 為什麼多選態不能直接沿用 [TopBarCircleButton]：
 * - 那顆是 `MochiButtonStyle.Tonal`，底色是 `onSurface` 的 8% 疊加。多選頂欄原本的 動作鈕是 **Text
 *   樣式（無底色）**，直接換過去會多出四個圓底，整條頂欄變得很吵。
 * - 刪除鈕的圖示是 `error` 色。顏色必須留在呼叫端（那是語義、不是尺寸）， 所以這裡只收一個已經畫好的 [content]，不自作主張決定 tint。
 *
 * 尺寸與按壓倍率 仍讀同一組 `TopBar*` 常數：多選態與平常態的頂欄 是同一條欄的兩種面貌，兩邊的小鈕大小不一致，切換時會像換了一個 App。
 */
@Composable
fun TopBarTextButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    MochiIconButton(
        onClick = onClick,
        modifier = Modifier.size(TopBarButtonSize),
        style = MochiButtonStyle.Text,
        size = TopBarButtonSize,
        behavior = MochiButtonDefaults.behavior(pressScale = PRESSED_SCALE, follow = Space.s0),
        content = { content() },
    )
}

/** 搜尋膠囊裡的小圓形按鈕：32dp 容器，和側欄用同一種遮罩語言。 */
@Composable
fun CircleIconButton(icon: String, description: String, onClick: () -> Unit) {
    // 頂欄的排版／排序鈕與側欄同一套回縮，切到平板不會覺得換了一個元件。
    // 自繪 `pressScale` 與 `interactionSource` 一併移除，理由同 [RailButton]：
    // Mochi 按鈕自己有按壓回縮，疊兩層會變成雙回饋。
    val container = MochiTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val content = MochiTheme.colorScheme.onSurfaceVariant
    MochiIconButton(
        onClick = onClick,
        modifier = Modifier.size(Space.s400),
        style = MochiButtonStyle.Tonal,
        colors =
            MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
                .copy(container = container, content = content),
        behavior = MochiButtonDefaults.behavior(pressScale = PRESSED_SCALE, follow = Space.s0),
    ) {
        AnimatedIcon(icon = icon, description = description, iconSize = Space.s200)
    }
}

@Composable
private fun AnimatedIcon(icon: String, description: String, iconSize: Dp) {
    val enterSpec = AppMotion.defaultEffects<Float>()
    val exitSpec = AppMotion.fastEffects<Float>()
    AnimatedContent(
        targetState = icon,
        transitionSpec = { fadeIn(enterSpec).togetherWith(fadeOut(exitSpec)) },
        label = "rail-icon",
    ) { name ->
        MochiIonicon(
            name = name,
            // 交叉淡出中的舊圖不再重複報讀，無障礙只留目前這一顆。
            contentDescription = if (name == icon) description else null,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * 多選狀態的頂欄。
 *
 * 筆記頁與書庫頁共用同一個元件：左邊關閉、中間「已選 N 項」、右邊動作。 兩頁都可用的動作只有刪除，所以 delete 是固定參數；分享／匯出屬於筆記頁的 額外能力，放進
 * [secondaryActions] 插槽——書庫不傳，就不會出現按了沒用的圖示。
 *
 * **形狀必須是矩形（`RectangleShape`），不能是 `CircleShape`。** `CircleShape` 把四角裁成「短邊的一半」，一條 64dp 高、滿版寬的橫條會被裁成
 * 兩端各 32dp 的膠囊；而這條頂欄同時是 `pressRipple` 的裁切形狀來源之一， 一旦它跟著內容上移、被父層解讀成「另一種形狀」，長按時遮罩就會變成
 * 使用者回報的那個「很奇怪的膠囊」。頂欄本來就是貼邊的實心橫條，直角才對。
 */
@Composable
fun SelectionTopBar(
    count: Int,
    onClose: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryActions: @Composable RowScope.() -> Unit = {},
) {
    val strings = LocalAppStrings.current
    AppSurface(modifier = modifier.mochiNavOccluder(), color = MochiTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                modifier =
                    Modifier.fillMaxWidth().height(Space.s800).padding(horizontal = Space.s100),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 關閉與刪除改用 [TopBarTextButton]：多選態是頂欄的另一種面貌，
                // 小鈕尺寸要與平常態那兩顆（展開側欄、頭像）一致，切換時才不會像換了 App。
                TopBarTextButton(onClick = onClose) {
                    MochiIonicon(
                        name = AppIcons.Close,
                        contentDescription = strings.cancel,
                        modifier = Modifier.size(TopBarButtonIconSize),
                    )
                }
                Text(
                    text = strings.selectedCount(count),
                    style = MochiTheme.textStyles.titleMedium,
                    color = MochiTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                secondaryActions()
                // 刪除保留 error 色：顏色是語義，尺寸與手感才由 [TopBarTextButton] 統一。
                TopBarTextButton(onClick = onDelete) {
                    MochiIonicon(
                        name = AppIcons.Delete,
                        contentDescription = strings.delete,
                        modifier = Modifier.size(TopBarButtonIconSize),
                        tint = MochiTheme.colorScheme.error,
                    )
                }
            }
            Spacer(modifier = Modifier.height(Space.s150))
        }
    }
}

// ── 加號選單 ──────────────────────────────────────────────────────────────

/** 加號展開的一列：圖示 + 文字 + 動作。 */
class FabMenuEntry(val icon: String, val label: String, val onClick: () -> Unit)

// ── 常駐側欄 ──────────────────────────────────────────────────────────────

/** 依目前視窗決定導覽方式，避免手機橫向誤開側欄。 */
internal fun hasRoomForSidebar(widthDp: Int, heightDp: Int) = widthDp >= 840 && heightDp >= 480

val LocalSideBarPresent = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
fun useExpandedSideBar(): Boolean =
    with(LocalConfiguration.current) { hasRoomForSidebar(screenWidthDp, screenHeightDp) }

@Composable
internal fun useGlobalSearch(): Boolean =
    useExpandedSideBar() || LocalConfiguration.current.smallestScreenWidthDp >= 600

val SideBarWidth = 256.dp

/**
 * 主導覽：現在在哪一頁、要去哪一頁。
 *
 * 抽屜（手機、平板豎屏）與常駐側欄（平板橫屏）讀**同一份**：兩邊各寫一份清單， 早晚會出現「抽屜有統計、側欄沒有」這種漂移，而使用者只會覺得其中一個壞了。
 */
class HomeNav(
    val searchSelected: Boolean,
    val onOpenSearch: (() -> Unit)?,
    val notesSelected: Boolean,
    val notebookSelected: Boolean,
    val librarySelected: Boolean,
    val statsSelected: Boolean,
    /** 站在設定（含主題／字體／字典…這些子頁）時亮著「設定」。 */
    val settingsSelected: Boolean = false,
    val helpSelected: Boolean = false,
    /** 支持作者頁也算「作者」。 */
    val authorSelected: Boolean = false,
    /** 統計整個關掉時不收這一列：留一個點了什麼都不能做的入口，比沒有更糟。 */
    val showStats: Boolean,
    val onOpenNotes: () -> Unit,
    val onOpenNotebooks: () -> Unit,
    val onOpenLibrary: () -> Unit,
    val onOpenStats: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenHelp: () -> Unit,
    val onOpenAuthor: () -> Unit,
)

/** 導覽組：去哪裡。統計可在設定裡關掉，關了就不長這一列。 */
private fun HomeNav.primaryEntries(strings: AppStrings): List<DrawerEntry> = buildList {
    onOpenSearch?.let {
        add(DrawerEntry(AppIcons.Search, strings.searchPageTitle, searchSelected, it))
    }
    add(DrawerEntry(AppIcons.Note, strings.allNotes, notesSelected, onOpenNotes))
    add(DrawerEntry(AppIcons.Folder, strings.notebooks, notebookSelected, onOpenNotebooks))
    add(DrawerEntry(AppIcons.MenuBook, strings.library, librarySelected, onOpenLibrary))
    if (showStats) {
        add(DrawerEntry(AppIcons.Insights, strings.stats, statsSelected, onOpenStats))
    }
    // 「資料夾」（書庫的資料夾管理）不再放這裡。
    //
    // 它是**動作**而不是目的地：點下去只是跳到書庫並彈出資料夾面板。
    // 放在導覽組裡會有兩個問題——一是它跟上面幾個真正的目的地混在一起，
    // 二是它永遠不帶選中狀態，在一排有膠囊高光的列之間看起來像壞掉了。
    // 改放到「設定 → 筆記／書庫存放位置」那一組，跟筆記的資料夾入口並排。
}

/** 動作與設定組：不帶選中狀態，點完就離開（或開一個面板）。 */
private fun HomeNav.secondaryEntries(strings: AppStrings): List<DrawerEntry> =
    listOf(
        // 「更換資料夾」搬到「設定」裡面了：側欄與抽屜只留真正的目的地。
        DrawerEntry(AppIcons.Settings, strings.settings, settingsSelected, onOpenSettings),
        DrawerEntry(AppIcons.HelpOutline, strings.help, helpSelected, onOpenHelp),
        // 作者頁排在說明之後、同一組裡：兩者都是「看資料」，但作者頁是獨立目的地。
        DrawerEntry(AppIcons.Person, strings.authorTitle, authorSelected, onOpenAuthor),
    )

/** 搜尋和其他目的地共用導覽列。排版與排序只在清單頁顯示。 */
@Composable
fun HomeSideBar(
    avatarPath: String,
    /** 個人名片上的暱稱；沒填就顯示「個人名片」，不留一行空白。 */
    nickname: String,
    nav: HomeNav,
    layout: NoteLayout,
    onToggleLayout: () -> Unit,
    onOpenSort: () -> Unit,
    onOpenProfile: () -> Unit,
    pageTools: Boolean = true,
) {
    val strings = LocalAppStrings.current
    // M3 的區域配色：內容區用 `surface`，**導覽區用 `surface container`**。
    // 深色模式下兩者差 12 個 tone（8 對 20），一眼就看得出左邊是一條獨立的欄。
    //
    // 形狀是矩形：這是一條滿高的欄，`CircleShape` 會把 256dp 寬的短邊當半徑、
    // 裁出 128dp 的四角——整條欄會變成一片奇怪的圓角，長按時遮罩更是完全對不上。
    AppSurface(
        modifier = Modifier.fillMaxHeight().width(SideBarWidth),
        color = MochiTheme.colorScheme.surfaceContainer,
    ) {
        Row(modifier = Modifier.fillMaxHeight()) {
            Column(
                modifier =
                    Modifier.fillMaxHeight()
                        .width(SideBarWidth)
                        .statusBarsPadding()
                        .appNavigationBarsPadding()
                        // M3 導覽欄的水平內距 12dp：選中指示器與欄緣之間那一圈留白。
                        .padding(horizontal = Space.s150, vertical = Space.s200),
                horizontalAlignment = Alignment.Start,
            ) {
                // 固定標頭高度，切換到沒有排版工具的頁面時，導覽列的位置不變。
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(Space.s600)
                            .padding(start = Space.s150, end = Space.s100),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = strings.appName,
                        style = MochiTheme.textStyles.titleLarge,
                        color = MochiTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (pageTools) {
                        LayoutTools(layout, onToggleLayout, onOpenSort)
                    }
                }
                Spacer(modifier = Modifier.height(Space.s150))

                // 中段可捲：橫屏高度有限，大字号時最後幾列不能就這樣被切掉。
                Column(
                    modifier =
                        Modifier.weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(
                                rememberScrollState(),
                                flingBehavior = MochiScrollDefaults.flingBehavior(),
                            ),
                    verticalArrangement = Arrangement.spacedBy(Space.s50),
                ) {
                    nav.primaryEntries(strings).forEach { entry ->
                        SideBarRow(
                            icon = entry.icon,
                            label = entry.label,
                            selected = entry.selected,
                            onClick = entry.onClick,
                        )
                    }
                    SideBarDivider()
                    nav.secondaryEntries(strings).forEach { entry ->
                        SideBarRow(
                            icon = entry.icon,
                            label = entry.label,
                            // 這一組也有選中狀態：站在設定／說明／作者頁時要亮對應那一列。
                            // 之前漏傳 selected，三頁點進去都沒有膠囊高光。
                            selected = entry.selected,
                            onClick = entry.onClick,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(Space.s150))

                // 個人入口固定在底部：位置不動，眼睛不必每次重新找。
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.s150),
                    modifier = Modifier.padding(start = Space.s150),
                ) {
                    Avatar(
                        avatarPath = avatarPath,
                        size = Space.s500,
                        contentDescription = strings.profileTitle,
                        onClick = onOpenProfile,
                    )
                    Text(
                        text = nickname.ifBlank { strings.profileTitle },
                        style = MochiTheme.textStyles.bodyMedium,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            AppVerticalDivider()
        }
    }
}

/** 側欄分組之間的髮絲線：導覽、本頁動作、設定是三個不同性質的群組。 */
@Composable
private fun SideBarDivider() {
    AppDivider(
        modifier = Modifier.padding(horizontal = Space.s100, vertical = Space.s50),
        color = MochiTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun SideBarRow(icon: String, label: String, selected: Boolean, onClick: () -> Unit) {
    MochiSidebarItem(
        title = label,
        modifier = Modifier.mochiPressDeform(scale = PRESSED_SCALE, follow = Space.s0),
        selected = selected,
        onClick = onClick,
        leading = { MochiIonicon(name = icon, contentDescription = null) },
    )
}

/** 遮罩的點擊回饋是整層淡出，避免在整個視窗上再繪製波紋。 */
@Composable
internal fun FabMenuScrim(expanded: Boolean, onDismiss: () -> Unit) {
    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(AppMotion.defaultEffects()),
        exit = fadeOut(AppMotion.fastEffects()),
    ) {
        Box(
            Modifier.fillMaxSize()
                .background(MochiTheme.colorScheme.scrim.copy(alpha = 0.32f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
        )
    }
}

@Composable
internal fun FabMenuItems(entries: List<FabMenuEntry>, expanded: Boolean) {
    val spatial =
        if (expanded) AppMotion.defaultSpatial<Float>() else AppMotion.fastSpatial<Float>()
    val fade = if (expanded) AppMotion.defaultEffects<Float>() else AppMotion.fastEffects<Float>()
    AnimatedVisibility(
        visible = expanded,
        enter = EnterTransition.None,
        exit = ExitTransition.None,
    ) {
        // 共用進度，靠加號的列先展開、最後收回。快速反向時從當前位置接續，無延遲任務。
        val motion by
            transition.animateFloat({ spatial }, label = "fab-spread") {
                if (it == EnterExitState.Visible) 1f else 0f
            }
        val opacity by
            transition.animateFloat({ fade }, label = "fab-fade") {
                if (it == EnterExitState.Visible) 1f else 0f
            }
        Column(
            horizontalAlignment = Alignment.End,
            modifier = if (expanded) Modifier else Modifier.clearAndSetSemantics {},
        ) {
            entries.forEachIndexed { index, entry ->
                val distance = entries.lastIndex - index
                val offset = 0.32f * distance / entries.lastIndex.coerceAtLeast(1)
                FabMenuItem(
                    icon = entry.icon,
                    label = entry.label,
                    onClick = { if (expanded) entry.onClick() },
                    modifier =
                        Modifier.graphicsLayer {
                                val remaining =
                                    1f - ((motion - offset) / (1f - offset)).coerceIn(0f, 1f)
                                transformOrigin = TransformOrigin(0.84f, 1f)
                                scaleX = 1f - 0.14f * remaining
                                scaleY = scaleX
                                translationY = size.height * (0.45f + distance * 0.35f) * remaining
                                alpha = ((opacity - offset) / (1f - offset)).coerceIn(0f, 1f)
                            }
                            .padding(top = Space.s75),
                )
            }
        }
    }
}

/**
 * 加號選單的一列：圖示 + 文字，整列貼右。
 *
 * 走 **Mochi 的 `MochiButton`（Tonal 樣式）**，不是自繪底 + 自繪波紋：
 * - 這兩列是「加號展開之後真正被按下去的按鈕」。原本這裡只畫了底色與文字， **沒有任何 `clickable`**——`onClick` 傳進來就被丟掉，兩個主頁的加號選單
 *   （匯入文件／新增筆記、新增資料夾／匯入書籍）因此在真機上完全按不動。
 * - 自繪一個「看起來像按鈕」的 `AppSurface` 再加 `pressRipple`，會變成 App 裡 第二套按壓語義（`MochiButton` 是「放大 + 指尖發光 +
 *   跟手」，`pressRipple` 是「縮小 + 圓形波紋」）。這兩列是這個 App 最常按的動作之一，應該跟其他按鈕一致。
 * - 最小寬度 144dp 是**排版**需求（整列右緣要切齊，不能像階梯）， 由 `defaultMinSize` 的等效寫法 `widthIn` 保留，不影響 Mochi 的形狀。
 */
@Composable
private fun FabMenuItem(
    icon: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MochiButton(
        cornerRadius = Space.s125,
        onClick = onClick,
        modifier = modifier.widthIn(min = 144.dp),
        style = MochiButtonStyle.Tonal,
        content = {
            MochiIonicon(
                name = icon,
                contentDescription = null,
                modifier = Modifier.size(Space.s250),
            )
            Text(text = label, style = MochiTheme.textStyles.bodyLarge)
        },
    )
}

// ── 抽屜 ──────────────────────────────────────────────────────────────────

/**
 * 抽屜裡的一列。
 *
 * 抽屜的內容是固定的幾列，不是依頁面拼出來的。既然內容固定，就用資料描述、 一次畫完——手寫好幾段幾乎一樣的 NavigationDrawerItem，改一次順序就要動好幾個地方。
 */
private class DrawerEntry(
    val icon: String,
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
)

/** 浮動抽屜和常駐側欄共用導覽資料，MochiSidebarLayout 處理拖曳和系統返回。 */
@Composable
fun HomeDrawer(nav: HomeNav) {
    val strings = LocalAppStrings.current
    Column(
        modifier =
            Modifier.fillMaxHeight()
                .verticalScroll(
                    rememberScrollState(),
                    flingBehavior = MochiScrollDefaults.flingBehavior(),
                )
                .padding(horizontal = Space.s150, vertical = Space.s200),
        verticalArrangement = Arrangement.spacedBy(Space.s50),
    ) {
        Text(
            text = strings.appName,
            style = MochiTheme.textStyles.headlineMedium,
            color = MochiTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = Space.s150, vertical = Space.s200),
        )
        nav.primaryEntries(strings).forEach { entry ->
            SideBarRow(entry.icon, entry.label, entry.selected, entry.onClick)
        }
        SideBarDivider()
        nav.secondaryEntries(strings).forEach { entry ->
            SideBarRow(entry.icon, entry.label, entry.selected, entry.onClick)
        }
    }
}

/** 加號旋轉和圓角共用同一個彈簧，快速反向時從當前形狀接續。 */
@Composable
internal fun AddMenuButton(expanded: Boolean, label: String, onToggle: () -> Unit) {
    val progress by
        animateFloatAsState(
            targetValue = if (expanded) 1f else 0f,
            animationSpec = AppMotion.defaultSpatial(),
            label = "add-menu",
        )
    val size = 64.dp
    val corner = 20.dp + (size / 2 - 20.dp) * progress.coerceIn(0f, 1f)
    // MochiFloatingActionButton 固定圓形，改用它底層的 MochiIconButton 保留按壓回饋。
    MochiIconButton(
        onClick = onToggle,
        modifier = Modifier.mochiNavOccluder(),
        size = size,
        cornerRadius = corner,
        style = MochiButtonStyle.Filled,
        behavior = MochiButtonDefaults.heroBehavior(),
    ) {
        MochiIonicon(
            name = AppIcons.Add,
            contentDescription = if (expanded) LocalAppStrings.current.cancel else label,
            modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = 45f * progress },
        )
    }
}
