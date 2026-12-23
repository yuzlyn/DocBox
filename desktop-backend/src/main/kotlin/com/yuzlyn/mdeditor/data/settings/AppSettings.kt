package com.yuzlyn.mdeditor.data.settings

import com.yuzlyn.mdeditor.data.book.ReaderMode
import com.yuzlyn.mdeditor.data.book.ReadingTheme
import com.yuzlyn.mdeditor.data.export.CardPosition
import java.util.Locale

enum class AppLanguage(val tag: String, val nativeName: String) {
    /**
     * 跟随系统：存下来的只是一个记号，真正用哪一语要等到 [resolved] 才算。
     *
     * 差别在于“现在用什么”和“记住什么”分开了——系统语言改了，这个值不动， 但显示的语言跟着改；用户也可以随时挑一个固定语言，不再随系统跑。
     */
    SYSTEM("system", ""),
    ZH_TW("zh-TW", "繁體中文"),
    ZH_CN("zh-CN", "简体中文"),
    EN_US("en-US", "English"),
    FR_FR("fr-FR", "Français");

    /** 实际要显示的语言。[SYSTEM] 当下换算成系统语言。 */
    fun resolved(): AppLanguage = if (this == SYSTEM) systemDefault() else this

    companion object {
        /** 没存过或存的值不认得，就当作跟随系统——新装的用户本来就该如此。 */
        fun fromTag(tag: String?): AppLanguage =
            entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: SYSTEM

        /** 系统语言未适配时一律回落英语，与桌面显示名称的规则一致。 */
        fun systemDefault(): AppLanguage {
            val locale = Locale.getDefault()
            return when (locale.language.lowercase(Locale.ROOT)) {
                "zh" -> if (locale.country.equals("CN", ignoreCase = true)) ZH_CN else ZH_TW
                "fr" -> FR_FR
                else -> EN_US
            }
        }

        /** 给语言清单用：跟随系统排最前，其余是四个固定语种。 */
        val selectable: List<AppLanguage> = entries.toList()
    }
}

/** 取色方式：系统壁纸莫奈取色，或由自订种子色派生。 */
enum class ThemeMode {
    MONET,
    CUSTOM_SEED,
    WINDOWS,
    LATTE,
    FRAPPE,
    MACCHIATO,
    MOCHA,
}

/**
 * 自订取色的种子色；实际配色由 MaterialKolor 的 TonalSpot 色票派生。
 *
 * 每颗种子都对应桌面图标的一套配色（见 ui.theme.LauncherIcon）： 切换种子色时，图标背景同步换成该种子派生出的 primary，App 内主色与桌面图标才是一套。
 *
 * [ThemeMode.MONET] 走另一条路：主色由壁纸算出、枚举不完，只能从 ui.theme.LauncherPalette 的色轮里就近匹配一套 —— 近似，但同样是“跟着主色走”。
 */
enum class SeedColor(val argb: Long) {
    LAVENDER(0xFF6750A4),
    OCEAN(0xFF00696D),
    FOREST(0xFF2E6B4F),
    CLAY(0xFF8B5000),
    ROSE(0xFF8E4585),
    SLATE(0xFF4F5B92),
    ROSEWATER(0xFFDC8A78),
    FLAMINGO(0xFFDD7878),
    PINK(0xFFEA76CB),
    MAUVE(0xFF8839EF),
    RED(0xFFD20F39),
    MAROON(0xFFE64553),
    PEACH(0xFFFE640B),
    YELLOW(0xFFDF8E1D),
    GREEN(0xFF40A02B),
    TEAL(0xFF179299),
    SKY(0xFF04A5E5),
    SAPPHIRE(0xFF209FB5),
    BLUE(0xFF1E66F5),

    /** 莫奈《睡莲》浅水区取样 #5D8895；TonalSpot 派生 primary = #396471。 */
    LOTUS(0xFF5D8895);

    /** 启动器别名里的配色标签：`LOTUS` → `Lotus`，拼出 `LauncherXiaLotus`。 */
    val aliasTag: String
        get() = name.lowercase().replaceFirstChar { it.titlecase() }
}

enum class DarkModeOption {
    FOLLOW_SYSTEM,
    DARK,
    LIGHT,
}

/** 笔记列表排版：瀑布流（双栏）或单列。 */
enum class NoteLayout {
    MASONRY,
    LIST,
}

/**
 * 侧栏上的几个主页。
 *
 * 这几个是**平级**的（不是笔记里再开一层书库或统计）：抽屉里随时互换， 返回键在任何一页都一样是离开 App。书库只有一个视图——所有书同一个格子，
 * 文件夹是“自动收书”的来源，不是另一种浏览层级；统计则是一页看完长期趋势， 不挂在任何一页底下。
 */
enum class HomeTarget(val id: String) {
    NOTES("notes"),
    LIBRARY("library"),
    STATS("stats");

    /** 是否落在书库这一个主页。 */
    val isLibrary: Boolean
        get() = this == LIBRARY

    /** 是否落在统计页。 */
    val isStats: Boolean
        get() = this == STATS

    companion object {
        /** `folders` 是旧版的第三档（文件夹总览），已取消。 当初选过它的人要留在书库，不是被踢回笔记页——所以这里特别接一下。 */
        fun fromId(id: String?): HomeTarget =
            when (id) {
                LIBRARY.id,
                "folders" -> LIBRARY
                STATS.id -> STATS
                else -> NOTES
            }
    }
}

/**
 * 书写辅助线（App 内称“书写辅助线”，对齐 Apple Notes 的 Lines & Grids／日文的罫线・原稿用纸）。
 * - [NONE]：空白纸。
 * - [RULED]：分隔线。横排是横线、直排是**竖线**（分的是栏，不是行）。
 * - [GRID]：作文格。两个方向都是正方形格子（1em × 1em），不是栏距那种长方形。
 */
enum class WritingGuide(val id: String, val label: String) {
    NONE("none", "無"),
    RULED("ruled", "分隔線"),
    GRID("grid", "作文格");

    companion object {
        fun fromId(id: String?): WritingGuide = entries.firstOrNull { it.id == id } ?: NONE
    }
}

/** 笔记排序：自订（默认，保持数据库顺序）、建立日期、修改日期。 */
enum class NoteSort {
    CUSTOM,
    CREATED,
    MODIFIED,
}

/** 卡片形状：四种圆角默认（dp）。 */
enum class CardShape(val radiusDp: Int) {
    DEFAULT(16),
    ROUNDED(24),
    EXTRA_ROUNDED(32),
    SQUARE(4),
}

/**
 * 编辑页背景默认。
 *
 * [DEFAULT] 完全跟随主题（Monet 取色／深色模式），所以系统切亮暗时会跟着换。 其余每个都是**固定色**，并自带配套的文字色、顶栏色、底栏色与强调色；
 * 一旦选定，系统切亮暗都不会把颜色翻掉，字也不会突然看不清。
 *
 * 每个 preset 的 `onSurface` 对 `surface`、`accent` 对 `surface` 都维持 4.5:1 以上对比。
 */
enum class NoteBackground(
    val id: String,
    val label: String,
    val surface: Long? = null,
    val onSurface: Long? = null,
    val onSurfaceVariant: Long? = null,
    val topBar: Long? = null,
    val bottomBar: Long? = null,
    val accent: Long? = null,
) {
    /** 跟随主题：浅色／深色、Monet 取色都自动适配。 */
    DEFAULT("default", "默認"),
    PAPER(
        id = "paper",
        label = "米紙",
        surface = 0xFFFAF6EF,
        onSurface = 0xFF241F19,
        onSurfaceVariant = 0xFF5D554A,
        topBar = 0xFFF2ECE1,
        bottomBar = 0xFFF2ECE1,
        accent = 0xFF7A5320,
    ),
    SEPIA(
        id = "sepia",
        label = "米黃",
        surface = 0xFFF1E4CC,
        onSurface = 0xFF33281A,
        onSurfaceVariant = 0xFF6B5A43,
        topBar = 0xFFE8D9BC,
        bottomBar = 0xFFE8D9BC,
        accent = 0xFF8A5A22,
    ),
    MINT(
        id = "mint",
        label = "薄荷",
        surface = 0xFFE7F2EA,
        onSurface = 0xFF1B2A21,
        onSurfaceVariant = 0xFF4E6357,
        topBar = 0xFFDBEBDF,
        bottomBar = 0xFFDBEBDF,
        accent = 0xFF2F6B4F,
    ),
    SKY(
        id = "sky",
        label = "天青",
        surface = 0xFFE8F0FA,
        onSurface = 0xFF1A2634,
        onSurfaceVariant = 0xFF4B5A6C,
        topBar = 0xFFDAE7F6,
        bottomBar = 0xFFDAE7F6,
        accent = 0xFF2C5C8A,
    ),
    ROSE(
        id = "rose",
        label = "玫瑰",
        surface = 0xFFF9EAEE,
        onSurface = 0xFF2D1E23,
        onSurfaceVariant = 0xFF6A5460,
        topBar = 0xFFF2DDE3,
        bottomBar = 0xFFF2DDE3,
        accent = 0xFF8A3A55,
    ),
    GRAPHITE(
        id = "graphite",
        label = "石墨",
        surface = 0xFF1E2023,
        onSurface = 0xFFE8E4DF,
        onSurfaceVariant = 0xFFA8A39D,
        topBar = 0xFF26292D,
        bottomBar = 0xFF26292D,
        accent = 0xFFD0B98D,
    ),
    INK(
        id = "ink",
        label = "墨黑",
        surface = 0xFF111214,
        onSurface = 0xFFEDEAE5,
        onSurfaceVariant = 0xFFA29E97,
        topBar = 0xFF1A1C1F,
        bottomBar = 0xFF1A1C1F,
        accent = 0xFFDCC38A,
    );

    /** true 表示这是固定色系，不会随系统亮暗翻转。 */
    val isFixed: Boolean
        get() = surface != null

    companion object {
        fun fromId(id: String?): NoteBackground = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * 背景图片上文字要用深色还是浅色。
 *
 * 自订图片不像六套固定色有配好的 onSurface：同一张日落照，上半是天空、下半是地面， 深字浅字都可能局部看不见。与其猜 luminance（一张图的平均亮度对比度毫无保证），
 * 不如直接问用户，选完就固定——这是唯一能保证“一定看得见”的做法。
 */
enum class NoteBackgroundInk(val id: String, val label: String) {
    /** 跟随主题：与纯色背景一样用 MaterialTheme 的 onSurface。 */
    AUTO("auto", "跟隨主題"),
    DARK("dark", "深色字"),
    LIGHT("light", "淺色字");

    companion object {
        fun fromId(id: String?): NoteBackgroundInk = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class CaretShape {
    BAR,
    UNDERLINE,
    FILLED,
    OUTLINE,
}

val caretDurations = setOf(0, 60, 90, 150)

data class AppSettings(
    /** 默认跟随系统：用户没挑过语言，就不该被钉在某一个语种上。 */
    val language: AppLanguage = AppLanguage.SYSTEM,
    /** 默认改为固定种子：桌面图标是静态资源，跟不了壁纸色，两者要一致只能固定取色。 */
    val themeMode: ThemeMode = ThemeMode.CUSTOM_SEED,
    val seedColor: SeedColor = SeedColor.LOTUS,
    /** 桌面图标用的字形；见 [LauncherGlyph]。字形与配色各自独立，组合起来才是一套图标。 */
    val launcherGlyph: LauncherGlyph = LauncherGlyph.XIA,
    val darkMode: DarkModeOption = DarkModeOption.FOLLOW_SYSTEM,
    val noteLayout: NoteLayout = NoteLayout.MASONRY,
    val noteSort: NoteSort = NoteSort.CUSTOM,
    val cardShape: CardShape = CardShape.DEFAULT,
    /** 编辑区默认字体：`system` 或用户导入的字体档名（见 data.fonts.FontStore）。 */
    val noteFont: String = "system",
    /** 阅读器默认字体。编辑与看书是两种场合，可以各用一种。 */
    val readerFont: String = "system",
    /** 编辑页背景图片（绝对路径）；空字符串表示不用图片，走 [noteBackgroundPreset]。 */
    val noteBackground: String = "",
    /** 编辑页背景默认；固定色不随系统亮暗翻转，`default` 才跟随主题。 */
    val noteBackgroundPreset: String = NoteBackground.DEFAULT.id,
    /** 背景图片上的文字颜色；只在使用背景图片时生效（见 [NoteBackgroundInk]）。 */
    val noteBackgroundInk: String = NoteBackgroundInk.AUTO.id,
    /** 直排：编辑区与预览皆改为由上而下、由右而左的直书。 */
    val verticalLayout: Boolean = false,
    /** 直排编辑区在每栏顶端显示行号；同一行折到下一栏的续栏不编号。 */
    val showLineNumbers: Boolean = true,
    val caretShape: CaretShape = CaretShape.BAR,
    val caretBlink: Boolean = true,
    val caretDuration: Int = 90,
    /** 新建笔记默认的书写辅助线；单篇笔记可以盖掉（见 NoteEntity.writingGuide）。 */
    val writingGuide: String = WritingGuide.NONE.id,
    /** 阅读器的底纸（见 [ReadingTheme]）；只影响看书，不影响笔记编辑页。 */
    val readerTheme: String = ReadingTheme.DEFAULT.id,
    /** 阅读器直排；书自己的 `page-progression-direction` 只在没设过时参考。 */
    val readerVertical: Boolean = false,
    /** 阅读器字级百分比，100 = 书自己的大小。 */
    val readerTextScale: Int = 100,
    /** 翻页方式：整页翻动或连续滚动（见 [ReaderMode]）。 */
    val readerMode: String = ReaderMode.PAGED.id,
    /** 行距倍数，存成“十分之一”的整数（17 = 1.7）。 */
    val readerLineHeightTenths: Int = 17,
    /** 页边留白，单位 dp。 */
    val readerMargin: Int = 20,
    val pdfMode: String = "paged",
    val pdfMargin: Int = 20,
    val pdfRightToLeft: Boolean = false,
    val coverStyle: String = "fit",
    /**
     * 中文引号改排直角引号（“” → “”）。
     *
     * 默认开：中文书里的弯引号多半是输入法带出来的西文标点，不是作者的本意； 想读原样的人关掉即可，书档本身不会被改。
     */
    val readerCornerQuotes: Boolean = true,
    /** 启动页：全部笔记或书库（全部图书）。 */
    val homeTarget: HomeTarget = HomeTarget.NOTES,
    /**
     * 统计总开关。
     *
     * 关掉之后**什么都不记**（连文件都不再写），侧栏也不再出现统计页—— “可以自订”到极致就是可以把它整个拿掉，这比留一个空页面诚实。
     */
    val statsEnabled: Boolean = true,
    /** 记阅读时长与书目。 */
    val statsTrackReading: Boolean = true,
    /** 记文件的开启与编辑。 */
    val statsTrackDocuments: Boolean = true,
    /** 统计页的热力图区块（GitHub 那种格子）。 */
    val statsShowHeatmap: Boolean = true,
    /** 统计页的排行榜区块。 */
    val statsShowRanking: Boolean = true,
    /** 分享／导出时是否附上个人名片。 */
    val cardEnabled: Boolean = true,
    /** 分享／导出时的名片位置（见 data.export.CardPosition）。 */
    val cardPosition: String = CardPosition.AFTER.id,
    /** 名片上的头像；只有图片格式看得到。 */
    val cardShowAvatar: Boolean = true,
    val cardShowNickname: Boolean = true,
    val cardShowEmail: Boolean = true,
    val cardShowGithub: Boolean = true,
) {
    /** 目前的书写辅助线（找不到就回无）。 */
    val guide: WritingGuide
        get() = WritingGuide.fromId(writingGuide)

    /** 目前的背景默认（找不到就回默认）。 */
    val background: NoteBackground
        get() = NoteBackground.fromId(noteBackgroundPreset)

    /** 背景图片上的文字颜色。 */
    val backgroundInk: NoteBackgroundInk
        get() = NoteBackgroundInk.fromId(noteBackgroundInk)

    /** 名片位置（找不到就回“正文之后”，和旧行为一致）。 */
    val cardPlacement: CardPosition
        get() = CardPosition.fromId(cardPosition)

    /** 目前的阅读底纸。 */
    val readingTheme: ReadingTheme
        get() = ReadingTheme.fromId(readerTheme)

    /** 目前的翻页方式。 */
    val readingMode: ReaderMode
        get() {
            val mode =
                when (readerMode) {
                    // 旧版只有“滚动”一档，轴向当时跟着排版方向走；照原样换算，不必升级存档。
                    "scroll" -> ReaderMode.defaultFor(readerVertical)
                    else -> ReaderMode.fromId(readerMode)
                }
            // 直排＋上下滚动是无效组合：直排的内容在**横向**上展开，
            // 竖着滚没有任何可滚的余量，画面会卡住不动。旧存档里可能留着这个值。
            return if (readerVertical && mode == ReaderMode.SCROLL_VERTICAL) {
                ReaderMode.SCROLL_HORIZONTAL
            } else {
                mode
            }
        }

    /** 目前的行距倍数。 */
    val readingLineHeight: Float
        get() = readerLineHeightTenths.coerceIn(12, 24) / 10f
}
