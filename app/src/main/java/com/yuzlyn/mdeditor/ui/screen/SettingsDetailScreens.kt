package com.yuzlyn.mdeditor.ui.screen

import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.navigation.MochiCompactTitleScaffold
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.AppSurfaceFill
import com.yuzlyn.mdeditor.ui.theme.contentColorFor
import ui.feice.mochi.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.settings.CardShape
import com.yuzlyn.mdeditor.data.settings.DarkModeOption
import com.yuzlyn.mdeditor.data.settings.LauncherGlyph
import com.yuzlyn.mdeditor.data.settings.SeedColor
import com.yuzlyn.mdeditor.data.settings.ThemeMode
import com.yuzlyn.mdeditor.ui.component.ConstrainedContent
import com.yuzlyn.mdeditor.ui.component.pressRipple
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.component.Appear
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.AppScaffold

/**
 * 設定子頁的「第幾段」計數器。
 *
 * 每個 [DetailSection] 依組合順序領一個序號，進場時錯開上浮——M3 有彈簧 token，
 * 但沒有規定列表怎麼錯開，所以步進是設計值（見 [Appear]）。用 CompositionLocal
 * 傳序號，是因為 content 是呼叫端寫的一串 DetailSection，外面沒辦法逐個包。
 */
private val LocalDetailSectionIndex = compositionLocalOf { intArrayOf(0) }

/** 子頁面通用骨架：返回頂欄 + 可滾動內容。 */
@Composable
internal fun SettingsDetailScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    AppScaffold(title = title,navigationIcon = {
                    BackNavigationIcon(onBack = onBack, description = null)
                },containerColor = MochiTheme.colorScheme.surface) { innerPadding ->
        val counter = remember { intArrayOf(0) }
        CompositionLocalProvider(LocalDetailSectionIndex provides counter) {
            ConstrainedContent(
                maxWidth = 720.dp,
                modifier = Modifier.padding(innerPadding)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        // 系統手勢列：`AppScaffold` 只回報頂部內距（頂欄高度 + 狀態列），
                        // 底部永遠是 0，所以每一頁捲到底時最後一組設定會壓在小白條上。
                        // 這裡補 navigationBarsPadding，內容結尾才不會被手勢區蓋住。
                        .navigationBarsPadding()
                        .padding(horizontal = Space.s200, vertical = Space.s200),
                    verticalArrangement = Arrangement.spacedBy(Space.s300)
                ) {
                    content()
                }
            }
        }
    }
}

/** 子頁面裡的一個分組：彩色小標籤 + 內容。 */
@Composable
internal fun DetailSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val counter = LocalDetailSectionIndex.current
    val index = remember { counter[0]++ }
    Appear(index = index) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s100)) {
            Text(
                text = title,
                style = MochiTheme.textStyles.labelLarge,
                color = MochiTheme.colorScheme.primary,
                modifier = Modifier.padding(start = Space.s200)
            )
            Column(content = content)
        }
    }
}

private fun CardShape.label(strings: com.yuzlyn.mdeditor.ui.i18n.AppStrings): String = when (this) {
    CardShape.DEFAULT -> strings.cardShapeDefault
    CardShape.ROUNDED -> strings.cardShapeRounded
    CardShape.EXTRA_ROUNDED -> strings.cardShapeExtraRounded
    CardShape.SQUARE -> strings.cardShapeSquare
}

private fun LauncherGlyph.label(strings: com.yuzlyn.mdeditor.ui.i18n.AppStrings): String = when (this) {
    LauncherGlyph.XIA -> strings.glyphXia
    LauncherGlyph.WEIBO -> strings.glyphWeibo
    LauncherGlyph.ZENGZHONG -> strings.glyphZengzhong
    LauncherGlyph.LUSITU -> strings.glyphLusitu
    LauncherGlyph.SHUOWENGU -> strings.glyphShuowengu
    LauncherGlyph.SHUOWENZHU -> strings.glyphShuowenzhu
}

/**
 * 一個字形選項：圓形預覽 + 名稱。
 *
 * 圓用 **48dp**，和桌面圖標真實尺寸一致：字形在 108dp 畫布裡只佔 54dp，
 * 換算到 48dp 的圓裡就是 24dp。再小就分辨不出結構，比真實尺寸大又會讓人
 * 誤以為桌面上也是那麼大。選中時在外圈套一道 2dp 的主色圓環（容器 56dp）。
 */
@Composable
private fun GlyphChoice(
    glyph: LauncherGlyph,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pill = MochiRoundedRectangle(Space.s150)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.s75),
        modifier = Modifier
            .clip(pill)
            .pressRipple(interactionSource = interaction, shape = pill)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(Space.s75)
    ) {
        Box(
            modifier = Modifier
                .size(Space.s700)
                .then(
                    if (selected) {
                        Modifier
                            .border(Space.s25, MochiTheme.colorScheme.primary, CircleShape)
                            .padding(Space.s50)
                    } else {
                        Modifier.padding(Space.s50)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(MochiTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(glyph.foreground),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Text(
            text = label,
            style = MochiTheme.textStyles.labelSmall,
            color = if (selected) {
                MochiTheme.colorScheme.primary
            } else {
                MochiTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1
        )
    }
}

/** 主題子頁面：主題模式、種子色、桌面圖標、卡片形狀（字型與筆記背景各自獨立成頁）。 */
@Composable
fun ThemeSettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    SettingsDetailScaffold(title = strings.theme, onBack = onBack) {
        // 莫奈取色 / 自訂莫奈色是**互斥**的：點 A 時 A 打開、B 同時關掉。
        //
        // 若兩顆各自綁 `settings.themeMode`，點下去會變成「等延遲 → 寫設定 →
        // A 與 B 同時切換」，而那一瞬間主題也正在換色——兩件事撞在一起，
        // 看起來就是「另一個按鈕在主題改變時才動」。
        //
        // 用組級視覺狀態：點下去立刻讓整組翻面（兩顆開關各自開始、同時播完動畫），
        // 主題在延遲之後才提交。按鈕動畫與主題換色因此完全不重疊。
        val themeGroup = rememberGroupSelection(settings.themeMode) { picked ->
            onChange(settings.copy(themeMode = picked))
        }
        DetailSection(strings.theme) {
            listOf(
                ThemeMode.MONET to strings.monet,
                ThemeMode.CUSTOM_SEED to strings.customMonet
            ).forEach { (mode, label) ->
                val selected = themeGroup.selected() == mode
                SettingsRadioRow(
                    selected = selected,
                    visualSelected = selected,
                    onClick = { if (!selected) themeGroup.choose(mode) }
                ) {
                    RadioLabel(label, selected)
                }
            }
        }

        DetailSection(strings.seedColors) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.s200),
                verticalArrangement = Arrangement.spacedBy(Space.s200)
            ) {
                SeedColor.entries.forEach { seed ->
                    val selected = settings.seedColor == seed
                    val seedInteraction = remember { MutableInteractionSource() }
                    // 与 `SettingsRadioRow` 同一个理由：按下的圆波纹要先画出来，
                    // 再换整套配色——换色会让整棵树重组，那一帧的按压动画会被吞掉。
                    // 与 `SettingsRadioRow` 共用同一个延迟策略：先把按下的圆波纹
                    // 画到屏幕上，再换整套配色（原因见 `rememberDeferredSwitch`）。
                    val chooseSeed = rememberDeferredSwitch {
                        onChange(settings.copy(seedColor = seed))
                    }
                    Box(
                        modifier = Modifier
                            .size(Space.s600)
                            .background(Color(seed.argb), CircleShape)
                            // 波紋自繪並裁成圓形，按住時才不會出現方形遮罩。
                            .pressRipple(interactionSource = seedInteraction, shape = CircleShape)
                            .clickable(
                                interactionSource = seedInteraction,
                                indication = null,
                                onClick = chooseSeed
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Text("✓", color = Color.White, style = MochiTheme.textStyles.titleMedium)
                        }
                    }
                }
            }
        }

        // 字形与配色是两个独立的自由度：配色换的是圆底颜色，这里换的是字本身。
        // 底下那排种子色和上面的取色方式同时生效，所以预览一律用当前主题的 primary 画圆底。
        DetailSection(strings.launcherIcon) {
            FlowRow(
                // 6 个 48dp 圆在 360dp 宽的屏上放不进一行，会折成两行；
                // 每行居中排，4 + 2 的分布看着才不歪。
                horizontalArrangement = Arrangement.spacedBy(Space.s150, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(Space.s150),
                modifier = Modifier.fillMaxWidth()
            ) {
                LauncherGlyph.entries.forEach { glyph ->
                    GlyphChoice(
                        glyph = glyph,
                        label = glyph.label(strings),
                        selected = settings.launcherGlyph == glyph,
                        onClick = { onChange(settings.copy(launcherGlyph = glyph)) }
                    )
                }
            }

            // 先说清边界：切换的是「哪个别名当启动入口」，桌面与抽屉会跟着换，
            // 但系统「应用信息」读的是 <application android:icon>，那是编译期资源，
            // 运行时没有 API 能改。不写这一句，用户会以为切换失败，反复点同一格。
            Spacer(modifier = Modifier.height(Space.s150))
            Text(
                text = strings.launcherIconHint,
                style = MochiTheme.textStyles.bodySmall,
                color = MochiTheme.colorScheme.onSurfaceVariant
            )
        }

        DetailSection(strings.cardShape) {
            CardShape.entries.forEach { shape ->
                val selected = settings.cardShape == shape
                SettingsRadioRow(
                    selected = selected,
                    onClick = { onChange(settings.copy(cardShape = shape)) }
                ) {
                    RadioLabel(shape.label(strings), selected)
                }
            }
        }

    }
}

/** 深色模式子頁面。 */
@Composable
fun DarkModeSettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    SettingsDetailScaffold(title = strings.darkMode, onBack = onBack) {
        // 與主題那一組同一個理由：三選一互斥，必須讓「選中項亮起」與
        // 「其他項熄滅」的開關動畫**一起**播完，之後才換色。
        // 綁 `settings.darkMode` 會讓整組在三選一之間跳，且與換色同時發生。
        val darkGroup = rememberGroupSelection(settings.darkMode) { picked ->
            onChange(settings.copy(darkMode = picked))
        }
        DetailSection(strings.darkMode) {
            listOf(
                DarkModeOption.FOLLOW_SYSTEM to strings.followSystem,
                DarkModeOption.DARK to strings.dark,
                DarkModeOption.LIGHT to strings.light
            ).forEach { (mode, label) ->
                val selected = darkGroup.selected() == mode
                SettingsRadioRow(
                    selected = selected,
                    visualSelected = selected,
                    onClick = { if (!selected) darkGroup.choose(mode) }
                ) {
                    RadioLabel(label, selected)
                }
            }
        }
    }
}

/** 預設排版子頁面：新筆記與還沒指定排版的筆記都套用這裡的選擇。 */
@Composable
fun LayoutSettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    SettingsDetailScaffold(title = strings.defaultLayout, onBack = onBack) {
        DetailSection(strings.defaultLayout) {
            listOf(
                false to strings.horizontalLayout,
                true to strings.verticalLayoutLabel
            ).forEach { (vertical, label) ->
                val selected = settings.verticalLayout == vertical
                SettingsRadioRow(
                    selected = selected,
                    onClick = { onChange(settings.copy(verticalLayout = vertical)) }
                ) {
                    RadioLabel(label, selected)
                }
            }
        }
        Text(
            text = strings.layoutHint,
            style = MochiTheme.textStyles.bodySmall,
            color = MochiTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Space.s200)
        )
    }
}

/** 語言子頁面。 */
@Composable
fun LanguageSettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    SettingsDetailScaffold(title = strings.language, onBack = onBack) {
        DetailSection(strings.language) {
            // 第一列是「跟隨系統」，底下用小字說明系統現在是哪一語——
            // 不然切到這一項之後清單上沒有任何一列被勾，看起來像設定壞了。
            AppLanguage.selectable.forEach { language ->
                val selected = settings.language == language
                SettingsRadioRow(
                    selected = selected,
                    onClick = { onChange(settings.copy(language = language)) }
                ) {
                    if (language == AppLanguage.SYSTEM) {
                        Column {
                            RadioLabel(strings.languageFollowSystem, selected)
                            Text(
                                text = strings.languageFollowSystemHint(
                                    AppLanguage.systemDefault().nativeName
                                ),
                                style = MochiTheme.textStyles.bodySmall,
                                color = MochiTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        RadioLabel(language.nativeName, selected)
                    }
                }
            }
        }
    }
}
