package com.yuzlyn.mdeditor.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiButtonStyle
import com.yuzlyn.mdeditor.ui.theme.AppDivider
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.navigation.MochiSidebarItem
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.AppSurfaceFill
import com.yuzlyn.mdeditor.ui.theme.contentColorFor
import ui.feice.mochi.basic.Text
import com.yuzlyn.mdeditor.ui.theme.AppVerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.settings.NoteLayout
import com.yuzlyn.mdeditor.ui.i18n.AppStrings
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.screen.Avatar
import com.yuzlyn.mdeditor.ui.theme.Space
import kotlinx.coroutines.delay
import com.yuzlyn.mdeditor.ui.theme.AppMotion

/**
 * 兩個主頁（全部筆記、書庫）共用的外殼零件。
 *
 * 這些不是「通用元件」，而是**主頁這個層級**的固定語言：圓形淡色按鈕、
 * 左側抽屜、加號展開的膠囊選單。放在一起才不會兩頁各寫一套、久了走形。
 */

// ── 頂欄兩側的小圓鈕（展開側欄、頭像）────────────────────────────────────
//
// 使用者要的是「平常同比例縮小、按住放大回原本大小」：頂欄那條搜尋膠囊兩端
// 各站一顆 48dp 的圓鈕，平常太搶眼。改成靜止時**與頭像原本的回縮同一個比例**
// （48dp × 0.88 = 42.24dp），按住時用同一個倍率的倒數放大回 48dp，鬆手再縮回。
//
// 為什麼不把縮小做成「版面變小、按下去版面再變大」：
//   1. 頂欄是 `Row` + `weight(1f)` 的搜尋膠囊，兩側版面一變，膠囊寬度就跟著跳，
//      按一下整條搜尋欄都會抖一下。
//   2. Mochi 的按壓回饋本來就是 `graphicsLayer` 縮放（`MochiButtonBehavior.pressScale`），
//      只動繪製不動版面。沿用同一個機制，App 裡仍然只有**一套**按壓語義。

/**
 * 頂欄小圓鈕的靜止直徑：和頭像原本按下去的回縮比例相同（48dp × [PRESSED_SCALE]）。
 *
 * 取同一個數字，兩顆按鈕的「小」才是同一種小——不是各自挑一個順眼的尺寸。
 */
val TopBarButtonSize = Space.s600 * PRESSED_SCALE

/** 靜止時的圖示直徑：24dp 跟著同比例縮小，按下去放大時也不會撐出圓形。 */
val TopBarButtonIconSize = Space.s300 * PRESSED_SCALE

/**
 * 頂欄小圓鈕的按壓縮放：靜止尺寸 × 1/0.88 = 原本的 48dp。
 *
 * 這裡刻意的不是「Mochi 預設 1.08」而是 `1 / PRESSED_SCALE`：使用者要的是
 * 「按住回到**未修改**的大小」。用倒數才能讓放大後的直徑精準落在 48dp，
 * 換一個好看的常數（例如 1.2）就會多放大到 50.7dp。
 */
val TopBarPressScale = 1f / PRESSED_SCALE

/**
 * 頂欄小圓鈕允許的每邊放大上限。
 *
 * Mochi 的 `ButtonVisual` 會把按壓縮放鉗在 `1 + 2 × maxGrow / 按鈕寬度`：
 * 42.24dp 的鈕要放大到 1.136 倍，每邊至少得留 `0.136 × 42.24 / 2 ≈ 2.9dp`。
 * 取 4dp（Mochi `behavior()` 自己的預設值）兩顆都一定過得了這道鉗位。
 */
val TopBarButtonMaxGrow = 4.dp

/**
 * 側欄裡的一顆圓形按鈕：統一的 48dp 容器 + 24dp 圖示。
 *
 * 預設值就是側欄與統計頁用的尺寸；頂欄（搜尋態與多選態）改用 [TopBarCircleButton]，
 * 由它把尺寸與按壓倍率換成「靜止 42.24dp、按住放大回 48dp」。
 */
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
    /** 按壓縮放；`null` 表示用 Mochi 預設的 1.08（按住放大）。 */
    pressScale: Float? = null,
    /** 每邊最多長出多少：Mochi 用它把 [pressScale] 鉗在合理範圍。 */
    maxGrow: Dp = 2.dp
) {
    // 選中／取消選中走 effects spring：顏色不能彈，換頁的那一下才不會「啪」地跳色。
    //
    // `animateColorAsState` 要的是 `AnimationSpec<Color>`；AppMotion 的 token 靜態型別是
    // `FiniteAnimationSpec<Float>`，所以型別參數必須明寫成 `Color`——這裡是唯一一處
    // 「顏色」而不是「透明度」的用法。
    val container by animateColorAsState(
        targetValue = if (emphasized) {
            MochiTheme.colorScheme.secondaryContainer
        } else {
            // 本 App 的主題把 surface / surfaceContainer* 全部映射成同一個顏色，
            // 用 container 色階會「有遮罩但看不見」。改用 onSurface 的淡色疊加，
            // 任何背景、任何紙色下都保證有圓形底。
            MochiTheme.colorScheme.onSurface.copy(alpha = 0.08f)
        },
        animationSpec = AppMotion.defaultEffects<Color>(),
        label = "rail-container"
    )
    val content by animateColorAsState(
        targetValue = if (emphasized) {
            MochiTheme.colorScheme.onSecondaryContainer
        } else {
            MochiTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = AppMotion.defaultEffects<Color>(),
        label = "rail-content"
    )
    // 這裡**不再**疊自繪的 `pressScale`，也不傳 `interactionSource`。
    //
    // 原因有二，兩者都跟「版面不變」有關：
    //  1. Mochi 的 `MochiIconButton` 沒有 `interactionSource` 參數，它自己用
    //     `MochiButtonBehavior.pressScale` 做按壓回縮；若再疊一層自繪縮放，
    //     就會變成兩套按壓回饋（本專案禁止嵌套雙回饋）。
    //  2. 沒有共用的 `InteractionSource`，`pressScale` 收不到事件，等於失效；
    //     留著只會讓下一個讀到這裡的人以為它有效。
    //
    // 側欄與統計頁維持 48dp / 24dp，按下去放大（Mochi 預設 pressScale = 1.08）：
    // 它代表「把東西打開／推出去」，和頭像「按下去縮小」（見 ProfileScreen.Avatar）
    // 刻意相反。不要為了「統一」把這裡改成縮小——那會讓展開鈕看起來像在收起來。
    //
    // 頂欄那兩顆走 [TopBarCircleButton]：靜止更小、按壓倍率大於 1（按住回到原本大小）。
    // 那是「尺寸」和「手感」兩個獨立參數，不是第二套按壓語義——機制仍是同一個
    // `MochiButtonBehavior.pressScale`，只是倍率不同。
    MochiIconButton(
        onClick = onClick,
        modifier = Modifier.size(size),
        style = MochiButtonStyle.Tonal,
        colors = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
            .copy(container = container, content = content),
        // 圓鈕放大不該長出邊角：每邊最多 maxGrow（預設 2dp）。
        // pressScale 傳 null 時走 Mochi 預設（1.08，按住放大）——側欄與統計頁就是這個。
        behavior = if (pressScale == null) {
            MochiButtonDefaults.behavior(maxGrow = maxGrow)
        } else {
            MochiButtonDefaults.behavior(pressScale = pressScale, maxGrow = maxGrow)
        },
    ) {
        AnimatedIcon(icon = icon, description = description, iconSize = iconSize)
    }
}

/**
 * 頂欄兩側的小圓鈕：**靜止 42.24dp，按住放大回 48dp，鬆手縮回**。
 *
 * 展開側欄與頭像共用這個函式，尺寸與手感就不會各寫一份而走形。
 * 只有「按住回到原本大小」這一種行為：`MochiIconButton` 的 `pressScale`
 * 由 Mochi 自己的 spatial spring 帶，App 不另外寫縮放曲線。
 */
@Composable
fun TopBarCircleButton(
    icon: String,
    description: String,
    onClick: () -> Unit
) {
    RailButton(
        icon = icon,
        description = description,
        onClick = onClick,
        size = TopBarButtonSize,
        iconSize = TopBarButtonIconSize,
        pressScale = TopBarPressScale,
        maxGrow = TopBarButtonMaxGrow
    )
}

/**
 * 多選頂欄用的小圓鈕：關閉、刪除、分享、匯出**全部走同一組尺寸與手感**。
 *
 * 為什麼多選態不能直接沿用 [TopBarCircleButton]：
 *  - 那顆是 `MochiButtonStyle.Tonal`，底色是 `onSurface` 的 8% 疊加。多選頂欄原本的
 *    動作鈕是 **Text 樣式（無底色）**，直接換過去會多出四個圓底，整條頂欄變得很吵。
 *  - 刪除鈕的圖示是 `error` 色。顏色必須留在呼叫端（那是語義、不是尺寸），
 *    所以這裡只收一個已經畫好的 [content]，不自作主張決定 tint。
 *
 * 尺寸、按壓倍率與 `maxGrow` 仍讀同一組 `TopBar*` 常數：多選態與平常態的頂欄
 * 是同一條欄的兩種面貌，兩邊的小鈕大小不一致，切換時會像換了一個 App。
 */
@Composable
fun TopBarTextButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    MochiIconButton(
        onClick = onClick,
        modifier = Modifier.size(TopBarButtonSize),
        style = MochiButtonStyle.Text,
        size = TopBarButtonSize,
        behavior = MochiButtonDefaults.behavior(
            pressScale = TopBarPressScale,
            maxGrow = TopBarButtonMaxGrow
        ),
        content = { content() }
    )
}

/** 搜尋膠囊裡的小圓形按鈕：32dp 容器，和側欄用同一種遮罩語言。 */
@Composable
fun CircleIconButton(
    icon: String,
    description: String,
    onClick: () -> Unit
) {
    // 頂欄的排版／排序鈕與側欄同一套回縮，切到平板不會覺得換了一個元件。
    // 自繪 `pressScale` 與 `interactionSource` 一併移除，理由同 [RailButton]：
    // Mochi 按鈕自己有按壓回縮，疊兩層會變成雙回饋。
    val container = MochiTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val content = MochiTheme.colorScheme.onSurfaceVariant
    MochiIconButton(
        onClick = onClick,
        modifier = Modifier.size(Space.s400),
        style = MochiButtonStyle.Tonal,
        colors = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
            .copy(container = container, content = content),
        behavior = MochiButtonDefaults.behavior(maxGrow = 2.dp),
    ) {
        AnimatedIcon(icon = icon, description = description, iconSize = Space.s200)
    }
}

/**
 * 圖示換相：排版鈕在「瀑布流／列表」之間切換時，兩個 Icon 交叉淡入淡出並略微縮放，
 * 取代原本瞬間換圖的硬切。
 *
 * 出場用 fast effects（先清掉），入場用 default effects + default spatial；
 * 不用 tween，速度差就是節奏。`SizeTransform(clip = false)` 讓 24dp/16dp 的
 * 圖示在縮放過程不會被按鈕的內容槽裁掉。
 *
 * 入場／出場的 spec 先在組合範圍內讀成 val：`transitionSpec` 是轉場當下才呼叫的
 * 普通 lambda，而 Mochi 的動效 token 是 @Composable getter，在裡面讀會編不過。
 */
@Composable
private fun AnimatedIcon(icon: String, description: String, iconSize: Dp) {
    val enterSpec = AppMotion.defaultSpatial<Float>()
    val exitSpec = AppMotion.fastSpatial<Float>()
    AnimatedContent(
        targetState = icon,
        transitionSpec = {
            (
                fadeIn(enterSpec) +
                    scaleIn(initialScale = 0.72f, animationSpec = enterSpec)
                ).togetherWith(
                fadeOut(exitSpec) +
                    scaleOut(targetScale = 0.72f, animationSpec = exitSpec)
                ).using(SizeTransform(clip = false))
        },
        label = "rail-icon"
    ) { name ->
        MochiIonicon(
            name = name,
            // 交叉淡出中的舊圖不再重複報讀，無障礙只留目前這一顆。
            contentDescription = if (name == icon) description else null,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * 多選狀態的頂欄。
 *
 * 筆記頁與書庫頁共用同一個元件：左邊關閉、中間「已選 N 項」、右邊動作。
 * 兩頁都可用的動作只有刪除，所以 delete 是固定參數；分享／匯出屬於筆記頁的
 * 額外能力，放進 [secondaryActions] 插槽——書庫不傳，就不會出現按了沒用的圖示。
 *
 * **形狀必須是矩形（`RectangleShape`），不能是 `CircleShape`。**
 * `CircleShape` 把四角裁成「短邊的一半」，一條 64dp 高、滿版寬的橫條會被裁成
 * 兩端各 32dp 的膠囊；而這條頂欄同時是 `pressRipple` 的裁切形狀來源之一，
 * 一旦它跟著內容上移、被父層解讀成「另一種形狀」，長按時遮罩就會變成
 * 使用者回報的那個「很奇怪的膠囊」。頂欄本來就是貼邊的實心橫條，直角才對。
 */
@Composable
fun SelectionTopBar(
    count: Int,
    onClose: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryActions: @Composable RowScope.() -> Unit = {}
) {
    val strings = LocalAppStrings.current
    AppSurface(modifier = modifier, color = MochiTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Space.s800)
                    .padding(horizontal = Space.s100),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 關閉與刪除改用 [TopBarTextButton]：多選態是頂欄的另一種面貌，
                // 小鈕尺寸要與平常態那兩顆（展開側欄、頭像）一致，切換時才不會像換了 App。
                TopBarTextButton(onClick = onClose) {
                    MochiIonicon(
                        name = AppIcons.Close,
                        contentDescription = strings.cancel,
                        modifier = Modifier.size(TopBarButtonIconSize)
                    )
                }
                Text(
                    text = strings.selectedCount(count),
                    style = MochiTheme.textStyles.titleMedium,
                    color = MochiTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                secondaryActions()
                // 刪除保留 error 色：顏色是語義，尺寸與手感才由 [TopBarTextButton] 統一。
                TopBarTextButton(onClick = onDelete) {
                    MochiIonicon(
                        name = AppIcons.Delete,
                        contentDescription = strings.delete,
                        modifier = Modifier.size(TopBarButtonIconSize),
                        tint = MochiTheme.colorScheme.error
                    )
                }
            }
            Spacer(modifier = Modifier.height(Space.s150))
        }
    }
}

// ── 加號選單 ──────────────────────────────────────────────────────────────

/** 加號展開的一列：圖示 + 文字 + 動作。 */
class FabMenuEntry(
    val icon: String,
    val label: String,
    val onClick: () -> Unit
)


// ── 常駐側欄 ──────────────────────────────────────────────────────────────

/**
 * 側欄要不要展開。
 *
 * 條件是「夠寬 **而且** 是橫屏」，兩者缺一不可：
 * - 只看到寬度：1024dp 的平板豎屏也會展開，256dp 的側欄就吃掉四分之一，
 *   而豎屏本來就有完整的高度可以放頂欄。
 * - 只看到方向：橫屏手機（約 900×400dp）也會展開，內容只剩 600dp 出頭，得不償失。
 *
 * 收回的是頂欄形態（搜尋膠囊、排版、排序、頭像），不是另一條窄軌：
 * 這一版沒有第二種側欄，少一種形態就少一處要對齊的地方。
 * 判斷仍用 `LocalConfiguration`：`BoxWithConstraints` 第一幀可能量到 0，
 * 會讓側欄先以 0 寬出現再撐開，閃一下。
 */
@Composable
fun useExpandedSideBar(): Boolean {
    val config = LocalConfiguration.current
    return config.screenWidthDp >= 840 && config.screenWidthDp > config.screenHeightDp
}

/**
 * 常駐側欄寬度。
 *
 * 取 **M3 的展開態導航欄（expanded navigation rail）256dp**：這一欄放的是圖示 + 文字的一列列導覽，
 * 不是 360dp 的抽屜內容；80dp 的收合態窄軌放不下搜尋欄，360dp 又會把 1205dp 的橫屏逼到只剩 845dp。
 *
 * **我的設計決定（不在 M3 規格內）**：把「搜尋欄」也放進這條導覽欄。M3 的展開態導航欄沒有搜尋，
 * 但筆記與書庫的搜尋是這一類 App 最常用的一個動作，放進常駐欄比留在頂欄少一次視線往返。
 */
val SideBarWidth = 256.dp

/**
 * 側欄上半部那個搜尋位置。
 *
 * 兩頁共用同一個位置、同一種外觀，但行為不同：書庫的書全在記憶體裡，就地輸入過濾最快；
 * 筆記的搜尋是一整頁（有篩選、有高亮預覽），側欄只當入口。
 * 用密封介面而不是一堆 nullable 參數，是因為**兩種形態互斥**：
 * 同時傳 query 與 onClick 是無意義的組合，型別上就讓它不存在。
 */
sealed interface SideBarSearch {
    /** 就地輸入（書庫）。 */
    class Field(
        val query: String,
        val placeholder: String,
        val onQueryChange: (String) -> Unit
    ) : SideBarSearch

    /** 跳去搜尋頁（筆記）。 */
    class Entry(val label: String, val onClick: () -> Unit) : SideBarSearch
}

/**
 * 主導覽：現在在哪一頁、要去哪一頁。
 *
 * 抽屜（手機、平板豎屏）與常駐側欄（平板橫屏）讀**同一份**：兩邊各寫一份清單，
 * 早晚會出現「抽屜有統計、側欄沒有」這種漂移，而使用者只會覺得其中一個壞了。
 */
class HomeNav(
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
    val onOpenAuthor: () -> Unit
)

/** 導覽組：去哪裡。統計可在設定裡關掉，關了就不長這一列。 */
private fun HomeNav.primaryEntries(strings: AppStrings): List<DrawerEntry> = buildList {
    add(DrawerEntry(AppIcons.Note, strings.allNotes, notesSelected, onOpenNotes))
    add(DrawerEntry(AppIcons.Folder, strings.notebooks, notebookSelected, onOpenNotebooks))
    add(
        DrawerEntry(
            AppIcons.MenuBook,
            strings.library,
            librarySelected,
            onOpenLibrary
        )
    )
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
private fun HomeNav.secondaryEntries(strings: AppStrings): List<DrawerEntry> = listOf(
    // 「更換資料夾」搬到「設定」裡面了：側欄與抽屜只留真正的目的地。
    DrawerEntry(AppIcons.Settings, strings.settings, settingsSelected, onOpenSettings),
    DrawerEntry(AppIcons.HelpOutline, strings.help, helpSelected, onOpenHelp),
    // 作者頁排在說明之後、同一組裡：兩者都是「看資料」，但作者頁是獨立目的地。
    DrawerEntry(AppIcons.Person, strings.authorTitle, authorSelected, onOpenAuthor)
)

/**
 * 平板（橫屏、≥840dp）常駐側欄。
 *
 * 這一條**就是導覽本身**，不是「點開才有東西」的抽屜：橫屏時左邊一直站著，
 * 全部筆記／筆記本／書庫／統計／資料夾都在這裡直接點，不必先按一顆展開鈕。
 * 手機與平板豎屏沒有它，走頂欄 + 模态抽屜（兩邊讀同一份 [HomeNav]）。
 *
 * 幾個刻意的取捨：
 * - 選中列用 `secondaryContainer` 膠囊，是這一欄唯一「有狀態」的顏色；
 *   搜尋、排版、排序、設定都不帶色，否則整條欄會有四、五個東西同時在喊「選我」。
 * - 一列 48dp、圖示 + 文字：260dp 的寬度足夠寫清楚，不該再讓使用者在平板上猜圖示。
 * - 中間那一段（導覽 + 本頁動作 + 設定）可以捲：橫屏只有 750dp 高，
 *   再加上大字号，固定高度一定會切掉最後一列。
 * - 底色用 `surfaceContainerLow`：和內容區的 `surface` 差一階，深色模式下這一階
 *   （tone 18 對 8）足以看出「左邊是一條獨立的欄」，不必再加陰影。
 */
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
    search: SideBarSearch,
    /**
     * 排版與排序是「主頁」的動作：在設定、統計、說明這些頁面上按了沒有意義，
     * 所以那些頁面只留搜尋，不讓一排按鈕裡藏著兩個按了沒反應的。
     */
    pageTools: Boolean = true
) {
    val strings = LocalAppStrings.current
    // 書庫：搜尋是一個圖示，點開才變成輸入框。筆記：圖示直接跳搜尋頁（search 是 Entry）。
    val searchField = search as? SideBarSearch.Field
    // 已經有搜尋條件時，側欄預設就該是展開的：側欄在進出全屏時會被重建，
    // 若收着，清單卻還被一個看不見的關鍵字過濾著——使用者只會覺得「書不見了」。
    var searchExpanded by remember {
        mutableStateOf(searchField != null && searchField.query.isNotEmpty())
    }
    val searchLabel = when (search) {
        is SideBarSearch.Field -> search.placeholder
        is SideBarSearch.Entry -> search.label
    }
    // M3 的區域配色：內容區用 `surface`，**導覽區用 `surface container`**。
    // 深色模式下兩者差 12 個 tone（8 對 20），一眼就看得出左邊是一條獨立的欄。
    //
    // 形狀是矩形：這是一條滿高的欄，`CircleShape` 會把 256dp 寬的短邊當半徑、
    // 裁出 128dp 的四角——整條欄會變成一片奇怪的圓角，長按時遮罩更是完全對不上。
    AppSurface(
        modifier = Modifier
            .fillMaxHeight()
            .width(SideBarWidth),
        color = MochiTheme.colorScheme.surfaceContainer
    ) {
        Row(modifier = Modifier.fillMaxHeight()) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(SideBarWidth)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    // M3 導覽欄的水平內距 12dp：選中指示器與欄緣之間那一圈留白。
                    .padding(horizontal = Space.s150, vertical = Space.s200),
                horizontalAlignment = Alignment.Start
            ) {
                // 標頭只剩應用名：這一版沒有「展開」這個動作，硬留一顆選單鈕
                // 只會讓人以為側欄還能再展開一次。
                Text(
                    text = strings.appName,
                    style = MochiTheme.textStyles.titleLarge,
                    color = MochiTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = Space.s150, top = Space.s100)
                )

                Spacer(modifier = Modifier.height(Space.s200))

                // 搜尋、排版、排序排成一列圓鈕：三個都是「這一頁的動作」，不是目的地，
                // 佔一整條 48dp 的搜尋欄只是把下面的導覽往下推。
                if (searchField != null && searchExpanded) {
                    SideBarSearchField(
                        field = searchField,
                        onClose = {
                            // 收起就一併清掉條件：否則清單還被一個看不見的關鍵字過濾著。
                            searchField.onQueryChange("")
                            searchExpanded = false
                        }
                    )
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Space.s100),
                        modifier = Modifier.padding(start = Space.s50)
                    ) {
                        RailButton(
                            icon = AppIcons.Search,
                            description = searchLabel,
                            onClick = {
                                // 書庫的搜尋是就地過濾，展開成輸入框；其餘頁面直接跳搜尋頁。
                                if (searchField != null) {
                                    searchExpanded = true
                                } else {
                                    (search as? SideBarSearch.Entry)?.onClick?.invoke()
                                }
                            }
                        )
                        if (pageTools) {
                            RailButton(
                                icon = if (layout == NoteLayout.MASONRY) {
                                    AppIcons.ViewList
                                } else {
                                    AppIcons.GridView
                                },
                                description = strings.toggleLayout,
                                onClick = onToggleLayout
                            )
                            RailButton(
                                icon = AppIcons.Sort,
                                description = strings.sort,
                                onClick = onOpenSort
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(Space.s150))

                // 中段可捲：橫屏高度有限，大字号時最後幾列不能就這樣被切掉。
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Space.s50)
                ) {
                    nav.primaryEntries(strings).forEach { entry ->
                        SideBarRow(
                            icon = entry.icon,
                            label = entry.label,
                            selected = entry.selected,
                            onClick = entry.onClick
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
                            onClick = entry.onClick
                        )
                    }
                }

                Spacer(modifier = Modifier.height(Space.s150))

                // 個人入口固定在底部：位置不動，眼睛不必每次重新找。
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.s150),
                    modifier = Modifier.padding(start = Space.s150)
                ) {
                    Avatar(
                        avatarPath = avatarPath,
                        size = Space.s500,
                        contentDescription = strings.profileTitle,
                        onClick = onOpenProfile
                    )
                    Text(
                        text = nickname.ifBlank { strings.profileTitle },
                        style = MochiTheme.textStyles.bodyMedium,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            AppVerticalDivider()
        }
    }
}


/**
 * 側欄展開後的搜尋輸入框（只有書庫用得到）。
 *
 * 點搜尋圖示那一刻才出現，並自動取得焦點、彈出鍵盤——多按一次「這裡可以打字」很煩。
 * 右端那顆 × 同時負責「清條件」與「收回去」：清單若還被一個看不見的關鍵字過濾著，
 * 使用者只會覺得書消失了。
 */
@Composable
private fun SideBarSearchField(
    field: SideBarSearch.Field,
    onClose: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
    AppSurface(shape = CircleShape,modifier = Modifier
            .fillMaxWidth()
            .height(Space.s600),color = MochiTheme.colorScheme.surfaceContainerHigh) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = Space.s200, end = Space.s50),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s150)
        ) {
            MochiIonicon(
name = AppIcons.Search,
                contentDescription = null,
                modifier = Modifier.size(Space.s250),
                tint = MochiTheme.colorScheme.onSurfaceVariant
)
            Box(modifier = Modifier.weight(1f)) {
                if (field.query.isEmpty()) {
                    Text(
                        text = field.placeholder,
                        style = MochiTheme.textStyles.bodyLarge,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = field.query,
                    onValueChange = field.onQueryChange,
                    singleLine = true,
                    textStyle = MochiTheme.textStyles.bodyLarge.copy(
                        color = MochiTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MochiTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            }
            CircleIconButton(
                icon = AppIcons.Close,
                description = LocalAppStrings.current.clear,
                onClick = onClose
            )
        }
    }
}

/** 側欄分組之間的髮絲線：導覽、本頁動作、設定是三個不同性質的群組。 */
@Composable
private fun SideBarDivider() {
    AppDivider(modifier = Modifier.padding(horizontal = Space.s100, vertical = Space.s50),color = MochiTheme.colorScheme.outlineVariant)
}

/**
 * 側欄的一列：48dp 高、整列可點、圖示與文字同一個左緣。
 *
 * 選中與否只影響容器色與圖示色，而且走 effects spring——換頁那一下不能「啪」地跳色。
 * 未選中不塗色：常駐側欄一列接一列，每一列都帶底色的話就分不出哪一列是「現在位置」。
 */
@Composable
private fun SideBarRow(
    icon: String,
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    // 顏色過場要 `AnimationSpec<Color>`：AppMotion 的 token 是 Float 型別，
    // 這裡改成 effects 版並明寫 `Color`（見 RailButton 的說明）。
    val container by animateColorAsState(
        targetValue = if (selected) {
            MochiTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        animationSpec = AppMotion.defaultEffects<Color>(),
        label = "sidebar-row-container"
    )
    val content by animateColorAsState(
        targetValue = if (selected) {
            MochiTheme.colorScheme.onSecondaryContainer
        } else {
            MochiTheme.colorScheme.onSurface
        },
        animationSpec = AppMotion.defaultEffects<Color>(),
        label = "sidebar-row-content"
    )
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // **我的設計決定（M3 是 56dp）**：列高取 48dp。這一欄有 11 列，
            // 56dp 光是列表就 616dp，753dp 的橫屏連同標頭、搜尋、頭像一定放不下；
            // 48dp 仍是 M3 的最小觸控尺寸，圖示 24dp、標籤 label large 都不變。
            .height(Space.s600)
            // 圓角取膠囊形：整列寬，波紋收邊才不會出現直角方塊。
            .clip(CircleShape)
            .background(container)
            .pressRipple(interactionSource = interaction, shape = CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = Space.s200),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s150)
    ) {
        MochiIonicon(
name = icon,
            contentDescription = null,
            modifier = Modifier.size(Space.s300),
            tint = content
)
        Text(
            text = label,
            style = MochiTheme.textStyles.labelLarge,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun FabMenuRow(
    entry: FabMenuEntry,
    order: Int,
    total: Int,
    expanded: Boolean
) {
    val visibility = remember { MutableTransitionState(false) }

    // 展開：order 0 先出；收起：倒過來，最後出來的那列最先收。
    val stagger = if (expanded) order else (total - 1 - order)
    LaunchedEffect(expanded) {
        // 延遲只能放在協程裡：md3e 的空間動效是彈簧，塞不進 delay。
        delay(stagger * 34L)
        visibility.targetState = expanded
    }

    // `AnimatedVisibility` 的 enter/exit 是一般參數（不是 @Composable lambda），
    // 但組合時就得算好；動效 token 是 @Composable getter，所以在這裡先讀成 val。
    // `expandVertically` / `shrinkVertically` 要的是 `FiniteAnimationSpec<IntSize>`
    // （尺寸軸），`scaleIn`/`scaleOut` 與 `fadeIn`/`fadeOut` 要 `Float`——
    // 型別參數寫錯就是換庫後最常見的編譯錯誤。
    val floatFast = AppMotion.fastSpatial<Float>()
    val sizeDefault = AppMotion.defaultSpatial<IntSize>()
    val sizeFast = AppMotion.fastSpatial<IntSize>()
    val effectsDefault = AppMotion.defaultEffects<Float>()
    val effectsFast = AppMotion.fastEffects<Float>()

    AnimatedVisibility(
        visibleState = visibility,
        enter = fadeIn(effectsDefault) +
                scaleIn(
                    animationSpec = floatFast,
                    initialScale = 0.6f,
                    // 以右下角為支點：看起來是從加號那個方向長出來。
                    transformOrigin = TransformOrigin(0.9f, 1f)
                ) +
                expandVertically(
                    animationSpec = sizeDefault,
                    expandFrom = Alignment.Bottom
                ),
        // 與 enter 一一對應、規格相同，才是真正的反向播放。
        exit = fadeOut(effectsFast) +
                scaleOut(
                    animationSpec = floatFast,
                    targetScale = 0.6f,
                    transformOrigin = TransformOrigin(0.9f, 1f)
                ) +
                shrinkVertically(
                    animationSpec = sizeFast,
                    shrinkTowards = Alignment.Bottom
                )
    ) {
        FabMenuItem(
            icon = entry.icon,
            label = entry.label,
            onClick = entry.onClick,
            // 間距算在每一列身上：收起時連同留白一起收掉，才不會留下一段空白。
            // 放上方而不是下方，最後一列與加號之間才維持原本的 8dp。
            modifier = Modifier.padding(top = Space.s75)
        )
    }
}

/**
 * 加號選單的一列：圖示 + 文字，整列貼右。
 *
 * 走 **Mochi 的 `MochiButton`（Tonal 樣式、膠囊圓角）**，不是自繪底 + 自繪波紋：
 *
 *  - 這兩列是「加號展開之後真正被按下去的按鈕」。原本這裡只畫了底色與文字，
 *    **沒有任何 `clickable`**——`onClick` 傳進來就被丟掉，兩個主頁的加號選單
 *    （匯入文件／新增筆記、新增資料夾／匯入書籍）因此在真機上完全按不動。
 *  - 自繪一個「看起來像按鈕」的 `AppSurface` 再加 `pressRipple`，會變成 App 裡
 *    第二套按壓語義（`MochiButton` 是「放大 + 指尖發光 + 跟手」，`pressRipple`
 *    是「縮小 + 圓形波紋」）。這兩列是這個 App 最常按的動作之一，應該跟其他按鈕一致。
 *  - 最小寬度 144dp 是**排版**需求（整列右緣要切齊，不能像階梯），
 *    由 `defaultMinSize` 的等效寫法 `widthIn` 保留，不影響 Mochi 的形狀。
 */
@Composable
private fun FabMenuItem(
    icon: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    MochiButton(
        onClick = onClick,
        modifier = modifier.widthIn(min = 144.dp),
        style = MochiButtonStyle.Tonal,
        content = {
            MochiIonicon(
                name = icon,
                contentDescription = null,
                modifier = Modifier.size(Space.s250)
            )
            Text(text = label, style = MochiTheme.textStyles.bodyLarge)
        },
    )
}

// ── 抽屜 ──────────────────────────────────────────────────────────────────

/**
 * 抽屜裡的一列。
 *
 * 抽屜的內容是固定的幾列，不是依頁面拼出來的。既然內容固定，就用資料描述、
 * 一次畫完——手寫好幾段幾乎一樣的 NavigationDrawerItem，改一次順序就要動好幾個地方。
 */
private class DrawerEntry(
    val icon: String,
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit
)

/**
 * 左側抽屜：整個 App 的主導覽。
 *
 * **內容永遠不變**：不論現在站在哪一頁，永遠是同一批列、同一個順序。
 * 前一版是兩個主頁各畫一份——筆記頁少「資料夾」、書庫頁少「筆記本」，
 * 切一次頁選單就矮一截、換一副樣子，看起來像在跳。導覽是「位置」不是「內容」，
 * 不該隨頁面變形，所以整份抽屜提到主頁之上，只畫一次。
 *
 * 只畫一次還有第二個好處：切頁時它不會被銷毀重建。舊版每切一次頁就是一個
 * 全新的節點、從頭播一次進場，動畫永遠接不上——這才是「切到書庫時側邊欄
 * 沒有動畫」的真正原因。
 *
 * @param notesSelected / notebooksSelected / librarySelected 目前所在的那一列（只亮一列）
 */
@Composable
fun HomeDrawer(
    /**
     * 開關狀態用 State 傳進來，由這一層自己讀。
     *
     * 呼叫端（MainActivity）若直接讀值，開關抽屜就會重組整個主內容；
     * 抽屜動畫的第一幀正好和整頁重組撞在一起，看起來就是卡一下。
     */
    open: State<Boolean>,
    /** 與平板側欄同一份導覽：清單、順序、選中狀態都只寫在 [HomeNav] 裡。 */
    nav: HomeNav,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isOpen = open.value

    // 初值跟著當下的 open 走，不是寫死 0：這個節點只有在 NavEntry 重建時才重新
    // 建立，那一刻若抽屜是開著的，就該直接站在開啟的位置，而不是再滑進來一次。
    val drawerProgress = remember { Animatable(if (isOpen) 1f else 0f) }

    // MD3 把動效拆成兩條軌道，抽屜正好各用一條：
    //   位置（translationX）→ defaultSpatialSpec，Expressive 的空間彈簧
    //   遮罩（alpha）      → defaultEffectsSpec，只改透明度、不帶位移
    // 兩者共用同一條曲線會彆扭：彈簧套在遮罩上，變暗的節奏會忽快忽慢。
    //
    // 用彈簧而不是固定時長曲線還有第三個好處：開到一半又改主意時，它會帶著
    // 當下的速度轉向；tween 只能從 0 重跑一趟，看起來就是「頓一下」。
    //
    // 兩個 `Animatable` 都是 `Float`，所以型別參數必須是 `Float`——
    // 換庫時這裡曾被改成 `Color`（因為顏色過場也要 spec），結果兩條都編不過。
    val drawerSpatial = AppMotion.defaultSpatial<Float>()
    val scrimDefault = AppMotion.defaultEffects<Float>()
    val scrimFast = AppMotion.fastEffects<Float>()
    LaunchedEffect(isOpen) {
        drawerProgress.animateTo(
            targetValue = if (isOpen) 1f else 0f,
            animationSpec = drawerSpatial
        )
    }
    // 遮罩用 effects spring：進場 default、退場 fast。MD3 的序列化做法是
    // 「先清場再進場」——關閉時讓遮罩先退，抽屜還在滑的那幾幀就不會壓著一層暗幕。
    val scrimAlpha = remember { Animatable(if (isOpen) 1f else 0f) }
    LaunchedEffect(isOpen) {
        scrimAlpha.animateTo(
            targetValue = if (isOpen) 1f else 0f,
            animationSpec = if (isOpen) scrimDefault else scrimFast
        )
    }

    // 模態抽屜開著時，返回鍵先收抽屜，而不是直接把整頁退掉。
    BackHandler(enabled = isOpen) { onDismiss() }

    // 這個鋪滿全屏的 Box 只在抽屜打開時才掛手勢節點。
    //
    // 之前寫成「永遠掛 pointerInput，block 裡判斷 open 再決定要不要處理」——
    // 看起來一樣，實際差很多：pointerInput 本身就是命中測試的目標，而這個 Box
    // 是全屏、又壓在內容之上的兄弟節點，Compose 命中到它就**不再往下測**。
    // block 有沒有做事是下一步的事，手勢在命中的那一刻就斷了。
    // 結果就是：抽屜關著時，整頁的列表、卡片全都拖不動。
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (isOpen) {
                    Modifier.pointerInput(Unit) {
                        val threshold = Space.s600.toPx()
                        var total = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { total = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                if (dragAmount < 0f) {
                                    change.consume()
                                    total += dragAmount
                                }
                            },
                            onDragEnd = {
                                if (total < -threshold) onDismiss()
                                total = 0f
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
    ) {
        // 遮罩：透明度在內部讀取，開關時不會把整份抽屜內容重新組合。
        val interaction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = scrimAlpha.value.coerceIn(0f, 1f) }
                .background(MochiTheme.colorScheme.scrim.copy(alpha = 0.32f))
                .then(
                    if (isOpen) {
                        Modifier.clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = onDismiss
                        )
                    } else {
                        Modifier
                    }
                )
        )

        // MD3 模態抽屜只在**靠內容那一側**做圓角，貼著螢幕的左緣是直角。
        //
        // `AppSurface` 沒有 `shape` 參數（它只畫底色 + 傳 contentColor，見 MochiMapping），
        // 而原本 M3 的 `Surface(shape = …)` 是「底色依 shape 畫、內容依 shape 裁」。
        // 為了不讓抽屜四角從圓角變成直角，這裡把同一個 shape 以 `clip` 掛在 modifier 上：
        // `clip` 在 modifier 鏈裡排在 `background` 之前，底色的圓角與內容裁切都與原本一致。
        val drawerShape = RoundedCornerShape(
            topStart = Space.s0,
            topEnd = Space.s200,
            bottomEnd = Space.s200,
            bottomStart = Space.s0
        )
        AppSurface(
            modifier = Modifier
                // 手機是 86% 寬；平板橫屏再乘下去就幾乎整屏了，
                // 所以封頂 320dp——和豎屏同一個寬度，才有「抽屜」的感覺。
                .width(
                    (LocalConfiguration.current.screenWidthDp.dp * 0.86f)
                        .coerceAtMost(320.dp)
                )
                .fillMaxHeight()
                .graphicsLayer {
                    // 鉗位：彈簧會短暫超過 1，不鉗的話整塊會被推到右邊、左緣露縫。
                    translationX = (drawerProgress.value.coerceIn(0f, 1f) - 1f) * size.width
                }
                .clip(drawerShape),
            color = MochiTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    // 橫屏手機只有 360dp 高，這幾列加標題放不下；
                    // 寧可整份抽屜可以捲，也不要最後兩列被切掉。
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding()
                    // 系統手勢列（小白條）：抽屜整條貼到螢幕底，最後幾列若不吃這個 inset，
                    // 設定／說明／作者那組就會壓在手勢區上——上滑手勢會先被系統接走。
                    // `statusBarsPadding` 只處理頂部，底部要在這裡自己補。
                    .navigationBarsPadding()
                    .padding(bottom = Space.s200)
            ) {
                Text(
                    text = strings.appName,
                    style = MochiTheme.textStyles.headlineMedium,
                    color = MochiTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(
                        start = Space.s300,
                        end = Space.s300,
                        top = Space.s250,
                        bottom = Space.s200
                    )
                )

                // 固定內容。上面幾列是「去哪裡」（統計可關），下面四列是動作與設定。
                // 清單本身來自 HomeNav：平板側欄讀的是同一份，兩邊不會漂。
                val navEntries = nav.primaryEntries(strings)
                val entries = navEntries + nav.secondaryEntries(strings)

                entries.forEachIndexed { index, entry ->
                    // `NavigationDrawerItem` 沒有 Mochi 對應；Mochi 的等價列是
                    // `MochiSidebarItem(title, onClick, selected, leading, trailing)`。
                    // 內距沿用 M3 `NavigationDrawerItemDefaults.ItemPadding` 的 12dp 左右，
                    // 所以列緣與分隔線的位置都不變。
                    MochiSidebarItem(
                        title = entry.label,
                        onClick = entry.onClick,
                        selected = entry.selected,
                        leading = {
                            MochiIonicon(name = entry.icon, contentDescription = null)
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    // 導覽（去哪裡）與設定（做什麼）之間用髮絲線分開：
                    // 這兩組的性質不同，混在一起會讓「資料夾」看起來像另一個目的地。
                    if (index == navEntries.size - 1) {
                        AppDivider(modifier = Modifier.padding(
                                horizontal = Space.s300,
                                vertical = Space.s100
                            ),color = MochiTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}
