package com.yuzlyn.mdeditor.ui.screen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.CardShape
import com.yuzlyn.mdeditor.data.settings.CaretSettings
import com.yuzlyn.mdeditor.data.settings.CaretShape
import com.yuzlyn.mdeditor.data.settings.CatAccent
import com.yuzlyn.mdeditor.data.settings.CoverStyle
import com.yuzlyn.mdeditor.data.settings.DarkModeOption
import com.yuzlyn.mdeditor.data.settings.LauncherGlyph
import com.yuzlyn.mdeditor.data.settings.SeedColor
import com.yuzlyn.mdeditor.data.settings.ThemeMode
import com.yuzlyn.mdeditor.data.settings.readerDefaults
import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import com.yuzlyn.mdeditor.ui.component.ConstrainedContent
import com.yuzlyn.mdeditor.ui.component.drawEditorCaret
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.i18n.caretSpeed
import com.yuzlyn.mdeditor.ui.i18n.label
import com.yuzlyn.mdeditor.ui.reader.ReaderLayoutControls
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.AppScaffold
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.appScrollPadding
import com.yuzlyn.mdeditor.ui.theme.catPalettes
import com.yuzlyn.mdeditor.ui.theme.contrastInk
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

/** 子頁面通用骨架：返回頂欄 + 可滾動內容。 */
@Composable
internal fun SettingsDetailScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    AppScaffold(
        title = title,
        scrollOffset = { scroll.value },
        navigationIcon = { BackNavigationIcon(onBack, LocalAppStrings.current.back) },
    ) { topInset ->
        ConstrainedContent(maxWidth = 720.dp) {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .verticalScroll(scroll, flingBehavior = MochiScrollDefaults.flingBehavior())
                        .padding(appScrollPadding(Space.s200, top = topInset + Space.s200)),
                verticalArrangement = Arrangement.spacedBy(Space.s300),
                content = content,
            )
        }
    }
}

/** 子頁面裡的一個分組：彩色小標籤 + 內容。 */
@Composable
internal fun DetailSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.s100)) {
        Text(
            text = title,
            style = MochiTheme.textStyles.labelLarge,
            color = MochiTheme.colorScheme.primary,
            modifier = Modifier.padding(start = Space.s200),
        )
        Column(verticalArrangement = Arrangement.spacedBy(Space.s25), content = content)
    }
}

@Composable
internal fun CursorSettingsScreen(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val caret = settings.caret
    val color = MochiTheme.colorScheme.primary
    fun update(transform: (CaretSettings) -> CaretSettings) {
        onChange { it.copy(caret = transform(it.caret)) }
    }
    SettingsDetailScaffold(title = strings.caretSection, onBack = onBack) {
        SegmentedListGroup(
            null,
            listOf(
                toggleRow(AppIcons.Visibility, strings.caretBlink, caret.blink) { blink ->
                    update { it.copy(blink = blink) }
                }
            ),
        )
        SegmentedListGroup(
            strings.caretShape,
            CaretShape.entries.map { shape ->
                SettingsRow(
                    title = shape.label(strings),
                    preview = {
                        Canvas(Modifier.size(Space.s200)) {
                            drawEditorCaret(
                                Offset.Zero,
                                size,
                                color,
                                shape,
                                settings.verticalLayout,
                            )
                        }
                    },
                    showChevron = false,
                    checked = caret.shape == shape,
                    onClick = { update { it.copy(shape = shape) } },
                )
            },
        )
        SegmentedListGroup(
            strings.caretMotion,
            CaretSettings.durations.map { duration ->
                SettingsRow(
                    title = strings.caretSpeed(duration),
                    showChevron = false,
                    checked = caret.duration == duration,
                    onClick = { update { it.copy(duration = duration) } },
                )
            },
        )
    }
}

@Composable
internal fun ReaderDefaultsScreen(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    SettingsDetailScaffold(strings.readerDefaults, onBack) {
        Text(
            text = strings.readerDefaultsHint,
            style = MochiTheme.textStyles.bodyMedium,
            color = MochiTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Space.s200),
        )
        DetailSection(strings.pdfComics) {
            ReaderLayoutControls(strings, settings.readerDefaults(true), pdf = true) { change ->
                onChange { current ->
                    val next = change(current.readerDefaults(true))
                    current.copy(
                        pdfMode = next.mode,
                        pdfMargin = next.margin,
                        pdfRightToLeft = next.pdfRightToLeft,
                    )
                }
            }
        }
        DetailSection(strings.readerEbooks) {
            ReaderLayoutControls(strings, settings.readerDefaults(false), pdf = false) { change ->
                onChange { current ->
                    val next = change(current.readerDefaults(false))
                    current.copy(
                        readerMode = next.mode.id,
                        readerMargin = next.margin,
                        readerLineHeightTenths = next.lineHeightTenths,
                        readerCornerQuotes = next.cornerQuotes,
                    )
                }
            }
        }
    }
}

@Composable
internal fun BookCoverSettingsScreen(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    SettingsDetailScaffold(title = strings.bookCovers, onBack = onBack) {
        SegmentedListGroup(
            strings.coverStyle,
            buildList {
                add(
                    toggleRow(AppIcons.Image, strings.showBookCovers, settings.showBookCovers) {
                        show ->
                        onChange { it.copy(showBookCovers = show) }
                    }
                )
                if (settings.showBookCovers) {
                    CoverStyle.entries.forEach { style ->
                        add(
                            SettingsRow(
                                title = style.label(strings),
                                showChevron = false,
                                checked = settings.coverStyle == style,
                                onClick = { onChange { it.copy(coverStyle = style) } },
                            )
                        )
                    }
                }
            },
        )
    }
}

private fun CardShape.label(strings: com.yuzlyn.mdeditor.ui.i18n.AppStrings): String =
    when (this) {
        CardShape.DEFAULT -> strings.cardShapeDefault
        CardShape.ROUNDED -> strings.cardShapeRounded
        CardShape.EXTRA_ROUNDED -> strings.cardShapeExtraRounded
        CardShape.SQUARE -> strings.cardShapeSquare
    }

private fun LauncherGlyph.label(strings: com.yuzlyn.mdeditor.ui.i18n.AppStrings): String =
    when (this) {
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
 * 圓用 **48dp**，和桌面圖標真實尺寸一致：字形在 108dp 畫布裡只佔 54dp， 換算到 48dp 的圓裡就是 24dp。再小就分辨不出結構，比真實尺寸大又會讓人
 * 誤以為桌面上也是那麼大。選中時在外圈套一道 2dp 的主色圓環（容器 56dp）。
 */
@Composable
private fun GlyphChoice(
    glyph: LauncherGlyph,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pill = MochiRoundedRectangle(Space.s150)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.s75),
        modifier =
            Modifier.mochiPressDeform(scale = 0.98f, follow = Space.s0)
                .clip(pill)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .padding(Space.s75),
    ) {
        Box(
            modifier =
                Modifier.size(Space.s700)
                    .then(
                        if (selected) {
                            Modifier.border(Space.s25, MochiTheme.colorScheme.primary, CircleShape)
                                .padding(Space.s50)
                        } else {
                            Modifier.padding(Space.s50)
                        }
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier.fillMaxSize()
                        .clip(CircleShape)
                        .background(MochiTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(glyph.foreground),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Text(
            text = label,
            style = MochiTheme.textStyles.labelSmall,
            color =
                if (selected) {
                    MochiTheme.colorScheme.primary
                } else {
                    MochiTheme.colorScheme.onSurfaceVariant
                },
            maxLines = 1,
        )
    }
}

/** 主題子頁面：主題模式、種子色、桌面圖標、卡片形狀（字型與筆記背景各自獨立成頁）。 */
@Composable
fun ThemeSettingsScreen(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    SettingsDetailScaffold(title = strings.theme, onBack = onBack) {
        DetailSection(strings.theme) {
            (listOf(
                    ThemeMode.MONET to strings.monet,
                    ThemeMode.CUSTOM_SEED to strings.customMonet,
                ) + catPalettes.keys.map { it to "Catppuccin ${it.flavor}" })
                .ForEachSetting { position, (mode, label) ->
                    val selected = settings.themeMode == mode
                    SettingsRadioRow(
                        position = position,
                        selected = selected,
                        onClick = { onChange { it.copy(themeMode = mode) } },
                    ) {
                        RadioLabel(label, selected)
                    }
                }
        }

        val palette = catPalettes[settings.themeMode]
        DetailSection(
            if (palette == null) strings.seedColors
            else "${strings.seedColors} · ${settings.catAccent}"
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.s200),
                verticalArrangement = Arrangement.spacedBy(Space.s200),
            ) {
                val choices =
                    if (palette == null) SeedColor.entries.map { it.name to Color(it.argb) }
                    else CatAccent.entries.map { it.name to palette.accent(it) }
                choices.forEach { (name, color) ->
                    val selected =
                        name ==
                            if (palette == null) settings.seedColor.name
                            else settings.catAccent.name
                    val seedInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier =
                            Modifier.size(Space.s600)
                                .semantics {
                                    contentDescription = name
                                    this.selected = selected
                                }
                                .mochiPressDeform(scale = 0.98f, follow = Space.s0)
                                .background(color, CircleShape)
                                .clickable(
                                    interactionSource = seedInteraction,
                                    indication = null,
                                    onClick = {
                                        onChange {
                                            if (palette == null)
                                                it.copy(seedColor = SeedColor.valueOf(name))
                                            else it.copy(catAccent = CatAccent.valueOf(name))
                                        }
                                    },
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            MochiIonicon(
                                name = AppIcons.Check,
                                contentDescription = null,
                                tint = color.contrastInk(),
                            )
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
                horizontalArrangement =
                    Arrangement.spacedBy(Space.s150, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(Space.s150),
                modifier = Modifier.fillMaxWidth(),
            ) {
                LauncherGlyph.entries.forEach { glyph ->
                    GlyphChoice(
                        glyph = glyph,
                        label = glyph.label(strings),
                        selected = settings.launcherGlyph == glyph,
                        onClick = { onChange { it.copy(launcherGlyph = glyph) } },
                    )
                }
            }
        }

        DetailSection(strings.cardShape) {
            CardShape.entries.ForEachSetting { position, shape ->
                val selected = settings.cardShape == shape
                SettingsRadioRow(
                    position = position,
                    selected = selected,
                    onClick = { onChange { it.copy(cardShape = shape) } },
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
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    SettingsDetailScaffold(title = strings.darkMode, onBack = onBack) {
        DetailSection(strings.darkMode) {
            listOf(
                    DarkModeOption.FOLLOW_SYSTEM to strings.followSystem,
                    DarkModeOption.DARK to strings.dark,
                    DarkModeOption.LIGHT to strings.light,
                )
                .ForEachSetting { position, (mode, label) ->
                    val selected = settings.darkMode == mode
                    SettingsRadioRow(
                        position = position,
                        selected = selected,
                        onClick = { onChange { it.copy(darkMode = mode) } },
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
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    SettingsDetailScaffold(title = strings.defaultLayout, onBack = onBack) {
        DetailSection(strings.defaultLayout) {
            listOf(false to strings.horizontalLayout, true to strings.verticalLayoutLabel)
                .ForEachSetting { position, (vertical, label) ->
                    val selected = settings.verticalLayout == vertical
                    SettingsRadioRow(
                        position = position,
                        selected = selected,
                        onClick = { onChange { it.copy(verticalLayout = vertical) } },
                    ) {
                        RadioLabel(label, selected)
                    }
                }
        }
    }
}

/** 語言子頁面。 */
@Composable
fun LanguageSettingsScreen(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    SettingsDetailScaffold(title = strings.language, onBack = onBack) {
        DetailSection(strings.language) {
            // 第一列是「跟隨系統」，底下用小字說明系統現在是哪一語——
            // 不然切到這一項之後清單上沒有任何一列被勾，看起來像設定壞了。
            AppLanguage.selectable.ForEachSetting { position, language ->
                val selected = settings.language == language
                SettingsRadioRow(
                    position = position,
                    selected = selected,
                    onClick = { onChange { it.copy(language = language) } },
                ) {
                    if (language == AppLanguage.SYSTEM) {
                        Column {
                            RadioLabel(strings.languageFollowSystem, selected)
                            Text(
                                text =
                                    strings.languageFollowSystemHint(
                                        AppLanguage.systemDefault().nativeName
                                    ),
                                style = MochiTheme.textStyles.bodySmall,
                                color = MochiTheme.colorScheme.onSurfaceVariant,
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
