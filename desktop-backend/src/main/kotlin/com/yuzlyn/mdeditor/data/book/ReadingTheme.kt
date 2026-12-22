package com.yuzlyn.mdeditor.data.book

/**
 * 一套拿来读的实际配色：底纸、正文、连结。
 *
 * 只有 Long，没有 Compose 型别——`ChapterHtml` 要把这三个值写进 CSS， 那是纯 JVM 的逻辑，配色也就能跟着排版一起进单元测试。
 */
data class ReadingColors(
    val background: Long,
    val foreground: Long,
    val link: Long,
    /** 深底浅字。网页要宣告 color-scheme，卷轴与内建控件才会跟着转深。 */
    val dark: Boolean = false,
) {
    companion object {
        /** 拿不到莫奈配色时的退路（纯 JVM 测试、或主题还没准备好的一瞬）。 */
        val PAPER = ReadingColors(0xFFFFFF, 0x1F1D1B, 0x2E6DA4)
    }
}

/**
 * 阅读主题：**身份**，不是颜色。
 *
 * 这里只留 id、名称、以及“这套是深底还是浅底”；真正的三个颜色由 [ReadingColors] 从外面带进来。因为配色已经改成莫奈：同一套主题在不同壁纸、
 * 不同种子色下本来就是不同颜色，写死在 enum 里只会和 App 打架—— 界面是蓝的、书却是米黄的，看起来像两个 App。
 *
 * [DEFAULT] 就是“现在的莫奈配色”本身：底纸用 App 的 surface、正文用 onSurface， 翻开书就是 App 的一页，而不是另一套纸。
 */
enum class ReadingTheme(
    val id: String,
    val labelZh: String,
    val labelEn: String,
    /** 这套主题偏深色。只用来挑派生配色时要浅色还是深色方案。 */
    val prefersDark: Boolean,
) {
    DEFAULT("default", "默认", "Default", false),
    PAPER("paper", "素白", "Plain", false),
    CREAM("cream", "淡彩", "Tinted", false),
    NIGHT("night", "夜色", "Dim", true),
    INK("ink", "墨黑", "Ink", true);

    fun style(
        colors: ReadingColors,
        textScale: Int = 100,
        vertical: Boolean = false,
        margin: Int = 20,
        lineHeight: Float = 1.7f,
        mode: ReaderMode = ReaderMode.PAGED,
        cornerQuotes: Boolean = false,
        fontFamilyCss: String = "",
    ): ReaderStyle =
        ReaderStyle(
            background = colors.background,
            foreground = colors.foreground,
            link = colors.link,
            textScale = textScale,
            vertical = vertical,
            margin = margin,
            lineHeight = lineHeight,
            mode = mode,
            dark = colors.dark,
            cornerQuotes = cornerQuotes,
            fontFamilyCss = fontFamilyCss,
        )

    companion object {
        /**
         * 依 id 取主题。
         *
         * 认不得的 id 一律回 [DEFAULT]：旧版存的是 paper/cream/…，这些 id 都还在； 真的遇到不认识的值（改过名字、手改过设定档），跟着莫奈走最不容易出错。
         */
        fun fromId(id: String?): ReadingTheme =
            entries.firstOrNull { it.id == id } ?: LEGACY[id] ?: DEFAULT

        /**
         * 旧 id 的落点。
         *
         * 改版前“青瓷”是一套绿色纸；莫奈化之后绿色纸不再成立，但直接把它 推回“默认”会让老用户觉得书突然变了样，所以接到同样是浅色的“淡彩”。
         */
        private val LEGACY = mapOf("celadon" to CREAM)

        /** 依界面语言挑名称；没有对应翻译就用英文。 */
        fun label(theme: ReadingTheme, chinese: Boolean): String =
            if (chinese) theme.labelZh else theme.labelEn
    }
}
