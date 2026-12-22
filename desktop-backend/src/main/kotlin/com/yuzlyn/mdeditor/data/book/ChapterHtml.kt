package com.yuzlyn.mdeditor.data.book

import java.util.Locale

/**
 * 翻页方式：整页翻动，或连续滚动（可选滚动轴）。
 *
 * 滚动轴之所以要能选，是因为阅读习惯差异很大：横排的人多半想往下滑， 直排的人习惯从右往左滑；也有人横排时偏好左右滑（像看长卷）。 所以不把“滚动方向”绑死在排版方向上，三种都给。
 */
enum class ReaderMode(val id: String) {
    /** 一屏一页，点左右（直排是左右相反）翻页。 */
    PAGED("paged"),

    /** 连续滚动，往下滑。 */
    SCROLL_VERTICAL("scroll-v"),

    /** 连续滚动，往左滑（直排就是从右往左）。 */
    SCROLL_HORIZONTAL("scroll-h");

    val isScroll: Boolean
        get() = this != PAGED

    /** 滚动轴是不是横向。 */
    val scrollsHorizontally: Boolean
        get() = this == SCROLL_HORIZONTAL

    companion object {
        fun fromId(id: String?): ReaderMode =
            entries.firstOrNull { it.id == id }
                // 旧版只有 `scroll` 一个值，当时靠排版方向决定轴向；
                // 读到旧值时由呼叫端用 [defaultFor] 换算，这里只保证不炸。
                ?: PAGED

        /** 这个 id 认不认得（`scroll` 是旧版的单一滚动值）。 */
        fun isKnown(id: String?): Boolean = id == "scroll" || entries.any { it.id == id }

        /** 该排版方向下最顺手的默认：直排横滑、横排下滚。 */
        fun defaultFor(vertical: Boolean): ReaderMode =
            if (vertical) SCROLL_HORIZONTAL else SCROLL_VERTICAL
    }
}

/**
 * 阅读版面的外观设定。
 *
 * 只描述“怎么排”，不涉及 Compose 型别，所以这个文件可以进纯 JVM 单元测试。
 *
 * 排版数值参考 Apple HIG 与 Apple Books 的阅读版面： 正文行高 1.7（HIG 的 body 是 17pt/22pt ≈ 1.29，但中文长文献要更松才不挤）、 页边留白
 * 20（HIG 建议 16–20pt）、标题不跨页、段落至少留两行。
 */
data class ReaderStyle(
    val background: Long,
    /** 正文颜色。 */
    val foreground: Long,
    val link: Long,
    /**
     * 字级百分比（100 = 书自己的大小）。
     *
     * 由 WebView 的 `textZoom` 套用，不写进 CSS：`-webkit-text-size-adjust` 在 `width=device-width` 的页面上会被
     * Chrome 忽略，而书里的字级有 px 也有 em， 只有 textZoom 能一次盖住两种。
     */
    val textScale: Int = 100,
    /** 直排（由上而下、由右而左）。 */
    val vertical: Boolean = false,
    /**
     * 中文引号改排直角引号（“” → “”）。见 [CornerQuotes]。
     *
     * 这一项在**生成 HTML 时**就改掉，不是载入后才用脚本换：分页是靠量测 DOM 算出来的， 字形宽度一变就得重新分页，先换好只量一次，页码才不会跳。
     */
    val cornerQuotes: Boolean = false,
    /** 页边留白，单位 px（等于 dp）。写进 CSS，书页才会整窗翻动而不是在框里滑。 */
    val margin: Int = 20,
    val lineHeight: Float = 1.7f,
    val mode: ReaderMode = ReaderMode.PAGED,
    /**
     * 深底浅字。
     *
     * 只用来宣告 `color-scheme`：WebView 的卷轴、选取反白、书里没指定颜色的 表单控件都会跟着这个值转深，否则会在墨黑纸上留下一条亮白卷轴。
     */
    val dark: Boolean = false,
    /**
     * 自订字体的 CSS（`@font-face` 加上覆盖书本 font-family 的规则）；空字符串＝不套。
     *
     * 由呼叫端组好再传进来：这一层不该知道字体档存在哪，也不该碰文件系统。
     */
    val fontFamilyCss: String = "",
) {

    fun css(): String {
        val bg = hex(background)
        val fg = hex(foreground)
        val accent = hex(link)
        val writing = if (vertical) "vertical-rl" else "horizontal-tb"
        val edge = margin.coerceIn(8, 64)
        val lead = String.format(Locale.US, "%.2f", lineHeight.coerceIn(1.2f, 2.4f))
        // 选取底色从连结色派生：同一个主题里只有一个彩色，选取不该再引入第二个色相。
        // 32% 与注释编辑器一致：看得出范围、又不会让字糊掉；端点用实色，长按当下就知道头尾在哪。
        val selR = ((link shr 16) and 0xFF).toInt()
        val selG = ((link shr 8) and 0xFF).toInt()
        val selB = (link and 0xFF).toInt()
        return """
            :root {
              --rd-lh: $lead;
              --rd-sel: rgba($selR, $selG, $selB, 0.32);
              --rd-sel-edge: $accent;
            }
            $fontFamilyCss
            html {
              writing-mode: $writing;
              background: $bg;
              color: $fg;
              -webkit-text-size-adjust: 100%;
              text-size-adjust: 100%;
              overscroll-behavior: none;
            }
            body {
              margin: 0;
              padding: 0;
              background: $bg !important;
              color: $fg;
              line-height: var(--rd-lh);
              text-align: justify;
              text-justify: inter-ideograph;
              word-break: break-word;
              overflow-wrap: break-word;
              line-break: strict;
              font-kerning: normal;
              -webkit-font-smoothing: antialiased;
              -webkit-tap-highlight-color: transparent;
              /* 原生选取会被我们自己的长按选取取代：两套手柄同时出现会互相打架，
                 而且系统工具列的“复制／全选”无法加入查词。 */
              -webkit-user-select: none;
              user-select: none;
            }
            /* 书自己的 CSS 常把颜色写死；阅读主题要盖得过，否则夜间模式会出现白底黑字。 */
            body, body p, body div, body span, body section, body article,
            body li, body td, body th, body blockquote, body dd, body dt,
            body h1, body h2, body h3, body h4, body h5, body h6, body pre {
              color: $fg !important;
              background-color: transparent !important;
            }
            /* 行距：书几乎都把 line-height 写死在 p / div 的 font 简写里，不加 !important 盖不掉。 */
            body p, body div, body li, body dd, body dt, body blockquote,
            body td, body th, body pre {
              line-height: var(--rd-lh) !important;
            }
            /* 字重：出版转档的 CSS 十之八九写成 `font: normal normal 300 1.2em/1.7em …`，
               也就是 Light 300。细字重 + 小字号 + 长段落是 HIG 明列的易读性灾难
               （三项同时出现一个都不许有），手机上尤其糊成一团。
               正文提到 400，标题 600，粗体仍留 700；span 不动，避免把书用
               inline style 做的强调一起压平。 */
            body, body p, body div, body li, body dd, body dt, body td,
            body blockquote, body section, body article, body font, body pre {
              font-weight: 400 !important;
            }
            body h1, body h2, body h3, body h4, body h5, body h6,
            .fb2-title, .fb2-subtitle {
              font-weight: 600 !important;
            }
            body b, body strong, body th, body b *, body strong * {
              font-weight: 700 !important;
            }
            /* 标题：不能被切成两半，也不能孤零零留在页尾（HIG 的可读性原则）。 */
            body h1, body h2, body h3, body h4, body h5, body h6 {
              line-height: 1.35 !important;
              break-inside: avoid;
              break-after: avoid;
              page-break-inside: avoid;
              page-break-after: avoid;
              -webkit-column-break-inside: avoid;
              -webkit-column-break-after: avoid;
            }
            /* 直排时整章的每一行都必须等高，栏宽才会一致、页界才会落在栏线上；
               标题原本 1.35 的行高会让那几栏变窄，翻页就会露出半个字。 */
            html.rd-vertical #__stage, html.rd-vertical #__stage * {
              line-height: var(--rd-lh) !important;
            }
            /* 直排是“重排”而不是“照原版式摆”：出版转档的书几乎都在外层
               div / p 上挂着左右 padding（例如 `div.tt2 { padding: 0 2em }`），
               横排时只是缩排、看不出问题，直排时却会让整块往左缩、右边空出一大条。
               这里对**整棵子树**归零，每列都从留白线起排（text-indent 不受影响，
               段落首行缩进照旧）。
               注意选择器不能包含 #__stage 自己——留白是它自己的定位值，
               加了 !important 会把脚本算出来的页边留白一起清掉。 */
            html.rd-vertical #__stage * {
              margin-left: 0 !important;
              margin-right: 0 !important;
              padding-left: 0 !important;
              padding-right: 0 !important;
            }
            /* 不设 orphans / widows：中文短段（诗词的一句就是一段）很常见，
               要求“至少留两行”会让整句被推到下一页，页尾留一大块空白反而更难看。 */
            body img, body svg, body video, body figure, body table {
              break-inside: avoid;
              page-break-inside: avoid;
              max-width: 100% !important;
            }
            body img, body svg, body video { height: auto; }
            /* 单张大图（封面、插页）不可以高过一页，否则分页会把它切掉。 */
            body img, body svg { max-height: calc(100vh - ${edge * 2}px); }
            body table { max-width: 100%; }
            body pre, body code { white-space: pre-wrap; word-break: break-word; }
            body a, body a * { color: $accent !important; }
            /* FB2 没有自己的 CSS，这几条让它别看起来像原始 XML。 */
            .fb2-title {
              display: block; font-size: 1.3em; font-weight: 600;
              text-align: center; margin: 1.1em 0 .9em;
            }
            .fb2-subtitle { display: block; font-weight: 600; text-align: center; margin: 1em 0; }
            .fb2-p { margin: 0 0 .8em; text-indent: 2em; }
            .fb2-epigraph { display: block; margin: 1em 2em; font-style: italic; }
            .fb2-poem { display: block; margin: 1em 0 1em 2em; }
            .fb2-v { display: block; }
            .fb2-note { display: block; margin: 1em 0; font-size: .92em; }
            .fb2-image { display: block; text-align: center; }
            /* 页面窗口：它就是“一页”的可视范围。
               用 fixed 而不是 absolute：absolute 的包含块是 body，书的 CSS 一旦给
               body 加了定位/尺寸，窗口就会跟着 body 走。
               这里的 margin/padding 必须 !important 压成 0——出版转档的书几乎都用
               裸标签选择器（`div { margin: 1em }`），#__viewport 本身是个 div，
               被加上 16px 外距后 clientWidth 就从 360 变成 328：整个版心按 328 排版，
               右边和底部各空出一条，看起来就是“正文没居中、偏到右下”。 */
            #__viewport {
              position: fixed; top: 0; right: 0; bottom: 0; left: 0;
              margin: 0 !important; padding: 0 !important; border: 0 !important;
              overflow: hidden;
              /* 分页模式下脚本会把它改成 overflow-x:auto（要合成器卷动才不掉帧），
                 卷轴不能因此冒出来——位移全由脚本控制，用户不该看到也拖不动它。 */
              scrollbar-width: none;
            }
            #__viewport::-webkit-scrollbar { width: 0; height: 0; display: none; }
            /* 章节容器：一次只装一章，所以它就是一页长条。
               margin/padding 压回 0（不加 !important，滚动模式要能用内联样式改）：
               书的 `div { margin: 1em }` 会连 #__stage 一起加框，整页就往内缩一圈。 */
            #__stage {
              box-sizing: border-box;
              display: block;
              background: $bg;
              margin: 0;
              padding: 0;
            }
            /* 一章一个块。横排时脚本把它排成 flex（一页接一页往右），
               直排时靠 vertical-rl 的区块流向自然从右往左排。 */
            #__stage > .__ch {
              display: block;
              margin: 0;
              padding: 0;
            }
            #__stage > .__ch > .__cols {
              margin: 0;
              padding: 0;
            }
            /* 分页模式＝“一页就是一个矩形”：书给段落／容器加的左右内外距全部归零，
               版心左界恒为留白、右界恒为 vw−留白，才可能左右严格对称。
               滚动模式保留书原本的缩排（那是“照原版式读”的体验）。 */
            html.rd:not(.rd-scroll) #__stage * {
              margin-left: 0 !important;
              margin-right: 0 !important;
              padding-left: 0 !important;
              padding-right: 0 !important;
            }
            /* 封面：一张图铺满整页，不要留白也不要分栏。 */
            body.rd-cover #__stage {
              display: flex !important;
              align-items: center;
              justify-content: center;
              padding: 0 !important;
            }
            body.rd-cover #__stage > .__ch,
            body.rd-cover #__stage > .__ch > .__cols {
              width: 100%;
              height: 100%;
              display: flex;
              align-items: center;
              justify-content: center;
              margin: 0 !important;
              padding: 0 !important;
            }
            body.rd-cover #__stage img,
            body.rd-cover #__stage svg {
              width: 100%;
              height: 100%;
              max-height: 100%;
              object-fit: contain;
            }
            /* 选取层：固定定位、完全不接收触控，只是把 Range 的每一段矩形画成底色。
               放在 fixed 图层而不是包进正文，是因为直排的选取会跨栏、跨页，
               一旦跟着卷动容器走，页一翻就整片错位。 */
            #__sel {
              position: fixed; top: 0; right: 0; bottom: 0; left: 0;
              margin: 0; padding: 0; border: 0;
              pointer-events: none;
              z-index: 2147483000;
              display: none;
              /* 覆盖层永远用横排座标：直排书的 body 是 vertical-rl，
                 继承下来会让 left/top 的语意跟着转，矩形就对不上字。 */
              writing-mode: horizontal-tb;
              direction: ltr;
            }
            /* 同一栏（直排）／同一行（横排）只画一个连续矩形；
               圆角只给整个选取的最前与最后，中间相接处保持直角。
               旧版每个 client rect 都收 3px 圆角，跨行或跨栏时就变成一节一节的拼贴。 */
            /* 一定要 !important：上面那条 `body div { background-color: transparent
               !important }` 是为了盖掉书本自己的白底，却也把覆盖层的 div 一起清成
               透明——选取一直有画，只是从来看不见。ID + class 的优先级高过 body div。 */
            #__sel .__h {
              position: absolute;
              background: var(--rd-sel) !important;
              border-radius: 0;
            }
            html.rd-vertical #__sel .__h.rd-start {
              border-top-left-radius: 3px;
              border-top-right-radius: 3px;
            }
            html.rd-vertical #__sel .__h.rd-end {
              border-bottom-left-radius: 3px;
              border-bottom-right-radius: 3px;
            }
            html:not(.rd-vertical) #__sel .__h.rd-start {
              border-top-left-radius: 3px;
              border-bottom-left-radius: 3px;
            }
            html:not(.rd-vertical) #__sel .__h.rd-end {
              border-top-right-radius: 3px;
              border-bottom-right-radius: 3px;
            }
            #__sel .__e {
              position: absolute;
              background: var(--rd-sel-edge) !important;
              border-radius: 2px;
            }
            /* 把手的触控区：44×44、完全透明，盖在端点横条上。
               父层 #__sel 是 pointer-events:none，只有这颗子元素收回事件，
               所以拖把手时页面不会翻页，其余区域照常点击。 */
            #__sel .__grip {
              position: absolute;
              width: 44px;
              height: 44px;
              margin: 0;
              padding: 0;
              border: 0;
              background: transparent !important;
              pointer-events: auto;
              touch-action: none;
              -webkit-tap-highlight-color: transparent;
            }
            /* 章末不放任何“下一章”按钮：滑到尽头再推一下就换章，页面上不该多一块东西。 */
        """
            .trimIndent()
    }

    val isDark: Boolean
        get() = luminance(background) < 0.45

    private fun hex(value: Long): String = "#%06X".format(value and 0xFFFFFF)

    private fun luminance(value: Long): Double {
        fun channel(shift: Int): Double {
            val raw = ((value shr shift) and 0xFF) / 255.0
            return if (raw <= 0.04045) raw / 12.92 else Math.pow((raw + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}

/**
 * 把**一章**的正文包成可以交给 WebView 的完整文件。
 *
 * ## 为什么一次只装一章
 *
 * 这是 Readest（它的渲染内核是 foliate-js 的 `paginator.js`）的骨架， 也是“不卡”的唯一原因。
 *
 * 先前试过把整本书排进同一份文件（331 章、51 万 px 宽的单一图层）， 结果 WebView 的渲染行程直接卡死——真机日志是 `Choreographer: Skipped 10599
 * frames!`（约 3 分钟没有回应）。 而一章只有十来页、几千 px，排版与卷动都是毫秒级。
 *
 * “整本书一路读到底”不是靠把书塞进一个文件，而是靠脚本在章界**就地换内容**： [fragment] 生成下一章的片段，替换 `#__stage` 的子树。没有 `loadData`、
 * 没有白屏、也没有重新解析书的样式表。
 *
 * ## 三件事必须自己做
 * 1. **剥掉脚本**。EPUB 允许书里带 JavaScript，那是别人的程序码，在我们的 WebView 里跑等于把本机能力交出去；阅读用不到，一律移除。
 * 2. **改写资源路径**。书里的 `../Images/a.jpg`、`kindle:embed:0001` 全部换成 阅读器自己的 URL 空间，图片与样式才载得到。
 * 3. **注入排版与翻页脚本**。书原本的 `<head>` 在前、阅读器的样式在后， 同优先级时我们才盖得过它。
 *
 * @param chapter 目前章节的绝对章号（0 基）。脚本回报位置、换章都用它。
 * @param chapterCount 全书章数；脚本靠它判断“还有没有下一章”。
 */
object ChapterHtml {

    private const val BLANK_IMAGE =
        "data:image/gif;base64,R0lGODlhAQABAAAAACH5BAEKAAEALAAAAAABAAEAAAICTAEAOw=="

    /** 生成阅读器主文件；`#__stage` 里先放好 [chapter] 这一章。 */
    fun build(
        book: Book,
        content: ChapterContent,
        style: ReaderStyle,
        chapter: Int = 0,
        chapterCount: Int = 1,
        initialAnchor: String? = null,
        initialFraction: Float = 0f,
    ): String {
        val lang = book.metadata.language?.takeIf { it.isNotBlank() } ?: "zh"
        val cover = isCoverPage(content.html)
        return buildString {
            append("<!DOCTYPE html><html lang=\"").append(escape(lang)).append("\" class=\"rd")
            if (style.vertical) append(" rd-vertical")
            if (style.mode.isScroll) append(" rd-scroll")
            append("\"><head><meta charset=\"utf-8\">")
            append(
                "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no\">"
            )
            // 告诉内核这一页是深底：卷轴、选取、原生控件才会用深色版本。
            append("<meta name=\"color-scheme\" content=\"")
            append(if (style.dark) "dark" else "light")
            append("\">")
            append("<title>").append(escape(book.metadata.title)).append("</title>")
            headLinks(book, content).forEach { append(it) }
            append("<style id=\"__rdstyle\">").append(style.css()).append("</style>")
            append("</head><body")
            if (cover) append(" class=\"rd-cover\"")
            append("><div id=\"__viewport\"><div id=\"__stage\">")
            append(sectionOf(book, content, chapter, style.cornerQuotes, withLinks = false))
            append("</div></div>")
            append(
                script(
                    vertical = style.vertical,
                    scroll = style.mode.isScroll,
                    scrollX = style.mode.scrollsHorizontally,
                    cover = cover,
                    margin = style.margin.coerceIn(8, 64),
                    chapter = chapter.coerceAtLeast(0),
                    chapterCount = chapterCount.coerceAtLeast(1),
                    initialAnchor = initialAnchor,
                    initialFraction = initialFraction,
                )
            )
            append("</body></html>")
        }
    }

    /**
     * 只生成一章的内容片段，供页内脚本换章时塞进 `#__stage`。
     *
     * 片段带 `<link>`：换到用另一套样式表的章时，脚本的 `adoptLinks()` 会把它们搬进 `<head>`，所以换章之后的版式跟第一次打开时完全一样。
     *
     * [cornerQuotes] 一定要跟主文件的 [ReaderStyle.cornerQuotes] 一致： 换章是就地换 DOM，没有第二次改写的机会，这里漏掉就会出现“前半本是“”、
     * 翻过章界又变回 “””。
     */
    fun fragment(
        book: Book,
        content: ChapterContent,
        chapter: Int,
        cornerQuotes: Boolean = false,
    ): String = sectionOf(book, content, chapter, cornerQuotes, withLinks = true)

    private fun sectionOf(
        book: Book,
        content: ChapterContent,
        chapter: Int,
        cornerQuotes: Boolean,
        withLinks: Boolean,
    ): String {
        val raw = content.html
        val head = HEAD.find(raw)?.groupValues?.get(1).orEmpty()
        val body =
            BODY.find(raw)?.groupValues?.get(1)
                ?: if (HEAD.containsMatchIn(raw)) raw.substringAfter("</head>", "") else raw
        val cleanHead =
            rewriteStyleBlocks(
                book,
                content.basePath,
                rewriteUrls(book, content.basePath, stripScripts(head)),
            )
        val cleanBody =
            rewriteStyleBlocks(
                book,
                content.basePath,
                rewriteUrls(book, content.basePath, stripScripts(body)),
            )
        // 引号改写放在最后：前面的路径改写与脚本剥除都按原样比对，不该先看到“”。
        val quotedBody = if (cornerQuotes) CornerQuotes.apply(cleanBody) else cleanBody
        // `<link>` 一律由呼叫端决定放哪里：主文件放 <head>，换章片段放最前面
        // （脚本会搬去 <head>）。留在这里会重复载入同一份 CSS。
        // `<title>` / `<meta>` / `<base>` 是文件级的，塞进 body 没有意义，一并清掉。
        val headStyle = DOC_META.replace(LINK.replace(cleanHead, ""), "")
        return buildString {
            if (withLinks) {
                LINK.findAll(cleanHead)
                    .map { it.value.trim() }
                    .filter { STYLESHEET.containsMatchIn(it) }
                    .distinct()
                    .forEach { append(it) }
            }
            val bodyClass = bodyClassOf(raw)
            append("<section class=\"__ch")
            if (bodyClass.isNotBlank()) append(' ').append(escape(bodyClass))
            append("\" data-c=\"").append(chapter).append("\"><div class=\"__cols\">")
            append(headStyle)
            append(quotedBody)
            append("</div></section>")
        }
    }

    /**
     * 这一章 `<head>` 里的样式表连结（已改写成阅读器的 URL 空间）。
     *
     * 每个 `<link>` 都打上 `data-ch-style`：它标明“这份样式表是**这一章**带来的”。 换章时脚本靠这个记号把上一章的样式表撤掉，见 `adoptLinks`。
     */
    private fun headLinks(book: Book, content: ChapterContent): List<String> {
        val head = HEAD.find(content.html)?.groupValues?.get(1).orEmpty()
        if (head.isBlank()) return emptyList()
        val clean = rewriteUrls(book, content.basePath, stripScripts(head))
        return LINK.findAll(clean)
            .map { it.value.trim() }
            .filter { STYLESHEET.containsMatchIn(it) }
            .distinct()
            .map { link -> link.replaceFirst("<link", "<link data-ch-style=\"\"") }
            .toList()
    }

    /**
     * 这一章是不是“只有一张图”。
     *
     * 封面章节各家做法不同：有的 `img`、有的 `svg` 包 `<image>`；共通点是没有正文。 这种页面要铺满整屏，不能按一般正文排版（否则就是上图下白）。
     */
    fun isCoverPage(html: String): Boolean {
        val pictures = IMG.findAll(html).count() + SVG_IMAGE.findAll(html).count()
        if (pictures != 1) return false
        return TEXT_ONLY.replace(html, " ").replace("&nbsp;", " ").trim().length < 32
    }

    /** 脚本与事件属性一律移除；`javascript:` 连结也一并中和。 */
    fun stripScripts(html: String): String {
        var result = SCRIPT.replace(html, "")
        result = HANDLER.replace(result, "")
        result =
            result.replace(Regex("""(?i)href\s*=\s*(["'])\s*javascript:[^"']*\1"""), "href=\"#\"")
        return result
    }

    /** 改写所有 URL 属性（`src` / `href` / `poster` / `xlink:href`）。 */
    private fun rewriteUrls(book: Book, basePath: String, html: String): String =
        ATTR.replace(html) { match ->
            val name = match.groupValues[1]
            val quoted = match.groupValues[2]
            val value = match.groupValues[3].ifEmpty { match.groupValues[4] }
            val quote = if (quoted.startsWith("\"")) "\"" else "'"
            val rewritten = resolveValue(book, basePath, value, name)
            if (rewritten == null) match.value else "$name=$quote$rewritten$quote"
        }

    /** `<style>` 区块里的 `url()` 也要改，否则书的装饰图全成了空白。 */
    private fun rewriteStyleBlocks(book: Book, basePath: String, html: String): String =
        STYLE_BLOCK.replace(html) { match ->
            val css = CssRewriter.rewrite(match.groupValues[1]) { book.resolveHref(basePath, it) }
            "<style>" + css + "</style>"
        }

    private fun resolveValue(
        book: Book,
        basePath: String,
        value: String,
        attrName: String,
    ): String? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()
        if (lower.startsWith("data:") || lower.startsWith("mailto:") || lower.startsWith("tel:"))
            return null
        if (lower.startsWith("javascript:")) {
            return if (attrName.equals("href", true)) "#" else null
        }
        // 外部网址留着，点下去由 ViewClient 拦下来交给浏览器。
        if (lower.startsWith("http://") || lower.startsWith("https://")) return null
        if (trimmed.startsWith("#")) return null

        val key = book.resolveHref(basePath, trimmed)
        val isImageLike =
            attrName.equals("src", true) ||
                attrName.equals("poster", true) ||
                attrName.equals("xlink:href", true)
        if (key == null) {
            // 解析不出来：图片给 1×1 透明图，连结指向本页，免得整页跳去不存在的路径。
            return when {
                isImageLike -> BLANK_IMAGE
                attrName.equals("href", true) -> "#"
                else -> null
            }
        }
        val base =
            when {
                key.startsWith("chapter:") ->
                    ReaderPaths.PREFIX + "chapter/" + key.removePrefix("chapter:")
                // EPUB 的章节就是 ZIP 里的一般文件，靠 book 自己回答“这个路径是不是正文”。
                else ->
                    book.chapterOfResource(key)?.let { ReaderPaths.PREFIX + "chapter/$it" }
                        ?: ReaderPaths.absoluteResource(key)
            }
        val fragment =
            if (trimmed.contains('#')) trimmed.substringAfter('#').takeIf { it.isNotEmpty() }
            else null
        return if (fragment != null) "$base#$fragment" else base
    }

    private fun bodyClassOf(raw: String): String =
        BODY_TAG.find(raw)
            ?.groupValues
            ?.get(1)
            ?.let { Xml.attrs(it)["class"] }
            .orEmpty()
            .replace(Regex("""\brd(-\w+)?\b"""), "")
            .trim()

    @Suppress("LongParameterList", "LongMethod")
    private fun script(
        vertical: Boolean,
        scroll: Boolean,
        scrollX: Boolean,
        cover: Boolean,
        margin: Int,
        chapter: Int,
        chapterCount: Int,
        initialAnchor: String?,
        initialFraction: Float,
    ): String {
        val anchor =
            initialAnchor?.let { "'" + it.replace("\\", "\\\\").replace("'", "\\'") + "'" }
                ?: "null"
        val start = String.format(Locale.US, "%.4f", initialFraction.coerceIn(0f, 1f))
        return """
<script>
(function () {
  var T0 = (window.performance && performance.now) ? performance.now() : 0;

  var V = $vertical;         // 直排（vertical-rl）
  var SCROLL = $scroll;      // 連續滾動
  var SCROLL_X = $scrollX;   // 滾動軸是不是橫向
  var COVER = $cover;        // 只有一張圖的封面頁
  var M = $margin;           // 頁邊留白（px）
  var CUR = $chapter;        // 目前章（絕對章號）
  var COUNT = $chapterCount; // 全書章數
  var START = $start;        // 上次讀到的章內比例
  var ANCHOR = $anchor;

  // ── 只有两种位移模型 ────────────────────────────────────────────────
  //
  //   PAGED   一屏一页：脚本算页、跟手拖、放手吸附。
  //   SCROLL  连续：整章是一条长卷，位移全部交给浏览器原生卷动。
  //
  // 差别只在这里。下面所有东西——页号、进度、边界、换章——都从
  // [readPos] 一个出口推出来，没有任何“目前第几页”的变量可以跟实际
  // 位移对不上。旧版把 page 存成状态，再用两套公式互相换算，只要其中
  // 一次量测失败（字体晚到、样式表晚到、重排），状态就永久跑掉，
  // 于是出现“章末再往前 → 回到本章开头”这种绕圈。
  var PAGED = !SCROLL;

  // 直排一定是横向卷动（vertical-rl 的区块方向就是从右往左），
  // “直排 + 上下滚”因此直接并到横向，不留第三条程序路径。
  var AXIS_X = PAGED || SCROLL_X || V;

  var view = document.getElementById('__viewport');
  var stage = document.getElementById('__stage');
  var sec = null;

  var VW = 0, VH = 0;
  var NEG = false;   // 捲動容器的 scrollLeft 是否為負方向（直排就是）
  var N = 1;         // 本章正文頁數（不含幻影頁）
  var P = 1;         // 一頁的步進（px）
  var laying = false;           // 排版中：此刻的 scroll 事件不算數
  var glideRaf = 0, glideTimer = 0, nudgeTimer = 0, slideTimer = 0;
  var lastDragAt = 0;
  var switchSeq = 0;            // 換章序號：樣式表晚到時用來判斷「還是不是那一次」

  // 长按选取。整套自己画（见下面的 selection 区块）：原生选取被 user-select:none 关掉，
  // 因为系统工具列无法加入“查词”，而且直排时原生手柄会落在错误的一侧。
  var SEL = { on: false, range: null, text: '', box: null };
  var selPress = null;          // 這次按下的起點；放手或移動就清掉
  var selTimer = 0;             // 長按計時器
  var selAnchor = null;         // 起點那個詞的邊界，拖曳時從它往兩側延伸
  var selGrip = null;           // 正在拖的是哪一端：'start' / 'end'
  var selFixed = null;          // 拖把手時固定不動的另一端（文字節點 + offset）
  var selConsumeClick = false;  // 選取剛結束的那一下 click 不該翻頁
  var selLast = { text: '', l: 0, t: 0, r: 0, b: 0 };

  function clamp(v, lo, hi) { return v < lo ? lo : (v > hi ? hi : v); }
  function stamp() { return Date.now(); }

  // ── 几何 ────────────────────────────────────────────────────────────
  // 一律取自“页面窗口”这个真实盒子，不用 window.innerWidth/innerHeight：
  // 那两个值在缩放、insets、书的 CSS 动到 body 时都会歪。
  function readViewport() {
    var w = view.clientWidth, h = view.clientHeight;
    VW = w > 0 ? w : (window.innerWidth || 1);
    VH = h > 0 ? h : (window.innerHeight || 1);
  }
  function vw() { return VW || 1; }
  function vh() { return VH || 1; }
  /** 一页的版心（扣除两边留白）。 */
  function pageW() { return Math.max(1, vw() - 2 * M); }
  function pageH() { return Math.max(1, vh() - 2 * M); }

  // ── 位移层：唯一出口 ────────────────────────────────────────────────
  // pos = 0 是“最开头”，越大越往阅读方向。直排的 scrollLeft 是负方向
  //（negative scroll type），横排是正的——用 Math.abs 一次盖掉两种。
  function readPos() {
    return AXIS_X ? Math.abs(view.scrollLeft) : Math.max(0, view.scrollTop);
  }
  function posMax() {
    return AXIS_X
      ? Math.max(0, view.scrollWidth - view.clientWidth)
      : Math.max(0, view.scrollHeight - view.clientHeight);
  }
  function writePos(p) {
    p = clamp(p, 0, posMax());
    if (AXIS_X) view.scrollLeft = NEG ? -p : p;
    else view.scrollTop = p;
  }

  // ── 页号：从位移反推，不是状态 ──────────────────────────────────────
  //
  // 幻影页：正文前后各留一页空白，页号因此是 0 … N+1，正文是 1 … N。
  // 多了这两页，“拖到尽头”就变成一件有位置的事——位移真的走得到 0 或
  // N+1，放手时看落在哪一页就知道该不该换章，不必再靠“起手时是否在
  // 边界”去猜（旧版就是猜的，猜错就跳回章首）。foliate 的做法一模一样：
  // 它的 element 宽度 = iframe 宽度 + 两页。
  function pageOf(p) { return Math.floor((p + P / 2) / P); }
  function posOfPage(k) { return k * P; }
  function rawPage() { return PAGED ? pageOf(readPos()) : 0; }
  /** 正文第 0 页 = 版面上第 1 页。 */
  function textPage() { return clamp(rawPage() - 1, 0, N - 1); }
  function fracOf(k) { return N > 1 ? clamp((k - 1) / (N - 1), 0, 1) : 0; }
  function pageForFrac(f) { return N > 1 ? 1 + Math.round(clamp(f, 0, 1) * (N - 1)) : 1; }

  function frac() {
    if (COVER) return 0;
    if (PAGED) return fracOf(rawPage());
    var m = posMax();
    return m > 0 ? clamp(readPos() / m, 0, 1) : 0;
  }

  // ── 排版 ────────────────────────────────────────────────────────────
  function resetInline() {
    var r = document.documentElement, s = stage.style, v = view.style;
    r.style.overflow = 'hidden';
    s.display = ''; s.position = ''; s.left = ''; s.right = ''; s.top = ''; s.bottom = '';
    s.margin = ''; s.width = ''; s.height = ''; s.padding = ''; s.boxSizing = '';
    s.overflow = ''; s.flexDirection = ''; s.flexWrap = '';
    // 分页模式的翻页动画是“瞬移＋transform 补位”，换模式时如果留着
    // transform，整条长卷会一直偏著一页。
    s.transition = ''; s.transform = ''; s.willChange = '';
    v.position = ''; v.overflow = ''; v.overflowX = ''; v.overflowY = '';
    v.padding = ''; v.boxSizing = ''; v.touchAction = '';
    v.left = ''; v.right = ''; v.top = ''; v.bottom = '';
    v.scrollLeft = 0; v.scrollTop = 0;
    if (sec) {
      sec.style.width = ''; sec.style.height = '';
      var c = sec.firstElementChild;
      if (c && c.style) {
        c.style.width = ''; c.style.height = '';
        c.style.columnWidth = ''; c.style.columnCount = '';
        c.style.columnGap = ''; c.style.columnFill = '';
      }
    }
    // 直排的行距会被校正成能整除版心，换章／换方向时要先还原。
    r.style.removeProperty('--rd-lh');
  }

  // 直排的“行”本身就是一栏。版心宽除不尽栏宽时，翻页会切掉半个字；
  // 把行高（＝列宽）微调成能整除版心宽，每一页的边界就都落在栏线上。
  function fitVerticalPage() {
    var probe = null, list = stage.querySelectorAll('p, div, span');
    for (var i = 0; i < list.length; i++) {
      if (list[i].textContent.replace(/[\s\u00a0\u3000]/g, '') !== '') { probe = list[i]; break; }
    }
    var fallback = pageW() / Math.max(1, Math.round(pageW() / 28));
    if (!probe) return fallback;
    var cs = getComputedStyle(probe);
    var raw = cs.lineHeight;
    var size = parseFloat(cs.fontSize) || 16;
    var lh = raw && raw.indexOf('px') >= 0 ? parseFloat(raw) : (parseFloat(raw) || 0) * size;
    if (!(lh > 4) || lh > pageW() / 2) return fallback;
    var perPage = Math.max(1, Math.round(pageW() / lh));
    var col = pageW() / perPage;
    document.documentElement.style.setProperty('--rd-lh', col + 'px');
    return col;
  }

  // 书里常夹着空的 `<p></p>`（转档留下的换行占位）。横排时只占一行、
  // 几乎看不出来；直排时一个空段落就是**一整栏**的高度，会把第一栏白白
  // 吃掉，整章往左推一格——真机上就表现成“右边空一大条”。
  function dropEmptyBlocks() {
    var list = stage.querySelectorAll('p, div');
    for (var i = 0; i < list.length; i++) {
      var el = list[i];
      if (el.classList && el.classList.contains('__cols')) continue;
      if (el.querySelector('img, svg, video, audio, iframe, table, hr, canvas')) continue;
      if (el.textContent.replace(/[\s\u00a0\u3000]/g, '') === '') el.style.display = 'none';
    }
  }

  // ── 分栏 ────────────────────────────────────────────────────────────
  //
  // 用 column-count 而不是 column-width：column-width 只是“期望值”，
  // 容器宽或视口宽只要有一点出入，WebView 就会自己算出别的栏宽（真机
  // 量到过 275 而不是 328），于是每页平移一屏时版心偏右、右缘切掉半个字。
  // column-count 是强制均分：栏宽 = (容器宽 − (n−1)×gap)/n，而容器宽由
  // 我们自己算成 n×W + (n−1)×gap，栏宽就精确等于 W，一像素不差。

  /** 横排：一页一栏，回传这一章几页。 */
  function layoutChapterH(s) {
    var cols = s.firstElementChild || s;
    var W = pageW(), G = 2 * M, cs = cols.style, ss = s.style;
    cs.padding = '0';
    cs.columnGap = '0px';
    cs.columnFill = 'auto';
    cs.columnCount = '1';
    cs.height = 'auto';
    cs.width = W + 'px';
    ss.width = W + 'px';
    ss.height = 'auto';
    var totalH = Math.max(1, Math.ceil(cols.scrollHeight));
    var n = Math.max(1, Math.ceil(totalH / pageH()));
    for (var i = 0; i < 3; i++) {
      var inner = n * W + (n - 1) * G;
      cs.height = pageH() + 'px';
      cs.columnCount = String(n);
      cs.columnGap = G + 'px';
      cs.width = inner + 'px';
      ss.height = pageH() + 'px';
      // 章宽要扣掉最后一个栏距，否则长条末端会多出 2×留白，
      // 最后一页的版心就往左偏（幻影页的距离也会跟着算错）。
      ss.width = inner + 'px';
      if (cols.scrollWidth <= inner + 2) break;
      n++;
    }
    return n;
  }

  /** 直排：不分栏——vertical-rl 的每一“行”本来就是一栏，宽度由内容决定。 */
  function layoutChapterV(s) {
    var cols = s.firstElementChild || s;
    var W = pageW(), cs = cols.style, ss = s.style;
    cs.columnWidth = ''; cs.columnCount = ''; cs.columnGap = ''; cs.columnFill = '';
    cs.width = 'max-content';
    cs.height = pageH() + 'px';
    ss.width = 'auto';
    ss.height = pageH() + 'px';
    var w = Math.max(cols.scrollWidth, cols.offsetWidth);
    var n = Math.max(1, Math.ceil(w / W));
    ss.width = (n * W) + 'px';
    return n;
  }

  function layoutPaged() {
    var W = pageW(), G = 2 * M;
    P = V ? W : (W + G);

    view.style.position = 'fixed';
    view.style.left = '0'; view.style.top = '0';
    view.style.right = '0'; view.style.bottom = '0';
    // 分页容器必须是**真的可卷动**的盒子（overflowX:auto），不能用 overflow:hidden：
    // hidden 的盒子在 Chrome 里不算可卷动区域，不建立合成滚动层，于是每次写
    // scrollLeft 都退化成“主线程重绘”。横排一页是 CSS 多栏切出来的碎片，
    // 主线程画不动，240ms 的翻页动画就中间掉帧；直排一页是普通文字流，画得动，
    // 所以只有横排看起来卡。改成 auto 之后位移由合成器直接改，新露出的 tile
    // 交给光栅线程补，动画不再跟“画得完画不完”绑在一起。
    // 用户拖不动它：`touch-action: none` 已经把触控全部接管给脚本，卷轴另外藏掉。
    view.style.overflowX = 'auto';
    view.style.overflowY = 'hidden';
    view.style.overscrollBehavior = 'none';

    stage.style.boxSizing = 'content-box';
    // 这一条是翻页动画的关键：整个书页区块从头到尾都维持成一个合成层。
    // 翻页时改的只是它的 transform，合成线程直接搬，不重绘；
    // 若改成“动画开始才 will-change、结束就清掉”，每次促销／降级
    // 合成层都要把整片内容重画一遍——桌机实测光栅化时间因此涨了 8 倍。
    stage.style.willChange = 'transform';
    // 左右各多留一页：这就是幻影页。留白必须是 padding——块级的
    // margin 不计入可卷动区域，滚到尽头时会被吞掉。
    stage.style.padding = M + 'px ' + (M + P) + 'px';
    stage.style.height = pageH() + 'px';
    stage.style.width = 'max-content';

    if (V) {
      // vertical-rl 的区块流向本身就是从右往左，block 依序排过去就是阅读顺序。
      stage.style.display = 'block';
      fitVerticalPage();
    } else {
      stage.style.display = 'flex';
      stage.style.flexDirection = 'row';
      stage.style.flexWrap = 'nowrap';
    }
    N = Math.max(1, V ? layoutChapterV(sec) : layoutChapterH(sec));
  }

  function layoutScrolled() {
    view.style.position = 'fixed';
    view.style.left = '0'; view.style.top = '0';
    view.style.right = '0'; view.style.bottom = '0';
    if (AXIS_X) {
      view.style.overflowX = 'auto';
      view.style.overflowY = 'hidden';
    } else {
      view.style.overflowX = 'hidden';
      view.style.overflowY = 'auto';
    }
    stage.style.boxSizing = 'content-box';
    stage.style.padding = M + 'px';

    if (AXIS_X) {
      stage.style.height = pageH() + 'px';
      stage.style.width = 'max-content';
      if (V) {
        stage.style.display = 'block';
      } else {
        stage.style.display = 'flex';
        stage.style.flexDirection = 'row';
        stage.style.flexWrap = 'nowrap';
      }
      N = Math.max(1, V ? layoutChapterV(sec) : layoutChapterH(sec));
      P = 1;
    } else {
      // 纵向：书原本的缩排保留，看起来像“照原版式读”。
      //
      // box-sizing 必须是 border-box：外层统一把它设成 content-box（横向
      // 卷动要靠 max-content + padding 拼长卷），到了纵向就变成
      // `width:100% + padding:M` ＝ 比视口宽 2M，右边那一条直接被视口裁掉。
      // 真机上就表现成“左边有留白、右边切掉半个字”——看起来像没居中。
      stage.style.boxSizing = 'border-box';
      stage.style.width = '100%';
      stage.style.height = 'auto';
      stage.style.display = 'block';
      N = 1;
      P = 1;
    }
  }

  // 版面排好之后才有溢出，此刻才量得到 scrollLeft 的正负方向。
  function probeScroll() {
    if (!AXIS_X) { NEG = false; return; }
    if (posMax() < 1) { NEG = false; return; }
    var keep = view.scrollLeft;
    view.scrollLeft = -1;
    var neg = view.scrollLeft < 0;
    view.scrollLeft = 1;
    var pos = view.scrollLeft > 0;
    NEG = neg || !pos;
    view.scrollLeft = keep;
  }

  function measure() {
    laying = true;
    stopGlide();
    readViewport();
    resetInline();
    sec = stage.querySelector('.__ch') || stage;

    if (COVER) {
      view.style.position = 'absolute';
      view.style.left = '0'; view.style.top = '0';
      view.style.right = '0'; view.style.bottom = '0';
      view.style.overflow = 'hidden';
      stage.style.display = 'flex';
      stage.style.position = 'relative';
      stage.style.width = '100%';
      stage.style.height = '100%';
      N = 1;
      P = vw();
      NEG = false;
      laying = false;
      return;
    }

    dropEmptyBlocks();
    if (PAGED) layoutPaged(); else layoutScrolled();
    probeScroll();
    // 手势归属：翻页由脚本接管，必须告诉浏览器“不要抢”——否则它会先在
    // 合成线程原生滚一下、再被我们的 preventDefault 拉回来，那个“先动
    // 一下又弹回”就是黏滞。原生卷动模式则相反，要还给浏览器。
    view.style.touchAction = PAGED ? 'none' : (AXIS_X ? 'pan-x' : 'pan-y');
    laying = false;
  }

  // ── 平滑位移 ────────────────────────────────────────────────────────
  //
  // 两种做法，看模式。差别不是风格问题，是“谁在推这一帧”：
  //
  // **卷动模式**：自己逐帧写 scrollTop/scrollLeft（`glideScroll`）。
  //
  // **分页模式**：位移交给合成线程（`slideTo`）。做法是
  //   ① 先把卷动位置“瞬间”移到目标页——DOM 没有变，浏览器只要光栅化
  //      新露出的那一页；
  //   ② 再把整条长卷往反方向平移一个位移量，用 CSS transition 收回 0。
  // 动画期间改的是合成层的 transform，主线程一帧都不用插手，就算它被
  // 别的事占住，动画也照样逐帧播完。旧版每一帧都在主线程写 scrollLeft，
  // 那一帧只要没赶上 16.7ms 的预算，画面就顿一下——手机上就是“翻页有点卡”。
  //
  // 为什么不用 `scroll-behavior: smooth` 或 `scrollTo({behavior:'smooth'})`：
  // 桌机实测把主线程塞住 250ms，卷动位置一格都没动——它一样是主线程
  // 动画，换了等于没换。
  function stopGlide() {
    if (glideRaf) { cancelAnimationFrame(glideRaf); glideRaf = 0; }
    if (glideTimer) { clearTimeout(glideTimer); glideTimer = 0; }
    if (nudgeTimer) { clearTimeout(nudgeTimer); nudgeTimer = 0; }
    stopSlide();
  }

  /** 收掉分页的合成层动画，把长卷恢复成“没有位移”。 */
  function stopSlide() {
    if (slideTimer) { clearTimeout(slideTimer); slideTimer = 0; }
    if (!stage) return;
    stage.style.transition = 'none';
    stage.style.transform = '';
  }

  function glideScroll(target, ms) {
    stopGlide();
    target = clamp(target, 0, posMax());
    var from = readPos();
    ms = ms || 240;
    if (document.hidden || Math.abs(target - from) < 1) { writePos(target); report(); return; }
    var t0 = 0, done = false;
    function finish() {
      if (done) return;
      done = true;
      stopGlide();
      writePos(target);
      report();
    }
    function frame(t) {
      glideRaf = 0;
      if (!t0) t0 = t;
      var k = Math.min(1, (t - t0) / ms);
      writePos(from + (target - from) * (1 - (1 - k) * (1 - k)));
      if (k < 1) glideRaf = requestAnimationFrame(frame);
      else finish();
    }
    glideRaf = requestAnimationFrame(frame);
    // 保险：页面切到后台时 rAF 会被暂停，动画就永远停在半路。
    glideTimer = setTimeout(finish, ms + 80);
  }

  function slideTo(target, ms) {
    stopGlide();
    target = clamp(target, 0, posMax());
    var from = readPos();
    var delta = target - from;
    if (document.hidden || Math.abs(delta) < 1) { writePos(target); report(); return; }
    ms = ms || 220;
    // 瞬间到位。这一刻画面上看到的是“目标页”，所以下一步要把它推回去。
    writePos(target);
    // 内容因这次卷动在画面上的位移：横排往左（−delta），直排 negative
    // scroll 往右（+delta）。要补回翻页前的位置，所以取反。
    stage.style.transition = 'none';
    stage.style.transform = 'translate3d(' + ((NEG ? -1 : 1) * delta) + 'px,0,0)';
    // 读一次版面，让上面这组“补位”先结算；否则它和下面的终点会被合并成
    // 一次样式变更，动画根本不会跑。
    void stage.offsetWidth;
    stage.style.transition = 'transform ' + ms + 'ms cubic-bezier(.22,.61,.36,1)';
    stage.style.transform = 'translate3d(0,0,0)';
    // 位置回报排在动画“已经交出去”之后：它会走一趟 JNI 再叫 Compose 重组，
    // 摆在启动动画之前，等于自己先吃掉第一帧的预算。
    report();
    // 收尾：清除 inline 位移。不重报位置——滑动期间位移早就写定了，
    // 再报一次只是多一趟 JNI ＋ 一次重组，正好落在动画结束那一帧上。
    slideTimer = setTimeout(function () {
      slideTimer = 0;
      stage.style.transition = 'none';
      stage.style.transform = '';
    }, ms + 60);
  }

  function glideTo(target, ms) {
    if (PAGED) slideTo(target, ms);
    else glideScroll(target, ms);
  }

  /**
   * 已经在尽头还要往前：回弹一下，给“这里没有下一页”一个确认感。
   *
   * 这里刻意用逐帧写卷动位置的那条路：回弹只有 140px、130ms，而且它本来
   * 就要“先离开页界再弹回来”，用合成层要两段 transform 接力，反而更容易
   * 在中途被打断而露馅。
   */
  function nudge(dir) {
    var base = posOfPage(clamp(rawPage(), 1, N));
    glideScroll(base + dir * Math.min(140, P * 0.3), 130);
    nudgeTimer = setTimeout(function () { glideScroll(base, 170); }, 160);
  }

  // ── 换章：就地换内容，不重新载入文件 ────────────────────────────────
  //
  // 这是“整本书一路读到底”的真正做法，也是 foliate 的骨架（它每章一个
  // iframe 且只保留当前那一个）：DOM 里永远只有一章、几千 px，到边界时把
  // 下一章的片段换进来。没有 loadData、没有白屏、没有重解析样式表。
  /**
   * 把这一章带来的样式表搬进 <head>，并撤掉上一章留下的。
   *
   * 为什么要撤：书里不同章可以用完全不同的样式表。这本《唐宋词鉴赏辞典》的封面
   * 章用 `fixed.css`，里面写着 `html, body { font-size: 0 }`（固定版面的常见写法，
   * 只放一张图、不要文字）。旧版只往 <head> 加、从不删，于是翻到正文时那条
   * `font-size: 0` 还在——整份文件每一个字都排成 0×0：页数照算、翻页照走，
   * 但每一页都是空白。
   *
   * 做法是**按 href 做差集**：两章共用同一份样式表时（绝大多数的书）什么都不动，
   * 所以不会因为换章而闪一下；只有真的换了样式表才增删。
   *
   * 回传 `{ added, changed }`：`added` 是这次新增的 <link>（呼叫端等它们载入完成
   * 要再量一次版面），`changed` 表示这次换章动到了样式表，无论增或删都得重量。
   */
  function adoptLinks(box) {
    var wanted = [];
    var links = box.querySelectorAll('link[href]');
    for (var i = 0; i < links.length; i++) {
      var el = links[i];
      var href = el.getAttribute('href');
      if (el.parentNode) el.parentNode.removeChild(el);
      if (href && wanted.indexOf(href) < 0) wanted.push(href);
    }

    // 先补这一章缺的：<head> 里已经有同一个 href 就直接沿用。
    var have = {};
    var existing = document.head.querySelectorAll('link[href]');
    for (var j = 0; j < existing.length; j++) {
      have[existing[j].getAttribute('href')] = true;
    }
    var added = [];
    for (var k = 0; k < wanted.length; k++) {
      if (have[wanted[k]]) continue;
      var clone = document.createElement('link');
      clone.rel = 'stylesheet';
      clone.href = wanted[k];
      clone.setAttribute('data-ch-style', '');
      document.head.appendChild(clone);
      added.push(clone);
    }

    // 再撤上一章留下的：只动“章节带来的”，不动文件自己的。
    var mine = document.head.querySelectorAll('link[data-ch-style][href]');
    var removed = 0;
    for (var m = 0; m < mine.length; m++) {
      var node = mine[m];
      if (wanted.indexOf(node.getAttribute('href')) < 0 && node.parentNode) {
        node.parentNode.removeChild(node);
        removed++;
      }
    }
    return { added: added, changed: added.length > 0 || removed > 0 };
  }

  /**
   * 切到第 abs 章，并定位到章内比例 f（0 = 章首，1 = 章末）。
   *
   * 回传 false 代表“这次换不了”——没有这一章、片段拿不到、章号对不上。
   * 呼叫端拿到 false 必须**原地不动**。旧版没有这个约定，换章失败时
   * page 已经先被归零，画面就退回本章开头。
   */
  // ── 换章入场 ────────────────────────────────────────────────────────
  //
  // 换章是“同一本书里往前走／往回走”，不是跳到另一个地方。给它一个方向，
  // 读者才知道自己刚刚跨过了一条线——不然章与章之间只是一次闪烁。
  //
  // 用 CSS transition 而不是 Web Animations：这里要的是“一定收得回来”。
  // transition 的终点写在 inline style 上，动画没跑（后台、无头、旧内核）
  // 就是直接套终点，位置永远是对的；WAAPI 的 keyframes 没开播时，
  // 元素反而会停在起始关键格（偏了 0.14 页、还半透明）。
  //
  // 曲线取 M3 的 emphasized decelerate（cubic-bezier(0.05, 0.7, 0.1, 1)）：
  // 起步快、尾巴长，像被吸进定位。位移与透明度分开算——位移带方向感，
  // 透明度只做单纯的减速（M3 的 effects 曲线不 overshoot）；两者挤在同一条
  // 曲线会显得拖泥带水。时长是本项目的设计决定，不是 M3 规定值。
  function animateEnter(el, dir) {
    if (!el || !el.style) return;
    // 系统设了“减少动态”就不演：这种整体位移对晕动症不友善。
    try {
      var mq = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)');
      if (mq && mq.matches) return;
    } catch (e) { /* 没有 matchMedia 的 WebView：照常演 */ }
    var span = AXIS_X ? vw() : vh();
    var step = span * 0.14 * (dir >= 0 ? 1 : -1);
    // 新内容从“还没读到的那一侧”进来：
    //   直排（往左读）→ 从左缘；横排 → 从右缘；上下卷动 → 从下缘。
    // 版面前后各有一页幻影页，往任何一侧偏都不会露出内容以外的东西。
    var dx = AXIS_X ? (V ? -step : step) : 0;
    var dy = AXIS_X ? 0 : step;
    el.style.transition = 'none';
    el.style.transform = 'translate3d(' + dx + 'px,' + dy + 'px,0)';
    el.style.opacity = '0.5';
    // 读一次版面，把上面这组初值算进样式，否则下一步会被合并成“没变化”。
    void el.offsetWidth;
    el.style.transition = 'transform 340ms cubic-bezier(0.05, 0.7, 0.1, 1),' +
                          'opacity 220ms cubic-bezier(0.2, 0, 0, 1)';
    el.style.transform = 'translate3d(0,0,0)';
    el.style.opacity = '1';
    // 收尾把 inline 样式清干净：留着会让这一大块内容永远是一个合成层。
    // finish() 是保险——transition 进行到一半时把 inline 样式拿掉，执行中的
    // transition 仍会压着计算值（画面就停在半透明）；先请它直接跳到终点。
    setTimeout(function () {
      if (!el.style) return;
      try {
        if (el.getAnimations) {
          var list = el.getAnimations();
          for (var i = 0; i < list.length; i++) list[i].finish();
        }
      } catch (e) { /* 旧内核：交给下面清 inline */ }
      el.style.transition = '';
      el.style.transform = '';
      el.style.opacity = '';
    }, 420);
  }

  function switchTo(abs, f) {
    if (abs < 0 || abs >= COUNT) return false;
    if (abs === CUR) return false;              // 同一章：只重新定位，不重建 DOM
    if (!window.Android || !Android.chapterFragment) return false;

    // 换章后旧的 Range 指向已经被移除的节点，留着只会让覆盖层停在错的位置。
    selClear(true);
    var html = '';
    try { html = Android.chapterFragment(abs) || ''; } catch (e) { html = ''; }
    if (!html) return false;

    var box = document.createElement('div');
    box.innerHTML = html;
    var newSec = box.querySelector('section.__ch');
    if (!newSec) return false;
    // 片段自己带着章号。对不上就是拿错了——与其排错版，不如不动。
    var got = newSec.getAttribute('data-c');
    if (got !== null && String(abs) !== String(got)) {
      if (window.Android && Android.onMetrics) {
        Android.onMetrics('{"error":"fragment-mismatch","want":' + abs + ',"got":' + got + '}');
      }
      return false;
    }

    var adopted = adoptLinks(box);
    var seq = ++switchSeq;
    var from = CUR;
    stopGlide();
    stage.innerHTML = '';
    stage.appendChild(newSec);
    CUR = abs;
    // 封面只对“只有一张图的那一章”有意义；离开之后就是正文了。
    if (COUNT > 1) {
      COVER = false;
      if (document.body.classList) document.body.classList.remove('rd-cover');
    }

    measure();
    if (COVER) { report(); return true; }
    if (PAGED) writePos(posOfPage(pageForFrac(clamp(f, 0, 1))));
    else writePos(clamp(f, 0, 1) * posMax());
    // 定位完成才演：动画只负责“从哪一侧进来”，不负责位置。
    animateEnter(newSec, abs > from ? 1 : -1);
    report();
    reportGeometry();

    // 这一章换了样式表（增或删）时，上面那次量测不算数：新增的 CSS 是异步
    // 载入的，被撤掉的旧 CSS 也要等下一次版面才算真的失效（这本书的封面样式表
    // 就是 `html{font-size:0}`——撤掉之后正文字才长得出来）。两种情况都要重量。
    if (adopted.changed) {
      var keep = clamp(f, 0, 1);
      var redone = false;
      var again = function () {
        if (redone || seq !== switchSeq) return;
        redone = true;
        relayout(keep);
      };
      for (var i = 0; i < adopted.added.length; i++) {
        adopted.added[i].addEventListener('load', again);
        adopted.added[i].addEventListener('error', again);
      }
      requestAnimationFrame(again);
      setTimeout(again, 400);
    }
    return true;
  }

  // ── 翻页 ────────────────────────────────────────────────────────────
  //
  // 只有一个出口：往前就在版面上往前走一格，走到正文最后一页的下一格
  // （幻影页）就是换章。换不了就回弹，位置不动。
  function turn(dir) {
    if (COVER) return switchTo(CUR + dir, dir > 0 ? 0 : 1);

    if (!PAGED) {
      var span = AXIS_X ? vw() : vh();
      if (dir > 0) {
        if (readPos() >= posMax() - 1) return switchTo(CUR + 1, 0);
        glideTo(Math.min(posMax(), readPos() + span));
        return true;
      }
      if (readPos() <= 1) return switchTo(CUR - 1, 1);
      glideTo(Math.max(0, readPos() - span));
      return true;
    }

    var k = rawPage();
    if (dir > 0) {
      if (k >= N) return switchTo(CUR + 1, 0);
      glideTo(posOfPage(k + 1));
      return true;
    }
    if (k <= 1) return switchTo(CUR - 1, 1);
    glideTo(posOfPage(k - 1));
    return true;
  }

  function next() { return turn(1); }
  function prev() { return turn(-1); }

  function atEndNow() {
    if (COVER) return true;
    if (PAGED) return rawPage() >= N;
    return posMax() <= 1 || readPos() >= posMax() - 1;
  }
  function atStartNow() {
    if (COVER) return true;
    if (PAGED) return rawPage() <= 1;
    return readPos() <= 1;
  }

  function goAnchor(id) {
    if (!id) return;
    var el = document.getElementById(id);
    if (!el) {
      var list = document.getElementsByName(id);
      if (list && list.length) el = list[0];
    }
    if (!el) return;
    if (!PAGED) { el.scrollIntoView(); report(); return; }
    if (COVER) return;
    var r = el.getBoundingClientRect();
    // rect 是视口座标；补回目前的位移，就是它在长条上的位置。
    var at = V ? readPos() + (vw() - M) - r.right : readPos() + r.left - M;
    writePos(posOfPage(clamp(pageOf(at), 1, N)));
    report();
  }

  // ── 手势 ────────────────────────────────────────────────────────────
  //
  // 翻页模式只有**一组**监听：touchmove 直接写 scrollLeft。
  // 写 scrollLeft 只改卷动偏移，不触发样式重算、不必重新提交合成层；
  // 换成 transform 推一整条超宽图层，每帧都要重切 tile，就是黏滞的来源。
  var pan = null;
  if (PAGED) {
    document.addEventListener('touchstart', function (e) {
      if (COVER || !e.touches || e.touches.length !== 1) { pan = null; return; }
      stopGlide();
      var t = e.touches[0];
      var now = stamp();
      pan = { x: t.clientX, y: t.clientY, from: readPos(), lx: t.clientX, lt: now, t0: now, v: 0, on: false };
    }, { passive: true });

    document.addEventListener('touchmove', function (e) {
      if (!pan || !e.touches || e.touches.length !== 1) return;
      var t = e.touches[0];
      var dx = t.clientX - pan.x, dy = t.clientY - pan.y;
      if (!pan.on) {
        if (Math.abs(dx) < 6 && Math.abs(dy) < 6) return;
        // 明显是纵向就放手，别跟长按选字／图片拖曳抢手势。
        // 留 0.9 的余裕：拇指划弧线时纵向分量常常跟横向差不多，
        // 从前用严格的大于，这种手势会被直接丢掉——也是“滑不动”的来源。
        if (Math.abs(dx) < Math.abs(dy) * 0.9) { pan = null; return; }
        pan.on = true;
      }
      if (e.cancelable) e.preventDefault();
      var t1 = stamp(), dt = t1 - pan.lt;
      if (dt > 0) { pan.v = (t.clientX - pan.lx) / dt; pan.lx = t.clientX; pan.lt = t1; }
      // 手指往右＝内容往右走：直排露出左边（下一页），横排露出左边（上一页）。
      writePos(pan.from + (V ? dx : -dx));
    }, { passive: false });

    document.addEventListener('touchend', function () {
      var p = pan;
      pan = null;
      if (!p || !p.on) return;
      lastDragAt = stamp();
      // 放手时只做一件事：决定要停在哪一页。
      //
      // 判断的基准是“这次拖了几页”，不是“离最近的页界多远”。后者会出错：
      // 拖了 0.62 页时 pageOf 已经先四舍五入到下一页，再拿残差去判方向，
      // 就成了“拖越多反而弹回”。
      //
      // 每页的门槛是 0.28 页，甩得够快（>0.25px/ms，约 250px/s）也翻。旧版只认“几乎已经
      // 对齐页界（不到 0.18 页）又甩得够快”，于是拖三分之一页再放手会原路
      // 弹回——读者眼里就是“滑不动，只能点”。一页在手机上约 350px，
      // 三分之页也才一百出头，那正是大部分人一甩的距离。
      //
      // 不做“速度 × 页数”的惯性：一甩三四页，读者猜不到会停在哪，
      // 那是另一种手感乱。
      var raw = (readPos() - p.from) / P;     // 拖了幾頁，正數＝往閱讀方向
      // 速度取两把：最后一格的瞬时速度（甩出去那一下）和整段手势的平均速度。
      // 只看瞬时的话，手指在放手前微微减速就判不出“这是甩”；只看平均的话，
      // 拖到一半停住想一想再放手，也会被当成甩。
      var vel = V ? p.v : -p.v;               // 換算成「往閱讀方向為正」
      if (!isFinite(vel)) vel = 0;
      var dur = Math.max(1, stamp() - p.t0);
      var avg = raw * P / dur;
      if (!isFinite(avg)) avg = 0;
      var whole = raw < 0 ? Math.ceil(raw) : Math.floor(raw);
      var frac = raw - whole;
      var fast = Math.abs(vel) >= 0.25 || Math.abs(avg) >= 0.25;
      // 方向一律看净位移。拖出去又拖回来（raw≈0）不算翻页——那里没有方向，
      // 从前用 `raw >= 0 ? 1 : -1` 会让这种手势默认往前跳一页。
      // 甩的门槛另外要求至少走了 5% 页宽，免得指尖一点抖动就翻页。
      var dir = raw > 0 ? 1 : (raw < 0 ? -1 : 0);
      var flick = fast && Math.abs(raw) >= 0.05;
      var turn = (Math.abs(frac) >= 0.28 || flick) ? dir : 0;
      if (!isFinite(turn)) turn = 0;
      var k = pageOf(p.from) + whole + turn;
      if (k <= 0) {
        if (!switchTo(CUR - 1, 1)) glideTo(posOfPage(1));
        return;
      }
      if (k >= N + 1) {
        if (!switchTo(CUR + 1, 0)) glideTo(posOfPage(N));
        return;
      }
      glideTo(posOfPage(k));
    }, { passive: true });
  }

  // 原生卷动模式：拖动、惯性、边界回弹全由浏览器负责，这里一个
  // touchmove 都不注册——只要页面上有 non-passive 的 touchmove，浏览器
  // 就不敢立刻开始滚动（要等 JS 跑完才决定），那 100ms 就是另一种黏滞。
  // 只补一个章界手势：起手时就已经在尽头、又继续往阅读方向推。
  //
  // “往阅读方向”不是固定往左：直排横滑是手指往右（内容跟着手指走，
  // 露出左边＝后面的页），横排横滑是往左，上下滚是往上。旧版写死
  // `main < 0`，于是直排滑到章末往左拖只会后退、往右拖才换章，
  // 读者看到的就是“方向乱跳”。
  var FWD_SIGN = AXIS_X ? (V ? 1 : -1) : -1;
  var edge = null, edgeStamp = 0;
  if (!PAGED) {
    document.addEventListener('touchstart', function (e) {
      if (!e.touches || e.touches.length !== 1) { edge = null; return; }
      var t = e.touches[0];
      edge = { x: t.clientX, y: t.clientY, end: atEndNow(), start: atStartNow() };
    }, { passive: true });

    document.addEventListener('touchend', function (e) {
      if (SEL.on) { edge = null; return; }
      var f = edge;
      edge = null;
      if (!f) return;
      var t = (e.changedTouches && e.changedTouches[0]);
      if (!t) return;
      var dx = t.clientX - f.x, dy = t.clientY - f.y;
      var main = Math.abs(dx) >= Math.abs(dy) ? dx : dy;
      if (Math.abs(main) < 44) return;
      var fwd = main * FWD_SIGN;
      var t1 = stamp();
      if (t1 - edgeStamp < 600) return;
      if (fwd > 0 && f.end) { edgeStamp = t1; switchTo(CUR + 1, 0); }
      else if (fwd < 0 && f.start) { edgeStamp = t1; switchTo(CUR - 1, 1); }
    }, { passive: true });
  }

  // ── 长按选取 ────────────────────────────────────────────────────────
  //
  // 为什么不用 WebView 的原生选取：
  // 1. 原生 ActionMode 只有复制／全选，加不进“查词”；
  // 2. 直排（vertical-rl）时原生手柄常落在相邻那一栏，看到的范围和实际选到的不是同一段；
  // 3. 分页模式把触控全部接管了，原生选取根本起不来。
  // 所以这里自己用 Range + 覆盖层画：JS 只回答“选到哪个词、矩形在哪”，
  // 菜单本身是 Kotlin 的 Compose 浮层（见 ReaderSelectionMenu）。
  var SEL_HOLD_MS = 420;
  var SEL_MOVE_TOLERANCE = 8;

  function selBox() {
    if (SEL.box && SEL.box.parentNode) return SEL.box;
    var box = document.createElement('div');
    box.id = '__sel';
    // 两个把手常驻在覆盖层里，只更新位置：重画底色时若把它们一起清掉，
    // 拖到一半元素消失，后续的 touchmove 就没有目标、手势直接断掉。
    var start = document.createElement('div');
    start.className = '__grip';
    start.setAttribute('data-edge', 'start');
    var end = document.createElement('div');
    end.className = '__grip';
    end.setAttribute('data-edge', 'end');
    box.appendChild(start);
    box.appendChild(end);
    document.body.appendChild(box);
    SEL.box = box;
    return box;
  }

  function selClear(notify) {
    if (selTimer) { clearTimeout(selTimer); selTimer = 0; }
    var had = SEL.on || (SEL.box && SEL.box.firstChild);
    SEL.on = false;
    SEL.range = null;
    SEL.text = '';
    selAnchor = null;
    selPress = null;
    selGrip = null;
    selFixed = null;
    selLast = { text: '', l: 0, t: 0, r: 0, b: 0 };
    if (SEL.box) {
      // 只清底色与端点，把手留着（下次 selPaint 直接搬位置）。
      var marks = SEL.box.querySelectorAll('.__h, .__e');
      for (var i = 0; i < marks.length; i++) {
        if (marks[i].parentNode) marks[i].parentNode.removeChild(marks[i]);
      }
      SEL.box.style.display = 'none';
    }
    if (notify && had && window.Android && Android.onSelection) {
      Android.onSelection('', 0, 0, 0, 0);
    }
  }

  /** 点击位置 → 文字节点里的插入点。只认文字节点：元素节点代表点在留白上。 */
  function caretRangeAt(x, y) {
    if (document.caretRangeFromPoint) {
      var range = document.caretRangeFromPoint(x, y);
      if (range && range.startContainer && range.startContainer.nodeType === 3) return range;
    }
    return null;
  }

  function isWordChar(c) {
    // 法文的 œ／æ 不在 Latin-1 区段；少了它们，"cœur" 会只选到 "c"。
    return /[A-Za-z0-9À-ÖØ-öø-ÿœŒæÆ'’\-]/.test(c);
  }

  function isHanChar(c) {
    return /[\u3400-\u9FFF\uF900-\uFAFF]/.test(c);
  }

  var SEGMENTER = null;

  /**
   * 用 WebView 内建的 ICU 词界找出 [at] 所属的词；没有 Segmenter 就回 null。
   *
   * Android WebView（Chrome 87+）都带 `Intl.Segmenter`，中文会切成真正的词
   * （“鼠标”“充电器”），不会像旧版那样一路扩到标点、一按就一整段。
   */
  function wordBoundsAt(text, at) {
    if (typeof Intl === 'undefined' || !Intl.Segmenter) return null;
    try {
      if (!SEGMENTER) SEGMENTER = new Intl.Segmenter(undefined, { granularity: 'word' });
      var it = SEGMENTER.segment(text)[Symbol.iterator]();
      for (var step = it.next(); !step.done; step = it.next()) {
        var seg = step.value;
        if (at >= seg.index && at < seg.index + seg.segment.length) {
          if (!seg.isWordLike) return null;
          return { start: seg.index, end: seg.index + seg.segment.length };
        }
      }
    } catch (e) { return null; }
    return null;
  }

  /**
   * 以 (x,y) 所在的字为中心，扩到一个“词”。
   *
   * 先问 `Intl.Segmenter`（ICU 词典）：中文、日文、韩文都会切成真正的词。
   * 没有 Segmenter 的旧 WebView 退回单字——**不要**再“扩到标点”，
   * 一段没有标点的长句会整段被圈走，就是用户抱怨的“长按一大段”。
   * 拉丁文字仍以空白／标点为界。
   */
  function wordRangeAt(x, y) {
    var caret = caretRangeAt(x, y);
    if (!caret) return null;
    var node = caret.startContainer;
    var text = node.data || '';
    if (!text) return null;
    var at = Math.min(caret.startOffset, text.length - 1);
    if (at < 0) return null;
    var range = document.createRange();
    var seg = wordBoundsAt(text, at);
    if (seg) {
      range.setStart(node, seg.start);
      range.setEnd(node, seg.end);
      return range;
    }
    var ch = text.charAt(at);
    var han = isHanChar(ch);
    var word = isWordChar(ch);
    if (han) {
      var hanEnd = at + 1;
      if (ch.charCodeAt(0) >= 0xD800 && ch.charCodeAt(0) <= 0xDBFF) {
        hanEnd = Math.min(at + 2, text.length);
      }
      range.setStart(node, at);
      range.setEnd(node, hanEnd);
      return range;
    }
    if (!word) {
      // 空白或标点：只选这一个字元（代理对要整组选，免得切出半个 emoji）。
      var end = at + 1;
      if (ch.charCodeAt(0) >= 0xD800 && ch.charCodeAt(0) <= 0xDBFF) {
        end = Math.min(at + 2, text.length);
      }
      range.setStart(node, at);
      range.setEnd(node, end);
      return range;
    }
    var start = at;
    while (start > 0 && isWordChar(text.charAt(start - 1))) start--;
    var endWord = at + 1;
    while (endWord < text.length && isWordChar(text.charAt(endWord))) endWord++;
    range.setStart(node, start);
    range.setEnd(node, endWord);
    return range;
  }

  /** 点是否落在矩形内（含 1px 容差：次像素换算会有零点几的误差）。 */
  function pointInRect(r, x, y) {
    return x >= r.left - 1 && x <= r.right + 1 && y >= r.top - 1 && y <= r.bottom + 1;
  }

  /**
   * 把相接的矩形并成一块：直排并同一栏、横排并同一行。
   *
   * `Range.getClientRects()` 会把跨段落、跨行、跨栏的选取拆成很多小矩形；
   * 每一个都画一个圆角矩形，画面就是一节一节的拼贴。先并掉相邻的，
   * 一栏／一行只剩一个底，圆角才只需要给整体的头尾。
   */
  function mergeSelectionRects(list, vertical) {
    var merged = [];
    for (var i = 0; i < list.length; i++) {
      var r = list[i];
      var target = null;
      for (var j = 0; j < merged.length; j++) {
        var m = merged[j];
        if (vertical) {
          if (Math.abs(m.left - r.left) < 1.5 && Math.abs(m.width - r.width) < 1.5 &&
              r.top <= m.bottom + 1 && r.bottom >= m.top - 1) { target = m; break; }
        } else {
          if (Math.abs(m.top - r.top) < 1.5 && Math.abs(m.height - r.height) < 1.5 &&
              r.left <= m.right + 1 && r.right >= m.left - 1) { target = m; break; }
        }
      }
      if (target) {
        target.left = Math.min(target.left, r.left);
        target.top = Math.min(target.top, r.top);
        target.right = Math.max(target.right, r.right);
        target.bottom = Math.max(target.bottom, r.bottom);
      } else {
        merged.push({ left: r.left, top: r.top, right: r.right, bottom: r.bottom });
      }
    }
    return merged;
  }

  /**
   * 把 Range 的每一段矩形画成底色，并在头尾各加一条实色端点。
   *
   * 直排的每一栏都很窄很高，端点要画成横条；横排则画成竖条。
   * 这是“看得出从哪里开始、到哪里结束”的关键——只有半透明底色，
   * 长按跨栏时根本分不清是选了一栏还是三栏。
   */
  function selPaint(range) {
    var box = selBox();
    // 只清底色与端点；把手是常驻元素，拖曳中不能被清掉。
    var old = box.querySelectorAll('.__h, .__e');
    for (var k = 0; k < old.length; k++) {
      if (old[k].parentNode) old[k].parentNode.removeChild(old[k]);
    }
    // 直排的栏宽由 fitVerticalPage() 校正成能整除版心的固定值（--rd-lh 会变成 px）。
    // getClientRects 回传的却是“字身”宽度：40px 的标题比栏宽还宽，照它画底色
    // 就会溢出到隔壁栏，看起来就是“选取错位”。选取要对齐的是栏，不是字身。
    var colW = 0;
    if (V) {
      var lhRaw = getComputedStyle(document.documentElement).getPropertyValue('--rd-lh');
      var parsedLh = parseFloat(lhRaw);
      if (parsedLh > 4) colW = parsedLh;
    }
    var rects = range.getClientRects();
    var list = [];
    var minL = 1e9, minT = 1e9, maxR = -1e9, maxB = -1e9;
    for (var i = 0; i < rects.length; i++) {
      var r = rects[i];
      if (r.width < 1 || r.height < 1) continue;
      // Range 选到整个 section 时会夹带一个整页大小的“区块盒”矩形；
      // 直排看宽度、横排看高度，超过半个视口就是它，画上去会整片染色。
      if (V ? (r.width > vw() * 0.5) : (r.height > vh() * 0.5)) continue;
      list.push(r);
      if (r.left < minL) minL = r.left;
      if (r.top < minT) minT = r.top;
      if (r.right > maxR) maxR = r.right;
      if (r.bottom > maxB) maxB = r.bottom;
    }
    if (!list.length) { selClear(false); return; }
    var first = list[0], last = list[list.length - 1];
    // 起点／终点用第一个与最后一个原始矩形的中心认，不能靠合并后的顺序：
    // 直排的栏是由右往左，排序方向与阅读顺序相反。
    var startX = (first.left + first.right) / 2;
    var startY = (first.top + first.bottom) / 2;
    var endX = (last.left + last.right) / 2;
    var endY = (last.top + last.bottom) / 2;
    // 先把**每一段字身**各自还原成一栏宽，再合并——顺序不能反。
    //
    // 旧版先合并、再按合并后的外框中心校正。只要那一次的合并跨到了隔壁栏
    // （字身重叠、或选取刚好跨栏），外框中心就落在两栏**之间**，
    // 校正出来的底色于是盖在栏与栏的缝上：真机截图量到高亮中心比字形中心
    // 偏了约半个栏宽，看起来就是“高亮不在同一行”。
    // 逐段校正的话，中心永远是那一段字身的中心，不会被别段污染；
    // 顺带的好处是同栏不同字级的几段校正后 left/width 相同，合并得更干净。
    if (V && colW > 4) {
      var half = colW / 2;
      for (var ri = 0; ri < list.length; ri++) {
        var mid0 = (list[ri].left + list[ri].right) / 2;
        list[ri] = {
          left: mid0 - half,
          right: mid0 + half,
          top: list[ri].top,
          bottom: list[ri].bottom
        };
      }
    }
    var merged = mergeSelectionRects(list, V);
    // 直排：栏宽就是行高。`--rd-lh` 拿不到 px 值时（fitVerticalPage 走 fallback、
    // 或书自己的 CSS 盖掉），旧版会直接跳过校正，于是 32px 的标题底色画成 36px 宽、
    // 两侧各溢出到隔壁栏——看起来就是“高亮不在同一行”。
    // 这里改用**文字矩形自己推**栏宽：相邻两栏的中心的差就是栏距，
    // 取中位数避开标题那种特别宽的一栏。推不出来才退回 --rd-lh。
    if (V) {
      var derived = 0;
      if (list.length > 2) {
        var mids = [];
        for (var mi = 0; mi < list.length; mi++) {
          mids.push((list[mi].left + list[mi].right) / 2);
        }
        mids.sort(function (a, b) { return a - b; });
        var gaps = [];
        var prevMid = mids[0];
        for (var gi = 1; gi < mids.length; gi++) {
          var gap = mids[gi] - prevMid;
          // 同一栏会有重复的中心（不同字级的文段），只收真正换栏的距离。
          if (gap > 4) { gaps.push(gap); prevMid = mids[gi]; }
        }
        if (gaps.length) {
          gaps.sort(function (a, b) { return a - b; });
          derived = gaps[Math.floor((gaps.length - 1) / 2)];
        }
      }
      // 两者都有且差很多，以实测为准：它反映的是实际排出来的栏，不是设定值。
      if (derived > 4 && (colW <= 4 || Math.abs(derived - colW) > colW * 0.25)) {
        colW = derived;
      }
    }
    box.style.display = 'block';
    var startRect = merged[0], endRect = merged[merged.length - 1];
    for (var j = 0; j < merged.length; j++) {
      var q = merged[j];
      var isStart = pointInRect(q, startX, startY);
      var isEnd = pointInRect(q, endX, endY);
      if (isStart) startRect = q;
      if (isEnd) endRect = q;
      var cls = '__h';
      if (isStart) cls += ' rd-start';
      if (isEnd) cls += ' rd-end';
      selRect(box, cls, q.left, q.top, q.right - q.left, q.bottom - q.top);
    }
    if (V) {
      selRect(box, '__e', startRect.left, startRect.top,
        startRect.right - startRect.left, 3);
      selRect(box, '__e', endRect.left, endRect.bottom - 3,
        endRect.right - endRect.left, 3);
    } else {
      selRect(box, '__e', startRect.left, startRect.top, 3,
        startRect.bottom - startRect.top);
      selRect(box, '__e', endRect.right - 3, endRect.top, 3,
        endRect.bottom - endRect.top);
    }
    // 把手触控区跟着端点走：44×44，中心压在端点横条上。
    var startGrip = box.querySelector('.__grip[data-edge="start"]');
    var endGrip = box.querySelector('.__grip[data-edge="end"]');
    var sx, sy, ex, ey;
    if (V) {
      sx = (startRect.left + startRect.right) / 2;
      sy = startRect.top;
      ex = (endRect.left + endRect.right) / 2;
      ey = endRect.bottom;
    } else {
      sx = startRect.left;
      sy = (startRect.top + startRect.bottom) / 2;
      ex = endRect.right;
      ey = (endRect.top + endRect.bottom) / 2;
    }
    if (startGrip) {
      startGrip.style.left = (sx - 22) + 'px';
      startGrip.style.top = (sy - 22) + 'px';
    }
    if (endGrip) {
      endGrip.style.left = (ex - 22) + 'px';
      endGrip.style.top = (ey - 22) + 'px';
    }
    SEL.range = range;
    SEL.text = String(range);
    // 只送前 4000 字：选取通常是一个词，但“全选”可能是整章。
    var text = SEL.text.length > 4000 ? SEL.text.substring(0, 4000) : SEL.text;
    selLast = { text: text, l: minL, t: minT, r: maxR, b: maxB };
  }

  /**
   * 告诉 Kotlin“选取定了”。
   *
   * 拖曳过程中刻意不回报：菜单一出现就会浮在手指附近，把后续的 touchmove
   * 从 WebView 抢走，选取反而拖不动。等放手再送一次最终范围。
   */
  function selNotify() {
    if (!SEL.on || !selLast.text) return;
    if (window.Android && Android.onSelection) {
      Android.onSelection(selLast.text, selLast.l, selLast.t, selLast.r, selLast.b);
    }
  }

  function selRect(box, cls, left, top, width, height) {
    var node = document.createElement('div');
    node.className = cls;
    node.style.left = left + 'px';
    node.style.top = top + 'px';
    node.style.width = Math.max(1, width) + 'px';
    node.style.height = Math.max(1, height) + 'px';
    box.appendChild(node);
  }

  /** 两次 Range 是否指向同一段文字；手指在同一行里移动时不必重建整个覆盖层。 */
  function sameRange(a, b) {
    return !!a && !!b &&
      a.startContainer === b.startContainer && a.startOffset === b.startOffset &&
      a.endContainer === b.endContainer && a.endOffset === b.endOffset;
  }

  /**
   * 以一个固定点与手指所在的词围出 Range。
   *
   * 拖“头”把手时固定点是选取的尾端，拖“尾”把手时是开头；
   * 两个方向都先试“固定点 → 词尾”，反向会塌成 0 长度，再改用“词首 → 固定点”。
   */
  function rangeBetween(word, fixed) {
    var forward = document.createRange();
    forward.setStart(fixed.node, fixed.offset);
    forward.setEnd(word.endContainer, word.endOffset);
    if (!forward.collapsed) return forward;
    var backward = document.createRange();
    backward.setStart(word.startContainer, word.startOffset);
    backward.setEnd(fixed.node, fixed.offset);
    return backward;
  }

  /** 从起点那个词延伸到手指现在所在的词；两端可能在同一个文字节点，也可能跨段落。 */
  function selExtend(x, y) {
    if (!selAnchor) return null;
    var word = wordRangeAt(x, y);
    if (!word) return SEL.range;
    var node = word.startContainer;
    var anchor = selAnchor;
    var forward = document.createRange();
    forward.setStart(anchor.node, anchor.start);
    forward.setEnd(node, word.endOffset);
    if (!forward.collapsed) return forward;
    var backward = document.createRange();
    backward.setStart(node, word.startOffset);
    backward.setEnd(anchor.node, anchor.end);
    return backward.collapsed ? forward : backward;
  }

  function selBegin() {
    selTimer = 0;
    if (!selPress) return;
    var range = wordRangeAt(selPress.x, selPress.y);
    if (!range) { selPress = null; return; }
    selAnchor = { node: range.startContainer, start: range.startOffset, end: range.endOffset };
    SEL.on = true;
    // 分页拖曳从这里退出，否则手指往旁边一挪就会翻页、选取范围也跟着跑掉。
    pan = null;
    // 触觉回馈交给 Kotlin（WebView 的 vibrate 需要 VIBRATE 权限，这个 App 没有）。
    if (window.Android && Android.onSelectionStart) Android.onSelectionStart();
    selPaint(range);
  }

  function selSelectAll() {
    if (!stage) return;
    var range = document.createRange();
    range.selectNodeContents(stage);
    selAnchor = null;
    SEL.on = true;
    pan = null;
    selPaint(range);
    selNotify();
  }

  document.addEventListener('touchstart', function (e) {
    if (!e.touches || e.touches.length !== 1) { selClear(true); return; }
    var touch = e.touches[0];
    // 按在把手上：固定另一端、拖这一端。不能走“点别处就取消”那条路，
    // 否则手一碰把手选取就先消失，根本拖不动。
    var grip = (e.target && e.target.closest) ? e.target.closest('.__grip') : null;
    if (grip && SEL.range) {
      if (selTimer) { clearTimeout(selTimer); selTimer = 0; }
      selPress = null;
      selAnchor = null;
      selGrip = grip.getAttribute('data-edge');
      var fixedRange = SEL.range;
      selFixed = selGrip === 'start'
        ? { node: fixedRange.endContainer, offset: fixedRange.endOffset }
        : { node: fixedRange.startContainer, offset: fixedRange.startOffset };
      SEL.on = true;
      pan = null;
      if (window.Android && Android.onSelectionStart) Android.onSelectionStart();
      if (e.cancelable) e.preventDefault();
      return;
    }
    selGrip = null;
    selFixed = null;
    var had = SEL.on;
    if (had) {
      // 点在别处＝取消选取；这一下不要顺便翻页。
      selClear(true);
      selConsumeClick = true;
    } else {
      selConsumeClick = false;
    }
    selPress = { x: touch.clientX, y: touch.clientY, x0: touch.clientX, y0: touch.clientY };
    selAnchor = null;
    if (selTimer) { clearTimeout(selTimer); selTimer = 0; }
    selTimer = setTimeout(selBegin, SEL_HOLD_MS);
  }, { capture: true, passive: true });

  document.addEventListener('touchmove', function (e) {
    var touch = e.touches && e.touches[0];
    if (!touch) return;
    if (selGrip) {
      // 拖把手：另一端固定，手指所在的词就是这一端。
      if (e.cancelable) e.preventDefault();
      if (!selFixed) return;
      var word = wordRangeAt(touch.clientX, touch.clientY);
      if (!word) return;
      var moved = rangeBetween(word, selFixed);
      if (moved && !sameRange(moved, SEL.range)) selPaint(moved);
      return;
    }
    if (!selPress) return;
    if (!SEL.on) {
      // 门槛内的小抖动不算移动；超过就当成翻页／卷动，长按计时器取消。
      if (Math.abs(touch.clientX - selPress.x0) > SEL_MOVE_TOLERANCE ||
          Math.abs(touch.clientY - selPress.y0) > SEL_MOVE_TOLERANCE) {
        if (selTimer) { clearTimeout(selTimer); selTimer = 0; }
        selPress = null;
      }
      return;
    }
    // 选取中：位移全部拿来延伸范围，页面不翻也不卷。
    if (e.cancelable) e.preventDefault();
    var range = selExtend(touch.clientX, touch.clientY);
    if (range && !sameRange(range, SEL.range)) selPaint(range);
  }, { capture: true, passive: false });

  document.addEventListener('touchend', function (e) {
    if (selTimer) { clearTimeout(selTimer); selTimer = 0; }
    if (selGrip) {
      // 拖把手放手：选取留着，把最终范围交给 Compose 重新定位菜单。
      selGrip = null;
      selFixed = null;
      selPress = null;
      if (e.cancelable) e.preventDefault();
      selConsumeClick = true;
      selNotify();
      return;
    }
    if (SEL.on) {
      // 放手后选取要留着（用户还要按菜单）；把这一下 click 吞掉。
      if (e.cancelable) e.preventDefault();
      selConsumeClick = true;
      // 拖曳期间不回报，放手才把最终范围送到 Compose，菜单这时才出现。
      selNotify();
    }
    selPress = null;
  }, { capture: true, passive: false });

  // 手势被系统取消（来电、切背景）：把手状态要归零，否则下一次触控会误判成拖把手。
  document.addEventListener('touchcancel', function () {
    if (selTimer) { clearTimeout(selTimer); selTimer = 0; }
    var had = SEL.on;
    selGrip = null;
    selFixed = null;
    selPress = null;
    if (had) selNotify();
  }, { capture: true, passive: true });

  // ── 点击 ────────────────────────────────────────────────────────────
  document.addEventListener('click', function (e) {
    // 刚结束一次选取：这一下只负责收掉选取，不翻页。
    if (selConsumeClick) { selConsumeClick = false; return; }
    if (SEL.on) { selClear(true); return; }
    // 刚拖过一次手指：那是翻页／卷动，不再当成点击。
    if (stamp() - lastDragAt < 400) return;
    var selection = window.getSelection ? String(window.getSelection()) : '';
    if (selection) return;
    var target = e.target;
    if (target && target.closest) {
      var link = target.closest('a[href]');
      if (link) {
        var href = link.getAttribute('href') || '';
        if (href && href.charAt(0) !== '#') return;   // 交給 ViewClient
      }
    }
    var ratio = e.clientX / vw();
    // 直排是“由右往左”，所以左边才是下一页／下一章；横排相反。
    if (V) ratio = 1 - ratio;

    if (PAGED) {
      if (ratio < 0.3) { if (!prev()) nudge(-1); return; }
      if (ratio > 0.7) { if (!next()) nudge(1); return; }
      if (window.Android && Android.onTap) Android.onTap('center');
      return;
    }
    // 卷动模式：平常点一下只叫出工具列；已经在章末／章首时，点前进区／
    // 后退区才当成换章——章末按钮拿掉之后，这就是点击入口。
    if (ratio > 0.7 && atEndNow()) { next(); return; }
    if (ratio < 0.3 && atStartNow()) { prev(); return; }
    if (window.Android && Android.onTap) Android.onTap('center');
  });

  // ── 上报 ────────────────────────────────────────────────────────────
  function report() {
    // 排版途中（#__stage 刚被清掉、位移刚归零）报出去的位置是假的。
    // 旧版就是在这里把“章首”写进进度，于是存档存到章首、下次打开也回章首。
    if (laying) return;
    var page = PAGED ? textPage() : 0;
    var total = PAGED ? N : 1;
    if (window.Android && Android.onProgress) Android.onProgress(page, total, frac());
    if (window.Android && Android.onLocation) Android.onLocation(CUR, frac());
  }

  function relayout(f) {
    stopGlide();
    // 字级／行距／留白一改，所有矩形都变了；留着旧选取只会让覆盖层停在错的位置。
    selClear(true);
    measure();
    if (!COVER) {
      if (PAGED) writePos(posOfPage(pageForFrac(f)));
      else writePos(clamp(f, 0, 1) * posMax());
    }
    report();
    reportGeometry();
  }

  // ── 对外界面（Kotlin 与验证脚本用）──────────────────────────────────
  window.__reader = {
    next: next,
    prev: prev,
    /** 跳到某个绝对章号；章不在 DOM 里时就地换内容。 */
    goChapter: function (abs, f) {
      var to = clamp(f || 0, 0, 1);
      if (abs === CUR) {
        if (!COVER) {
          if (PAGED) writePos(posOfPage(pageForFrac(to)));
          else writePos(to * posMax());
        }
        report();
        return true;
      }
      return switchTo(abs, to);
    },
    goTop: function () {
      if (!COVER) {
        if (PAGED) writePos(posOfPage(1));
        else writePos(0);
      }
      report();
    },
    goAnchor: goAnchor,
    /** 收掉长按选取；Kotlin 的浮动菜单按完就呼叫这个。 */
    clearSelection: function () { selClear(true); },
    /** 选取整章（含正文与标题，不含脚本与样式）。 */
    selectAll: selSelectAll,
    /** 目前选取的完整文字（不受 4000 字上限影响）；复制时走这条。 */
    selectionText: function () { return SEL.text; },
    setStyle: function (css) {
      var el = document.getElementById('__rdstyle');
      if (el) el.textContent = css;
      var keep = frac();
      // 换字级／行距会整份重排，等浏览器排完再量才准。
      requestAnimationFrame(function () { relayout(keep); });
    },
    repaginate: function () { relayout(frac()); },
    state: function () {
      return {
        chapter: CUR, count: COUNT,
        page: PAGED ? textPage() : 0,
        pages: N,
        raw: rawPage(),
        frac: frac(),
        pos: Math.round(readPos()),
        max: Math.round(posMax()),
        neg: NEG ? 1 : 0,
        vertical: V ? 1 : 0,
        paged: PAGED ? 1 : 0
      };
    }
  };

  window.addEventListener('resize', function () { relayout(frac()); });

  // 原生卷动没有结束事件；用 rAF 节流上报，一帧最多一次。
  var scrollTick = 0;
  if (!PAGED) {
    function onScroll() {
      if (scrollTick) return;
      scrollTick = requestAnimationFrame(function () { scrollTick = 0; report(); });
    }
    view.addEventListener('scroll', onScroll, { passive: true });
  }

  /** 诊断：排版结果一行打完，`adb logcat -s ReaderLayout` 就能核对。 */
  function reportGeometry() {
    if (!window.Android || !Android.onMetrics) return;
    var r = view.getBoundingClientRect();
    Android.onMetrics(JSON.stringify({
      ch: CUR, of: COUNT, n: N, page: rawPage(), step: Math.round(P),
      // 分页模式的自洽条件：可卷动距离必须刚好等于 (正文页数 + 2) × 步进 减一页，
      // 也就是“前后各一页幻影页”。对不上就代表版面多算或少算了一页。
      want: PAGED ? Math.round((N + 1) * P) : Math.round(posMax()),
      max: Math.round(posMax()),
      pos: Math.round(readPos()), neg: NEG ? 1 : 0,
      paged: PAGED ? 1 : 0, axisX: AXIS_X ? 1 : 0,
      winW: window.innerWidth, winH: window.innerHeight,
      viewW: Math.round(r.width), viewH: Math.round(r.height),
      stageW: Math.round(stage.getBoundingClientRect().width),
      layoutMs: Math.round(((window.performance && performance.now) ? performance.now() : 0) - T0)
    }));
  }

  function start() {
    measure();
    if (!COVER) {
      if (PAGED) writePos(posOfPage(pageForFrac(START)));
      else writePos(clamp(START, 0, 1) * posMax());
    }
    goAnchor(ANCHOR);
    if (document.fonts && document.fonts.ready) {
      document.fonts.ready.then(function () {
        var keep = frac();
        relayout(keep);
      }).catch(function () {});
    }
    report();
    reportGeometry();
    // 版面排完、浏览器把卷动位置放稳之后再多报两次，
    // 免得进度条停在“排版前的旧位置”。
    requestAnimationFrame(function () {
      requestAnimationFrame(function () { report(); });
    });
    setTimeout(function () { report(); }, 80);
    if (window.Android && window.Android.onReady) window.Android.onReady();
  }

  if (document.readyState === 'complete') start();
  else window.addEventListener('load', start);
})();
</script>
        """
            .trimIndent()
    }

    private fun escape(value: String): String =
        value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

    private val HEAD = Regex("""(?is)<head[^>]*>(.*?)</head>""")
    private val BODY = Regex("""(?is)<body[^>]*>(.*?)</body>""")
    private val BODY_TAG = Regex("""(?is)<body\b([^>]*)>""")
    private val LINK = Regex("""(?is)<link\b[^>]*>""")
    /** 文件级的标签：抽章节片段时要去掉，塞进 `<section>` 里没有意义。 */
    private val DOC_META =
        Regex("""(?is)<title\b[^>]*>.*?</title\s*>|<meta\b[^>]*>|<base\b[^>]*>""")
    private val STYLESHEET = Regex("""(?i)rel\s*=\s*["']?[^"'>]*stylesheet""")
    private val SCRIPT = Regex("""(?is)<script\b[^>]*>.*?</script\s*>|<script\b[^>]*/\s*>""")
    private val HANDLER = Regex("""(?i)\son[a-z]+\s*=\s*(?:"[^"]*"|'[^']*')""")
    private val STYLE_BLOCK = Regex("""(?is)<style\b[^>]*>(.*?)</style\s*>""")
    private val ATTR = Regex("""(?i)\b(src|href|poster|xlink:href)\s*=\s*("([^"]*)"|'([^']*)')""")
    private val IMG = Regex("""(?i)<img\b""")
    private val SVG_IMAGE = Regex("""(?i)<svg\b[^>]*>[\s\S]*?<image\b""")
    private val TEXT_ONLY = Regex("""(?is)<[^>]+>""")
}
