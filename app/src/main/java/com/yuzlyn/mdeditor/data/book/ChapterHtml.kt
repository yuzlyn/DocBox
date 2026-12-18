package com.yuzlyn.mdeditor.data.book

import java.util.Locale

/**
 * 翻頁方式：整頁翻動，或連續滾動（可選滾動軸）。
 *
 * 滾動軸之所以要能選，是因為閱讀習慣差異很大：橫排的人多半想往下滑，
 * 直排的人習慣從右往左滑；也有人橫排時偏好左右滑（像看長卷）。
 * 所以不把「滾動方向」綁死在排版方向上，三種都給。
 */
enum class ReaderMode(val id: String) {
    /** 一屏一頁，點左右（直排是左右相反）翻頁。 */
    PAGED("paged"),

    /** 連續滾動，往下滑。 */
    SCROLL_VERTICAL("scroll-v"),

    /** 連續滾動，往左滑（直排就是從右往左）。 */
    SCROLL_HORIZONTAL("scroll-h");

    val isScroll: Boolean get() = this != PAGED

    /** 滾動軸是不是橫向。 */
    val scrollsHorizontally: Boolean get() = this == SCROLL_HORIZONTAL

    companion object {
        fun fromId(id: String?): ReaderMode = entries.firstOrNull { it.id == id }
            // 舊版只有 `scroll` 一個值，當時靠排版方向決定軸向；
            // 讀到舊值時由呼叫端用 [defaultFor] 換算，這裡只保證不炸。
            ?: PAGED

        /** 這個 id 認不認得（`scroll` 是舊版的單一滾動值）。 */
        fun isKnown(id: String?): Boolean =
            id == "scroll" || entries.any { it.id == id }

        /** 該排版方向下最順手的預設：直排橫滑、橫排下滾。 */
        fun defaultFor(vertical: Boolean): ReaderMode =
            if (vertical) SCROLL_HORIZONTAL else SCROLL_VERTICAL
    }
}

/**
 * 閱讀版面的外觀設定。
 *
 * 只描述「怎麼排」，不涉及 Compose 型別，所以這個檔案可以進純 JVM 單元測試。
 *
 * 排版數值參考 Apple HIG 與 Apple Books 的閱讀版面：
 * 正文行高 1.7（HIG 的 body 是 17pt/22pt ≈ 1.29，但中文長文獻要更鬆才不擠）、
 * 頁邊留白 20（HIG 建議 16–20pt）、標題不跨頁、段落至少留兩行。
 */
data class ReaderStyle(
    val background: Long,
    /** 正文顏色。 */
    val foreground: Long,
    val link: Long,
    /**
     * 字級百分比（100 = 書自己的大小）。
     *
     * 由 WebView 的 `textZoom` 套用，不寫進 CSS：`-webkit-text-size-adjust` 在
     * `width=device-width` 的頁面上會被 Chrome 忽略，而書裡的字級有 px 也有 em，
     * 只有 textZoom 能一次蓋住兩種。
     */
    val textScale: Int = 100,
    /** 直排（由上而下、由右而左）。 */
    val vertical: Boolean = false,
    /**
     * 中文引號改排直角引號（“” → 「」）。見 [CornerQuotes]。
     *
     * 這一項在**生成 HTML 時**就改掉，不是載入後才用腳本換：分頁是靠量測 DOM 算出來的，
     * 字形寬度一變就得重新分頁，先換好只量一次，頁碼才不會跳。
     */
    val cornerQuotes: Boolean = false,
    /** 頁邊留白，單位 px（等於 dp）。寫進 CSS，書頁才會整窗翻動而不是在框裡滑。 */
    val margin: Int = 20,
    val lineHeight: Float = 1.7f,
    val mode: ReaderMode = ReaderMode.PAGED,
    /**
     * 深底淺字。
     *
     * 只用來宣告 `color-scheme`：WebView 的捲軸、選取反白、書裡沒指定顏色的
     * 表單控件都會跟著這個值轉深，否則會在墨黑紙上留下一條亮白捲軸。
     */
    val dark: Boolean = false,
    /**
     * 自訂字型的 CSS（`@font-face` 加上覆蓋書本 font-family 的規則）；空字串＝不套。
     *
     * 由呼叫端組好再傳進來：這一層不該知道字型檔存在哪，也不該碰檔案系統。
     */
    val fontFamilyCss: String = ""
) {

    fun css(): String {
        val bg = hex(background)
        val fg = hex(foreground)
        val accent = hex(link)
        val writing = if (vertical) "vertical-rl" else "horizontal-tb"
        val edge = margin.coerceIn(8, 64)
        val lead = String.format(Locale.US, "%.2f", lineHeight.coerceIn(1.2f, 2.4f))
        // 選取底色從連結色派生：同一個主題裡只有一個彩色，選取不該再引入第二個色相。
        // 32% 與注釋編輯器一致：看得出範圍、又不會讓字糊掉；端點用實色，長按當下就知道頭尾在哪。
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
              /* 原生選取會被我們自己的長按選取取代：兩套手柄同時出現會互相打架，
                 而且系統工具列的「複製／全選」無法加入查詞。 */
              -webkit-user-select: none;
              user-select: none;
            }
            /* 書自己的 CSS 常把顏色寫死；閱讀主題要蓋得過，否則夜間模式會出現白底黑字。 */
            body, body p, body div, body span, body section, body article,
            body li, body td, body th, body blockquote, body dd, body dt,
            body h1, body h2, body h3, body h4, body h5, body h6, body pre {
              color: $fg !important;
              background-color: transparent !important;
            }
            /* 行距：書幾乎都把 line-height 寫死在 p / div 的 font 簡寫裡，不加 !important 蓋不掉。 */
            body p, body div, body li, body dd, body dt, body blockquote,
            body td, body th, body pre {
              line-height: var(--rd-lh) !important;
            }
            /* 字重：出版轉檔的 CSS 十之八九寫成 `font: normal normal 300 1.2em/1.7em …`，
               也就是 Light 300。細字重 + 小字號 + 長段落是 HIG 明列的易讀性災難
               （三項同時出現一個都不許有），手機上尤其糊成一團。
               正文提到 400，標題 600，粗體仍留 700；span 不動，避免把書用
               inline style 做的強調一起壓平。 */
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
            /* 標題：不能被切成兩半，也不能孤零零留在頁尾（HIG 的可讀性原則）。 */
            body h1, body h2, body h3, body h4, body h5, body h6 {
              line-height: 1.35 !important;
              break-inside: avoid;
              break-after: avoid;
              page-break-inside: avoid;
              page-break-after: avoid;
              -webkit-column-break-inside: avoid;
              -webkit-column-break-after: avoid;
            }
            /* 直排時整章的每一行都必須等高，欄寬才會一致、頁界才會落在欄線上；
               標題原本 1.35 的行高會讓那幾欄變窄，翻頁就會露出半個字。 */
            html.rd-vertical #__stage, html.rd-vertical #__stage * {
              line-height: var(--rd-lh) !important;
            }
            /* 直排是「重排」而不是「照原版式擺」：出版轉檔的書幾乎都在外層
               div / p 上掛著左右 padding（例如 `div.tt2 { padding: 0 2em }`），
               橫排時只是縮排、看不出問題，直排時卻會讓整塊往左縮、右邊空出一大條。
               這裡對**整棵子樹**歸零，每列都從留白線起排（text-indent 不受影響，
               段落首行縮進照舊）。
               注意選擇器不能包含 #__stage 自己——留白是它自己的定位值，
               加了 !important 會把腳本算出來的頁邊留白一起清掉。 */
            html.rd-vertical #__stage * {
              margin-left: 0 !important;
              margin-right: 0 !important;
              padding-left: 0 !important;
              padding-right: 0 !important;
            }
            /* 不設 orphans / widows：中文短段（詩詞的一句就是一段）很常見，
               要求「至少留兩行」會讓整句被推到下一頁，頁尾留一大塊空白反而更難看。 */
            body img, body svg, body video, body figure, body table {
              break-inside: avoid;
              page-break-inside: avoid;
              max-width: 100% !important;
            }
            body img, body svg, body video { height: auto; }
            /* 單張大圖（封面、插頁）不可以高過一頁，否則分頁會把它切掉。 */
            body img, body svg { max-height: calc(100vh - ${edge * 2}px); }
            body table { max-width: 100%; }
            body pre, body code { white-space: pre-wrap; word-break: break-word; }
            body a, body a * { color: $accent !important; }
            /* FB2 沒有自己的 CSS，這幾條讓它別看起來像原始 XML。 */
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
            /* 頁面窗口：它就是「一頁」的可視範圍。
               用 fixed 而不是 absolute：absolute 的包含塊是 body，書的 CSS 一旦給
               body 加了定位/尺寸，窗口就會跟著 body 走。
               這裡的 margin/padding 必須 !important 壓成 0——出版轉檔的書幾乎都用
               裸標籤選擇器（`div { margin: 1em }`），#__viewport 本身是個 div，
               被加上 16px 外距後 clientWidth 就從 360 變成 328：整個版心按 328 排版，
               右邊和底部各空出一條，看起來就是「正文沒居中、偏到右下」。 */
            #__viewport {
              position: fixed; top: 0; right: 0; bottom: 0; left: 0;
              margin: 0 !important; padding: 0 !important; border: 0 !important;
              overflow: hidden;
              /* 分頁模式下腳本會把它改成 overflow-x:auto（要合成器捲動才不掉幀），
                 捲軸不能因此冒出來——位移全由腳本控制，使用者不該看到也拖不動它。 */
              scrollbar-width: none;
            }
            #__viewport::-webkit-scrollbar { width: 0; height: 0; display: none; }
            /* 章節容器：一次只裝一章，所以它就是一頁長條。
               margin/padding 壓回 0（不加 !important，滾動模式要能用內聯樣式改）：
               書的 `div { margin: 1em }` 會連 #__stage 一起加框，整頁就往內縮一圈。 */
            #__stage {
              box-sizing: border-box;
              display: block;
              background: $bg;
              margin: 0;
              padding: 0;
            }
            /* 一章一個塊。橫排時腳本把它排成 flex（一頁接一頁往右），
               直排時靠 vertical-rl 的區塊流向自然從右往左排。 */
            #__stage > .__ch {
              display: block;
              margin: 0;
              padding: 0;
            }
            #__stage > .__ch > .__cols {
              margin: 0;
              padding: 0;
            }
            /* 分頁模式＝「一頁就是一個矩形」：書給段落／容器加的左右內外距全部歸零，
               版心左界恆為留白、右界恆為 vw−留白，才可能左右嚴格對稱。
               滾動模式保留書原本的縮排（那是「照原版式讀」的體驗）。 */
            html.rd:not(.rd-scroll) #__stage * {
              margin-left: 0 !important;
              margin-right: 0 !important;
              padding-left: 0 !important;
              padding-right: 0 !important;
            }
            /* 封面：一張圖鋪滿整頁，不要留白也不要分欄。 */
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
            /* 選取層：固定定位、完全不接收觸控，只是把 Range 的每一段矩形畫成底色。
               放在 fixed 圖層而不是包進正文，是因為直排的選取會跨欄、跨頁，
               一旦跟著捲動容器走，頁一翻就整片錯位。 */
            #__sel {
              position: fixed; top: 0; right: 0; bottom: 0; left: 0;
              margin: 0; padding: 0; border: 0;
              pointer-events: none;
              z-index: 2147483000;
              display: none;
              /* 覆蓋層永遠用橫排座標：直排書的 body 是 vertical-rl，
                 繼承下來會讓 left/top 的語意跟著轉，矩形就對不上字。 */
              writing-mode: horizontal-tb;
              direction: ltr;
            }
            /* 同一欄（直排）／同一行（橫排）只畫一個連續矩形；
               圓角只給整個選取的最前與最後，中間相接處保持直角。
               舊版每個 client rect 都收 3px 圓角，跨行或跨欄時就變成一節一節的拼貼。 */
            /* 一定要 !important：上面那條 `body div { background-color: transparent
               !important }` 是為了蓋掉書本自己的白底，卻也把覆蓋層的 div 一起清成
               透明——選取一直有畫，只是從來看不見。ID + class 的優先級高過 body div。 */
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
            /* 把手的觸控區：44×44、完全透明，蓋在端點橫條上。
               父層 #__sel 是 pointer-events:none，只有這顆子元素收回事件，
               所以拖把手時頁面不會翻頁，其餘區域照常點擊。 */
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
            /* 章末不放任何「下一章」按鈕：滑到盡頭再推一下就換章，頁面上不該多一塊東西。 */
        """.trimIndent()
    }

    val isDark: Boolean get() = luminance(background) < 0.45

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
 * 把**一章**的正文包成可以交給 WebView 的完整文件。
 *
 * ## 為什麼一次只裝一章
 *
 * 這是 Readest（它的渲染內核是 foliate-js 的 `paginator.js`）的骨架，
 * 也是「不卡」的唯一原因。
 *
 * 先前試過把整本書排進同一份文件（331 章、51 萬 px 寬的單一圖層），
 * 結果 WebView 的渲染行程直接卡死——真機日誌是
 * `Choreographer: Skipped 10599 frames!`（約 3 分鐘沒有回應）。
 * 而一章只有十來頁、幾千 px，排版與捲動都是毫秒級。
 *
 * 「整本書一路讀到底」不是靠把書塞進一個文件，而是靠腳本在章界**就地換內容**：
 * [fragment] 生成下一章的片段，替換 `#__stage` 的子樹。沒有 `loadData`、
 * 沒有白屏、也沒有重新解析書的樣式表。
 *
 * ## 三件事必須自己做
 *
 * 1. **剝掉腳本**。EPUB 允許書裡帶 JavaScript，那是別人的程式碼，在我們的
 *    WebView 裡跑等於把本機能力交出去；閱讀用不到，一律移除。
 * 2. **改寫資源路徑**。書裡的 `../Images/a.jpg`、`kindle:embed:0001` 全部換成
 *    閱讀器自己的 URL 空間，圖片與樣式才載得到。
 * 3. **注入排版與翻頁腳本**。書原本的 `<head>` 在前、閱讀器的樣式在後，
 *    同優先級時我們才蓋得過它。
 *
 * @param chapter 目前章節的絕對章號（0 基）。腳本回報位置、換章都用它。
 * @param chapterCount 全書章數；腳本靠它判斷「還有沒有下一章」。
 */
object ChapterHtml {

    private const val BLANK_IMAGE =
        "data:image/gif;base64,R0lGODlhAQABAAAAACH5BAEKAAEALAAAAAABAAEAAAICTAEAOw=="

    /** 生成閱讀器主文件；`#__stage` 裡先放好 [chapter] 這一章。 */
    fun build(
        book: Book,
        content: ChapterContent,
        style: ReaderStyle,
        chapter: Int = 0,
        chapterCount: Int = 1,
        initialAnchor: String? = null,
        initialFraction: Float = 0f
    ): String {
        val lang = book.metadata.language?.takeIf { it.isNotBlank() } ?: "zh"
        val cover = isCoverPage(content.html)
        return buildString {
            append("<!DOCTYPE html><html lang=\"").append(escape(lang)).append("\" class=\"rd")
            if (style.vertical) append(" rd-vertical")
            if (style.mode.isScroll) append(" rd-scroll")
            append("\"><head><meta charset=\"utf-8\">")
            append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no\">")
            // 告訴內核這一頁是深底：捲軸、選取、原生控件才會用深色版本。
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
                    hasCustomFont = style.fontFamilyCss.isNotBlank()
                )
            )
            append("</body></html>")
        }
    }

    /**
     * 只生成一章的內容片段，供頁內腳本換章時塞進 `#__stage`。
     *
     * 片段帶 `<link>`：換到用另一套樣式表的章時，腳本的 `adoptLinks()`
     * 會把它們搬進 `<head>`，所以換章之後的版式跟第一次打開時完全一樣。
     *
     * [cornerQuotes] 一定要跟主文件的 [ReaderStyle.cornerQuotes] 一致：
     * 換章是就地換 DOM，沒有第二次改寫的機會，這裡漏掉就會出現「前半本是「」、
     * 翻過章界又變回 “”」。
     */
    fun fragment(
        book: Book,
        content: ChapterContent,
        chapter: Int,
        cornerQuotes: Boolean = false
    ): String = sectionOf(book, content, chapter, cornerQuotes, withLinks = true)

    private fun sectionOf(
        book: Book,
        content: ChapterContent,
        chapter: Int,
        cornerQuotes: Boolean,
        withLinks: Boolean
    ): String {
        val raw = content.html
        val head = HEAD.find(raw)?.groupValues?.get(1).orEmpty()
        val body = BODY.find(raw)?.groupValues?.get(1)
            ?: if (HEAD.containsMatchIn(raw)) raw.substringAfter("</head>", "") else raw
        val cleanHead = rewriteStyleBlocks(
            book, content.basePath, rewriteUrls(book, content.basePath, stripScripts(head))
        )
        val cleanBody = rewriteStyleBlocks(
            book, content.basePath, rewriteUrls(book, content.basePath, stripScripts(body))
        )
        // 引號改寫放在最後：前面的路徑改寫與腳本剝除都按原樣比對，不該先看到「」。
        val quotedBody = if (cornerQuotes) CornerQuotes.apply(cleanBody) else cleanBody
        // `<link>` 一律由呼叫端決定放哪裡：主文件放 <head>，換章片段放最前面
        //（腳本會搬去 <head>）。留在這裡會重複載入同一份 CSS。
        // `<title>` / `<meta>` / `<base>` 是文件級的，塞進 body 沒有意義，一併清掉。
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
     * 這一章 `<head>` 裡的樣式表連結（已改寫成閱讀器的 URL 空間）。
     *
     * 每個 `<link>` 都打上 `data-ch-style`：它標明「這份樣式表是**這一章**帶來的」。
     * 換章時腳本靠這個記號把上一章的樣式表撤掉，見 `adoptLinks`。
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
     * 這一章是不是「只有一張圖」。
     *
     * 封面章節各家做法不同：有的 `img`、有的 `svg` 包 `<image>`；共通點是沒有正文。
     * 這種頁面要鋪滿整屏，不能按一般正文排版（否則就是上圖下白）。
     */
    fun isCoverPage(html: String): Boolean {
        val pictures = IMG.findAll(html).count() + SVG_IMAGE.findAll(html).count()
        if (pictures != 1) return false
        return TEXT_ONLY.replace(html, " ").replace("&nbsp;", " ").trim().length < 32
    }

    /** 腳本與事件屬性一律移除；`javascript:` 連結也一併中和。 */
    fun stripScripts(html: String): String {
        var result = SCRIPT.replace(html, "")
        result = HANDLER.replace(result, "")
        result = result.replace(Regex("""(?i)href\s*=\s*(["'])\s*javascript:[^"']*\1"""), "href=\"#\"")
        return result
    }

    /** 改寫所有 URL 屬性（`src` / `href` / `poster` / `xlink:href`）。 */
    private fun rewriteUrls(book: Book, basePath: String, html: String): String =
        ATTR.replace(html) { match ->
            val name = match.groupValues[1]
            val quoted = match.groupValues[2]
            val value = match.groupValues[3].ifEmpty { match.groupValues[4] }
            val quote = if (quoted.startsWith("\"")) "\"" else "'"
            val rewritten = resolveValue(book, basePath, value, name)
            if (rewritten == null) match.value else "$name=$quote$rewritten$quote"
        }

    /** `<style>` 區塊裡的 `url()` 也要改，否則書的裝飾圖全成了空白。 */
    private fun rewriteStyleBlocks(book: Book, basePath: String, html: String): String =
        STYLE_BLOCK.replace(html) { match ->
            val css = CssRewriter.rewrite(match.groupValues[1]) { book.resolveHref(basePath, it) }
            "<style>" + css + "</style>"
        }

    private fun resolveValue(book: Book, basePath: String, value: String, attrName: String): String? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()
        if (lower.startsWith("data:") || lower.startsWith("mailto:") || lower.startsWith("tel:")) return null
        if (lower.startsWith("javascript:")) {
            return if (attrName.equals("href", true)) "#" else null
        }
        // 外部網址留著，點下去由 ViewClient 攔下來交給瀏覽器。
        if (lower.startsWith("http://") || lower.startsWith("https://")) return null
        if (trimmed.startsWith("#")) return null

        val key = book.resolveHref(basePath, trimmed)
        val isImageLike = attrName.equals("src", true) ||
                attrName.equals("poster", true) ||
                attrName.equals("xlink:href", true)
        if (key == null) {
            // 解析不出來：圖片給 1×1 透明圖，連結指向本頁，免得整頁跳去不存在的路徑。
            return when {
                isImageLike -> BLANK_IMAGE
                attrName.equals("href", true) -> "#"
                else -> null
            }
        }
        val base = when {
            key.startsWith("chapter:") -> ReaderPaths.PREFIX + "chapter/" + key.removePrefix("chapter:")
            // EPUB 的章節就是 ZIP 裡的一般檔案，靠 book 自己回答「這個路徑是不是正文」。
            else -> book.chapterOfResource(key)?.let { ReaderPaths.PREFIX + "chapter/$it" }
                ?: ReaderPaths.absoluteResource(key)
        }
        val fragment = if (trimmed.contains('#')) trimmed.substringAfter('#').takeIf { it.isNotEmpty() } else null
        return if (fragment != null) "$base#$fragment" else base
    }

    private fun bodyClassOf(raw: String): String =
        BODY_TAG.find(raw)?.groupValues?.get(1)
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
        /** 由 [`ReaderStyle.fontFamilyCss`] 決定：有 `@font-face` 才需要等字型重排。 */
        hasCustomFont: Boolean
    ): String {
        val anchor = initialAnchor
            ?.let { "'" + it.replace("\\", "\\\\").replace("'", "\\'") + "'" }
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

  // ── 只有兩種位移模型 ────────────────────────────────────────────────
  //
  //   PAGED   一屏一頁：腳本算頁、跟手拖、放手吸附。
  //   SCROLL  連續：整章是一條長卷，位移全部交給瀏覽器原生捲動。
  //
  // 差別只在這裡。下面所有東西——頁號、進度、邊界、換章——都從
  // [readPos] 一個出口推出來，沒有任何「目前第幾頁」的變數可以跟實際
  // 位移對不上。舊版把 page 存成狀態，再用兩套公式互相換算，只要其中
  // 一次量測失敗（字型晚到、樣式表晚到、重排），狀態就永久跑掉，
  // 於是出現「章末再往前 → 回到本章開頭」這種繞圈。
  var PAGED = !SCROLL;

  // 直排一定是橫向捲動（vertical-rl 的區塊方向就是從右往左），
  // 「直排 + 上下滾」因此直接併到橫向，不留第三條程式路徑。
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

  // 長按選取。整套自己畫（見下面的 selection 區塊）：原生選取被 user-select:none 關掉，
  // 因為系統工具列無法加入「查詞」，而且直排時原生手柄會落在錯誤的一側。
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

  // ── 幾何 ────────────────────────────────────────────────────────────
  // 一律取自「頁面窗口」這個真實盒子，不用 window.innerWidth/innerHeight：
  // 那兩個值在縮放、insets、書的 CSS 動到 body 時都會歪。
  function readViewport() {
    var w = view.clientWidth, h = view.clientHeight;
    VW = w > 0 ? w : (window.innerWidth || 1);
    VH = h > 0 ? h : (window.innerHeight || 1);
  }
  function vw() { return VW || 1; }
  function vh() { return VH || 1; }
  /** 一頁的版心（扣除兩邊留白）。 */
  function pageW() { return Math.max(1, vw() - 2 * M); }
  function pageH() { return Math.max(1, vh() - 2 * M); }

  // ── 位移層：唯一出口 ────────────────────────────────────────────────
  // pos = 0 是「最開頭」，越大越往閱讀方向。直排的 scrollLeft 是負方向
  //（negative scroll type），橫排是正的——用 Math.abs 一次蓋掉兩種。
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

  // ── 頁號：從位移反推，不是狀態 ──────────────────────────────────────
  //
  // 幻影頁：正文前後各留一頁空白，頁號因此是 0 … N+1，正文是 1 … N。
  // 多了這兩頁，「拖到盡頭」就變成一件有位置的事——位移真的走得到 0 或
  // N+1，放手時看落在哪一頁就知道該不該換章，不必再靠「起手時是否在
  // 邊界」去猜（舊版就是猜的，猜錯就跳回章首）。foliate 的做法一模一樣：
  // 它的 element 寬度 = iframe 寬度 + 兩頁。
  function pageOf(p) { return Math.floor((p + P / 2) / P); }
  function posOfPage(k) { return k * P; }
  function rawPage() { return PAGED ? pageOf(readPos()) : 0; }
  /** 正文第 0 頁 = 版面上第 1 頁。 */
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
    // 分頁模式的翻頁動畫是「瞬移＋transform 補位」，換模式時如果留著
    // transform，整條長卷會一直偏著一頁。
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
    // 直排的行距會被校正成能整除版心，換章／換方向時要先還原。
    r.style.removeProperty('--rd-lh');
  }

  // 直排的「行」本身就是一欄。版心寬除不盡欄寬時，翻頁會切掉半個字；
  // 把行高（＝列寬）微調成能整除版心寬，每一頁的邊界就都落在欄線上。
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

  // 書裡常夾著空的 `<p></p>`（轉檔留下的換行佔位）。橫排時只佔一行、
  // 幾乎看不出來；直排時一個空段落就是**一整欄**的高度，會把第一欄白白
  // 吃掉，整章往左推一格——真機上就表現成「右邊空一大條」。
  function dropEmptyBlocks() {
    var list = stage.querySelectorAll('p, div');
    for (var i = 0; i < list.length; i++) {
      var el = list[i];
      if (el.classList && el.classList.contains('__cols')) continue;
      if (el.querySelector('img, svg, video, audio, iframe, table, hr, canvas')) continue;
      if (el.textContent.replace(/[\s\u00a0\u3000]/g, '') === '') el.style.display = 'none';
    }
  }

  // ── 分欄 ────────────────────────────────────────────────────────────
  //
  // 用 column-count 而不是 column-width：column-width 只是「期望值」，
  // 容器寬或視口寬只要有一點出入，WebView 就會自己算出別的欄寬（真機
  // 量到過 275 而不是 328），於是每頁平移一屏時版心偏右、右緣切掉半個字。
  // column-count 是強制均分：欄寬 = (容器寬 − (n−1)×gap)/n，而容器寬由
  // 我們自己算成 n×W + (n−1)×gap，欄寬就精確等於 W，一像素不差。

  /** 橫排：一頁一欄，回傳這一章幾頁。 */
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
      // 章寬要扣掉最後一個欄距，否則長條末端會多出 2×留白，
      // 最後一頁的版心就往左偏（幻影頁的距離也會跟著算錯）。
      ss.width = inner + 'px';
      if (cols.scrollWidth <= inner + 2) break;
      n++;
    }
    return n;
  }

  /** 直排：不分欄——vertical-rl 的每一「行」本來就是一欄，寬度由內容決定。 */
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
    // 分頁容器必須是**真的可捲動**的盒子（overflowX:auto），不能用 overflow:hidden：
    // hidden 的盒子在 Chrome 裡不算可捲動區域，不建立合成滾動層，於是每次寫
    // scrollLeft 都退化成「主執行緒重繪」。橫排一頁是 CSS 多欄切出來的碎片，
    // 主執行緒畫不動，240ms 的翻頁動畫就中間掉幀；直排一頁是普通文字流，畫得動，
    // 所以只有橫排看起來卡。改成 auto 之後位移由合成器直接改，新露出的 tile
    // 交給光柵執行緒補，動畫不再跟「畫得完畫不完」綁在一起。
    // 使用者拖不動它：`touch-action: none` 已經把觸控全部接管給腳本，捲軸另外藏掉。
    view.style.overflowX = 'auto';
    view.style.overflowY = 'hidden';
    view.style.overscrollBehavior = 'none';

    stage.style.boxSizing = 'content-box';
    // `will-change: transform` 只在**分頁模式**常駐。
    //
    // 它讓整個書頁區塊成為一個合成層，翻頁時只改 transform、不重繪——
    // 對分頁（一次翻一頁、有滑動動畫）是好處。
    //
    // 但滾動模式（直排橫向滾動）下這一條是有害的：`stage` 的寬度是
    // `max-content`，實測一本書的一章是 **200360px**（626 頁 × 320px）。
    // 把 20 萬像素寬的內容整天掛成常駐合成層，GPU 必須為它分配並維持
    // 一塊巨大的紋理，而滾動模式的位移本來就由原生捲動處理、
    // 不需要合成層來搬 transform。
    //
    // 這正是「打開一本書要兩秒多」的主因：頁內腳本 73ms 就跑完排版，
    // `onReady` 卻到 2400ms 才到——差額全花在首帧把這 20 萬像素光柵化上。
    // 分頁模式改成常駐，滾動模式留空。
    stage.style.willChange = PAGED ? 'transform' : '';
    // 左右各多留一頁：這就是幻影頁。留白必須是 padding——塊級的
    // margin 不計入可捲動區域，滾到盡頭時會被吞掉。
    stage.style.padding = M + 'px ' + (M + P) + 'px';
    stage.style.height = pageH() + 'px';
    stage.style.width = 'max-content';

    if (V) {
      // vertical-rl 的區塊流向本身就是從右往左，block 依序排過去就是閱讀順序。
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
    // **離開分頁模式時必須把 `will-change` 清掉。**
    //
    // 它在 `layoutPaged` 裡被設成 `transform`，而兩種模式是可以互換的
    // （換翻頁方式就換一次）。殘留的 `will-change` 會讓 `stage` 繼續被
    // 當成常駐合成層——滾動模式下 `stage` 寬 `max-content`，
    // 實測一本書的章是 20 萬像素寬，把這麼寬的內容整天掛成合成層，
    // 首帧光柵化就是那多出來的一兩秒。
    stage.style.willChange = '';
    // 讓瀏覽器知道這塊只影響自己的版面：不因為外部尺寸微變就整棵重算。
    // 橫向長卷（20 萬像素）尤其需要——沒有它，任何一次 `resize`
    // 都會把整章重新光柵化一遍。
    stage.style.contain = AXIS_X ? 'layout style' : 'layout style paint';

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
      // 縱向：書原本的縮排保留，看起來像「照原版式讀」。
      //
      // box-sizing 必須是 border-box：外層統一把它設成 content-box（橫向
      // 捲動要靠 max-content + padding 拼長卷），到了縱向就變成
      // `width:100% + padding:M` ＝ 比視口寬 2M，右邊那一條直接被視口裁掉。
      // 真機上就表現成「左邊有留白、右邊切掉半個字」——看起來像沒居中。
      stage.style.boxSizing = 'border-box';
      stage.style.width = '100%';
      stage.style.height = 'auto';
      stage.style.display = 'block';
      N = 1;
      P = 1;
    }
  }

  // 版面排好之後才有溢出，此刻才量得到 scrollLeft 的正負方向。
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
    // 手勢歸屬：翻頁由腳本接管，必須告訴瀏覽器「不要搶」——否則它會先在
    // 合成執行緒原生滾一下、再被我們的 preventDefault 拉回來，那個「先動
    // 一下又彈回」就是黏滯。原生捲動模式則相反，要還給瀏覽器。
    view.style.touchAction = PAGED ? 'none' : (AXIS_X ? 'pan-x' : 'pan-y');
    laying = false;
  }

  // ── 平滑位移 ────────────────────────────────────────────────────────
  //
  // 兩種做法，看模式。差別不是風格問題，是「誰在推這一幀」：
  //
  // **捲動模式**：自己逐幀寫 scrollTop/scrollLeft（`glideScroll`）。
  //
  // **分頁模式**：位移交給合成執行緒（`slideTo`）。做法是
  //   ① 先把捲動位置「瞬間」移到目標頁——DOM 沒有變，瀏覽器只要光柵化
  //      新露出的那一頁；
  //   ② 再把整條長卷往反方向平移一個位移量，用 CSS transition 收回 0。
  // 動畫期間改的是合成層的 transform，主執行緒一幀都不用插手，就算它被
  // 別的事佔住，動畫也照樣逐幀播完。舊版每一幀都在主執行緒寫 scrollLeft，
  // 那一幀只要沒趕上 16.7ms 的預算，畫面就頓一下——手機上就是「翻頁有點卡」。
  //
  // 為什麼不用 `scroll-behavior: smooth` 或 `scrollTo({behavior:'smooth'})`：
  // 桌機實測把主執行緒塞住 250ms，捲動位置一格都沒動——它一樣是主執行緒
  // 動畫，換了等於沒換。
  function stopGlide() {
    if (glideRaf) { cancelAnimationFrame(glideRaf); glideRaf = 0; }
    if (glideTimer) { clearTimeout(glideTimer); glideTimer = 0; }
    if (nudgeTimer) { clearTimeout(nudgeTimer); nudgeTimer = 0; }
    stopSlide();
  }

  /** 收掉分頁的合成層動畫，把長卷恢復成「沒有位移」。 */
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
    // 保險：頁面切到後台時 rAF 會被暫停，動畫就永遠停在半路。
    glideTimer = setTimeout(finish, ms + 80);
  }

  function slideTo(target, ms) {
    stopGlide();
    target = clamp(target, 0, posMax());
    var from = readPos();
    var delta = target - from;
    if (document.hidden || Math.abs(delta) < 1) { writePos(target); report(); return; }
    ms = ms || 220;
    // 瞬間到位。這一刻畫面上看到的是「目標頁」，所以下一步要把它推回去。
    writePos(target);
    // 內容因這次捲動在畫面上的位移：橫排往左（−delta），直排 negative
    // scroll 往右（+delta）。要補回翻頁前的位置，所以取反。
    stage.style.transition = 'none';
    stage.style.transform = 'translate3d(' + ((NEG ? -1 : 1) * delta) + 'px,0,0)';
    // 讀一次版面，讓上面這組「補位」先結算；否則它和下面的終點會被合併成
    // 一次樣式變更，動畫根本不會跑。
    void stage.offsetWidth;
    stage.style.transition = 'transform ' + ms + 'ms cubic-bezier(.22,.61,.36,1)';
    stage.style.transform = 'translate3d(0,0,0)';
    // 位置回報排在動畫「已經交出去」之後：它會走一趟 JNI 再叫 Compose 重組，
    // 擺在啟動動畫之前，等於自己先吃掉第一幀的預算。
    report();
    // 收尾：清除 inline 位移。不重報位置——滑動期間位移早就寫定了，
    // 再報一次只是多一趟 JNI ＋ 一次重組，正好落在動畫結束那一幀上。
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
   * 已經在盡頭還要往前：回彈一下，給「這裡沒有下一頁」一個確認感。
   *
   * 這裡刻意用逐幀寫捲動位置的那條路：回彈只有 140px、130ms，而且它本來
   * 就要「先離開頁界再彈回來」，用合成層要兩段 transform 接力，反而更容易
   * 在中途被打斷而露餡。
   */
  function nudge(dir) {
    var base = posOfPage(clamp(rawPage(), 1, N));
    glideScroll(base + dir * Math.min(140, P * 0.3), 130);
    nudgeTimer = setTimeout(function () { glideScroll(base, 170); }, 160);
  }

  // ── 換章：就地換內容，不重新載入文件 ────────────────────────────────
  //
  // 這是「整本書一路讀到底」的真正做法，也是 foliate 的骨架（它每章一個
  // iframe 且只保留當前那一個）：DOM 裡永遠只有一章、幾千 px，到邊界時把
  // 下一章的片段換進來。沒有 loadData、沒有白屏、沒有重解析樣式表。
  /**
   * 把這一章帶來的樣式表搬進 <head>，並撤掉上一章留下的。
   *
   * 為什麼要撤：書裡不同章可以用完全不同的樣式表。這本《唐宋詞鑑賞辭典》的封面
   * 章用 `fixed.css`，裡面寫著 `html, body { font-size: 0 }`（固定版面的常見寫法，
   * 只放一張圖、不要文字）。舊版只往 <head> 加、從不刪，於是翻到正文時那條
   * `font-size: 0` 還在——整份文件每一個字都排成 0×0：頁數照算、翻頁照走，
   * 但每一頁都是空白。
   *
   * 做法是**按 href 做差集**：兩章共用同一份樣式表時（絕大多數的書）什麼都不動，
   * 所以不會因為換章而閃一下；只有真的換了樣式表才增刪。
   *
   * 回傳 `{ added, changed }`：`added` 是這次新增的 <link>（呼叫端等它們載入完成
   * 要再量一次版面），`changed` 表示這次換章動到了樣式表，無論增或刪都得重量。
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

    // 先補這一章缺的：<head> 裡已經有同一個 href 就直接沿用。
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

    // 再撤上一章留下的：只動「章節帶來的」，不動文件自己的。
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
   * 切到第 abs 章，並定位到章內比例 f（0 = 章首，1 = 章末）。
   *
   * 回傳 false 代表「這次換不了」——沒有這一章、片段拿不到、章號對不上。
   * 呼叫端拿到 false 必須**原地不動**。舊版沒有這個約定，換章失敗時
   * page 已經先被歸零，畫面就退回本章開頭。
   */
  // ── 換章入場 ────────────────────────────────────────────────────────
  //
  // 換章是「同一本書裡往前走／往回走」，不是跳到另一個地方。給它一個方向，
  // 讀者才知道自己剛剛跨過了一條線——不然章與章之間只是一次閃爍。
  //
  // 用 CSS transition 而不是 Web Animations：這裡要的是「一定收得回來」。
  // transition 的終點寫在 inline style 上，動畫沒跑（後台、無頭、舊內核）
  // 就是直接套終點，位置永遠是對的；WAAPI 的 keyframes 沒開播時，
  // 元素反而會停在起始關鍵格（偏了 0.14 頁、還半透明）。
  //
  // 曲線取 M3 的 emphasized decelerate（cubic-bezier(0.05, 0.7, 0.1, 1)）：
  // 起步快、尾巴長，像被吸進定位。位移與透明度分開算——位移帶方向感，
  // 透明度只做單純的減速（M3 的 effects 曲線不 overshoot）；兩者擠在同一條
  // 曲線會顯得拖泥帶水。時長是本專案的設計決定，不是 M3 規定值。
  function animateEnter(el, dir) {
    if (!el || !el.style) return;
    // 系統設了「減少動態」就不演：這種整體位移對暈動症不友善。
    try {
      var mq = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)');
      if (mq && mq.matches) return;
    } catch (e) { /* 沒有 matchMedia 的 WebView：照常演 */ }
    var span = AXIS_X ? vw() : vh();
    var step = span * 0.14 * (dir >= 0 ? 1 : -1);
    // 新內容從「還沒讀到的那一側」進來：
    //   直排（往左讀）→ 從左緣；橫排 → 從右緣；上下捲動 → 從下緣。
    // 版面前後各有一頁幻影頁，往任何一側偏都不會露出內容以外的東西。
    var dx = AXIS_X ? (V ? -step : step) : 0;
    var dy = AXIS_X ? 0 : step;
    el.style.transition = 'none';
    el.style.transform = 'translate3d(' + dx + 'px,' + dy + 'px,0)';
    el.style.opacity = '0.5';
    // 讀一次版面，把上面這組初值算進樣式，否則下一步會被合併成「沒變化」。
    void el.offsetWidth;
    el.style.transition = 'transform 340ms cubic-bezier(0.05, 0.7, 0.1, 1),' +
                          'opacity 220ms cubic-bezier(0.2, 0, 0, 1)';
    el.style.transform = 'translate3d(0,0,0)';
    el.style.opacity = '1';
    // 收尾把 inline 樣式清乾淨：留著會讓這一大塊內容永遠是一個合成層。
    // finish() 是保險——transition 進行到一半時把 inline 樣式拿掉，執行中的
    // transition 仍會壓著計算值（畫面就停在半透明）；先請它直接跳到終點。
    setTimeout(function () {
      if (!el.style) return;
      try {
        if (el.getAnimations) {
          var list = el.getAnimations();
          for (var i = 0; i < list.length; i++) list[i].finish();
        }
      } catch (e) { /* 舊內核：交給下面清 inline */ }
      el.style.transition = '';
      el.style.transform = '';
      el.style.opacity = '';
    }, 420);
  }

  function switchTo(abs, f) {
    if (abs < 0 || abs >= COUNT) return false;
    if (abs === CUR) return false;              // 同一章：只重新定位，不重建 DOM
    if (!window.Android || !Android.chapterFragment) return false;

    // 換章後舊的 Range 指向已經被移除的節點，留著只會讓覆蓋層停在錯的位置。
    selClear(true);
    var html = '';
    try { html = Android.chapterFragment(abs) || ''; } catch (e) { html = ''; }
    if (!html) return false;

    var box = document.createElement('div');
    box.innerHTML = html;
    var newSec = box.querySelector('section.__ch');
    if (!newSec) return false;
    // 片段自己帶著章號。對不上就是拿錯了——與其排錯版，不如不動。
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
    // 封面只對「只有一張圖的那一章」有意義；離開之後就是正文了。
    if (COUNT > 1) {
      COVER = false;
      if (document.body.classList) document.body.classList.remove('rd-cover');
    }

    measure();
    if (COVER) { report(); return true; }
    if (PAGED) writePos(posOfPage(pageForFrac(clamp(f, 0, 1))));
    else writePos(clamp(f, 0, 1) * posMax());
    // 定位完成才演：動畫只負責「從哪一側進來」，不負責位置。
    animateEnter(newSec, abs > from ? 1 : -1);
    report();
    reportGeometry();

    // 這一章換了樣式表（增或刪）時，上面那次量測不算數：新增的 CSS 是非同步
    // 載入的，被撤掉的舊 CSS 也要等下一次版面才算真的失效（這本書的封面樣式表
    // 就是 `html{font-size:0}`——撤掉之後正文字才長得出來）。兩種情況都要重量。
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

  // ── 翻頁 ────────────────────────────────────────────────────────────
  //
  // 只有一個出口：往前就在版面上往前走一格，走到正文最後一頁的下一格
  // （幻影頁）就是換章。換不了就回彈，位置不動。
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
    // rect 是視口座標；補回目前的位移，就是它在長條上的位置。
    var at = V ? readPos() + (vw() - M) - r.right : readPos() + r.left - M;
    writePos(posOfPage(clamp(pageOf(at), 1, N)));
    report();
  }

  // ── 手勢 ────────────────────────────────────────────────────────────
  //
  // 翻頁模式只有**一組**監聽：touchmove 直接寫 scrollLeft。
  // 寫 scrollLeft 只改捲動偏移，不觸發樣式重算、不必重新提交合成層；
  // 換成 transform 推一整條超寬圖層，每幀都要重切 tile，就是黏滯的來源。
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
        // 明顯是縱向就放手，別跟長按選字／圖片拖曳搶手勢。
        // 留 0.9 的餘裕：拇指划弧線時縱向分量常常跟橫向差不多，
        // 從前用嚴格的大於，這種手勢會被直接丟掉——也是「滑不動」的來源。
        if (Math.abs(dx) < Math.abs(dy) * 0.9) { pan = null; return; }
        pan.on = true;
      }
      if (e.cancelable) e.preventDefault();
      var t1 = stamp(), dt = t1 - pan.lt;
      if (dt > 0) { pan.v = (t.clientX - pan.lx) / dt; pan.lx = t.clientX; pan.lt = t1; }
      // 手指往右＝內容往右走：直排露出左邊（下一頁），橫排露出左邊（上一頁）。
      writePos(pan.from + (V ? dx : -dx));
    }, { passive: false });

    document.addEventListener('touchend', function () {
      var p = pan;
      pan = null;
      if (!p || !p.on) return;
      lastDragAt = stamp();
      // 放手時只做一件事：決定要停在哪一頁。
      //
      // 判斷的基準是「這次拖了幾頁」，不是「離最近的頁界多遠」。後者會出錯：
      // 拖了 0.62 頁時 pageOf 已經先四捨五入到下一頁，再拿殘差去判方向，
      // 就成了「拖越多反而彈回」。
      //
      // 每頁的門檻是 0.28 頁，甩得夠快（>0.25px/ms，約 250px/s）也翻。舊版只認「幾乎已經
      // 對齊頁界（不到 0.18 頁）又甩得夠快」，於是拖三分之一頁再放手會原路
      // 彈回——讀者眼裡就是「滑不動，只能點」。一頁在手機上約 350px，
      // 三分之頁也才一百出頭，那正是大部分人一甩的距離。
      //
      // 不做「速度 × 頁數」的慣性：一甩三四頁，讀者猜不到會停在哪，
      // 那是另一種手感亂。
      var raw = (readPos() - p.from) / P;     // 拖了幾頁，正數＝往閱讀方向
      // 速度取兩把：最後一格的瞬時速度（甩出去那一下）和整段手勢的平均速度。
      // 只看瞬時的話，手指在放手前微微減速就判不出「這是甩」；只看平均的話，
      // 拖到一半停住想一想再放手，也會被當成甩。
      var vel = V ? p.v : -p.v;               // 換算成「往閱讀方向為正」
      if (!isFinite(vel)) vel = 0;
      var dur = Math.max(1, stamp() - p.t0);
      var avg = raw * P / dur;
      if (!isFinite(avg)) avg = 0;
      var whole = raw < 0 ? Math.ceil(raw) : Math.floor(raw);
      var frac = raw - whole;
      var fast = Math.abs(vel) >= 0.25 || Math.abs(avg) >= 0.25;
      // 方向一律看淨位移。拖出去又拖回來（raw≈0）不算翻頁——那裡沒有方向，
      // 從前用 `raw >= 0 ? 1 : -1` 會讓這種手勢預設往前跳一頁。
      // 甩的門檻另外要求至少走了 5% 頁寬，免得指尖一點抖動就翻頁。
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

  // 原生捲動模式：拖動、慣性、邊界回彈全由瀏覽器負責，這裡一個
  // touchmove 都不註冊——只要頁面上有 non-passive 的 touchmove，瀏覽器
  // 就不敢立刻開始滾動（要等 JS 跑完才決定），那 100ms 就是另一種黏滯。
  // 只補一個章界手勢：起手時就已經在盡頭、又繼續往閱讀方向推。
  //
  // 「往閱讀方向」不是固定往左：直排橫滑是手指往右（內容跟著手指走，
  // 露出左邊＝後面的頁），橫排橫滑是往左，上下滾是往上。舊版寫死
  // `main < 0`，於是直排滑到章末往左拖只會後退、往右拖才換章，
  // 讀者看到的就是「方向亂跳」。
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

  // ── 長按選取 ────────────────────────────────────────────────────────
  //
  // 為什麼不用 WebView 的原生選取：
  // 1. 原生 ActionMode 只有複製／全選，加不進「查詞」；
  // 2. 直排（vertical-rl）時原生手柄常落在相鄰那一欄，看到的範圍和實際選到的不是同一段；
  // 3. 分頁模式把觸控全部接管了，原生選取根本起不來。
  // 所以這裡自己用 Range + 覆蓋層畫：JS 只回答「選到哪個詞、矩形在哪」，
  // 選單本身是 Kotlin 的 Compose 浮層（見 ReaderSelectionMenu）。
  var SEL_HOLD_MS = 420;
  var SEL_MOVE_TOLERANCE = 8;

  function selBox() {
    if (SEL.box && SEL.box.parentNode) return SEL.box;
    var box = document.createElement('div');
    box.id = '__sel';
    // 兩個把手常駐在覆蓋層裡，只更新位置：重畫底色時若把它們一起清掉，
    // 拖到一半元素消失，後續的 touchmove 就沒有目標、手勢直接斷掉。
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
      // 只清底色與端點，把手留著（下次 selPaint 直接搬位置）。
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

  /** 點擊位置 → 文字節點裡的插入點。只認文字節點：元素節點代表點在留白上。 */
  function caretRangeAt(x, y) {
    if (document.caretRangeFromPoint) {
      var range = document.caretRangeFromPoint(x, y);
      if (range && range.startContainer && range.startContainer.nodeType === 3) return range;
    }
    return null;
  }

  function isWordChar(c) {
    // 法文的 œ／æ 不在 Latin-1 區段；少了它們，"cœur" 會只選到 "c"。
    return /[A-Za-z0-9À-ÖØ-öø-ÿœŒæÆ'’\-]/.test(c);
  }

  function isHanChar(c) {
    return /[\u3400-\u9FFF\uF900-\uFAFF]/.test(c);
  }

  var SEGMENTER = null;

  /**
   * 用 WebView 內建的 ICU 詞界找出 [at] 所屬的詞；沒有 Segmenter 就回 null。
   *
   * Android WebView（Chrome 87+）都帶 `Intl.Segmenter`，中文會切成真正的詞
   * （「滑鼠」「充電器」），不會像舊版那樣一路擴到標點、一按就一整段。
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
   * 以 (x,y) 所在的字為中心，擴到一個「詞」。
   *
   * 先問 `Intl.Segmenter`（ICU 詞典）：中文、日文、韓文都會切成真正的詞。
   * 沒有 Segmenter 的舊 WebView 退回單字——**不要**再「擴到標點」，
   * 一段沒有標點的長句會整段被圈走，就是使用者抱怨的「長按一大段」。
   * 拉丁文字仍以空白／標點為界。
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
      // 空白或標點：只選這一個字元（代理對要整組選，免得切出半個 emoji）。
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

  /** 點是否落在矩形內（含 1px 容差：次像素換算會有零點幾的誤差）。 */
  function pointInRect(r, x, y) {
    return x >= r.left - 1 && x <= r.right + 1 && y >= r.top - 1 && y <= r.bottom + 1;
  }

  /**
   * 把相接的矩形併成一塊：直排併同一欄、橫排併同一行。
   *
   * `Range.getClientRects()` 會把跨段落、跨行、跨欄的選取拆成很多小矩形；
   * 每一個都畫一個圓角矩形，畫面就是一節一節的拼貼。先併掉相鄰的，
   * 一欄／一行只剩一個底，圓角才只需要給整體的頭尾。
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
   * 把 Range 的每一段矩形畫成底色，並在頭尾各加一條實色端點。
   *
   * 直排的每一欄都很窄很高，端點要畫成橫條；橫排則畫成豎條。
   * 這是「看得出從哪裡開始、到哪裡結束」的關鍵——只有半透明底色，
   * 長按跨欄時根本分不清是選了一欄還是三欄。
   */
  function selPaint(range) {
    var box = selBox();
    // 只清底色與端點；把手是常駐元素，拖曳中不能被清掉。
    var old = box.querySelectorAll('.__h, .__e');
    for (var k = 0; k < old.length; k++) {
      if (old[k].parentNode) old[k].parentNode.removeChild(old[k]);
    }
    // 直排的欄寬由 fitVerticalPage() 校正成能整除版心的固定值（--rd-lh 會變成 px）。
    // getClientRects 回傳的卻是「字身」寬度：40px 的標題比欄寬還寬，照它畫底色
    // 就會溢出到隔壁欄，看起來就是「選取錯位」。選取要對齊的是欄，不是字身。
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
      // Range 選到整個 section 時會夾帶一個整頁大小的「區塊盒」矩形；
      // 直排看寬度、橫排看高度，超過半個視口就是它，畫上去會整片染色。
      if (V ? (r.width > vw() * 0.5) : (r.height > vh() * 0.5)) continue;
      list.push(r);
      if (r.left < minL) minL = r.left;
      if (r.top < minT) minT = r.top;
      if (r.right > maxR) maxR = r.right;
      if (r.bottom > maxB) maxB = r.bottom;
    }
    if (!list.length) { selClear(false); return; }
    var first = list[0], last = list[list.length - 1];
    // 起點／終點用第一個與最後一個原始矩形的中心認，不能靠合併後的順序：
    // 直排的欄是由右往左，排序方向與閱讀順序相反。
    var startX = (first.left + first.right) / 2;
    var startY = (first.top + first.bottom) / 2;
    var endX = (last.left + last.right) / 2;
    var endY = (last.top + last.bottom) / 2;
    // 先把**每一段字身**各自還原成一欄寬，再合併——順序不能反。
    //
    // 舊版先合併、再按合併後的外框中心校正。只要那一次的合併跨到了隔壁欄
    // （字身重疊、或選取剛好跨欄），外框中心就落在兩欄**之間**，
    // 校正出來的底色於是蓋在欄與欄的縫上：真機截圖量到高亮中心比字形中心
    // 偏了約半個欄寬，看起來就是「高亮不在同一行」。
    // 逐段校正的話，中心永遠是那一段字身的中心，不會被別段污染；
    // 順帶的好處是同欄不同字級的幾段校正後 left/width 相同，合併得更乾淨。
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
    // 直排：欄寬就是行高。`--rd-lh` 拿不到 px 值時（fitVerticalPage 走 fallback、
    // 或書自己的 CSS 蓋掉），舊版會直接跳過校正，於是 32px 的標題底色畫成 36px 寬、
    // 兩側各溢出到隔壁欄——看起來就是「高亮不在同一行」。
    // 這裡改用**文字矩形自己推**欄寬：相鄰兩欄的中心的差就是欄距，
    // 取中位數避開標題那種特別寬的一欄。推不出來才退回 --rd-lh。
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
          // 同一欄會有重複的中心（不同字級的文段），只收真正換欄的距離。
          if (gap > 4) { gaps.push(gap); prevMid = mids[gi]; }
        }
        if (gaps.length) {
          gaps.sort(function (a, b) { return a - b; });
          derived = gaps[Math.floor((gaps.length - 1) / 2)];
        }
      }
      // 兩者都有且差很多，以實測為準：它反映的是實際排出來的欄，不是設定值。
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
    // 把手觸控區跟著端點走：44×44，中心壓在端點橫條上。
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
    // 只送前 4000 字：選取通常是一個詞，但「全選」可能是整章。
    var text = SEL.text.length > 4000 ? SEL.text.substring(0, 4000) : SEL.text;
    selLast = { text: text, l: minL, t: minT, r: maxR, b: maxB };
  }

  /**
   * 告訴 Kotlin「選取定了」。
   *
   * 拖曳過程中刻意不回報：選單一出現就會浮在手指附近，把後續的 touchmove
   * 從 WebView 搶走，選取反而拖不動。等放手再送一次最終範圍。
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

  /** 兩次 Range 是否指向同一段文字；手指在同一行裡移動時不必重建整個覆蓋層。 */
  function sameRange(a, b) {
    return !!a && !!b &&
      a.startContainer === b.startContainer && a.startOffset === b.startOffset &&
      a.endContainer === b.endContainer && a.endOffset === b.endOffset;
  }

  /**
   * 以一個固定點與手指所在的詞圍出 Range。
   *
   * 拖「頭」把手時固定點是選取的尾端，拖「尾」把手時是開頭；
   * 兩個方向都先試「固定點 → 詞尾」，反向會塌成 0 長度，再改用「詞首 → 固定點」。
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

  /** 從起點那個詞延伸到手指現在所在的詞；兩端可能在同一個文字節點，也可能跨段落。 */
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
    // 分頁拖曳從這裡退出，否則手指往旁邊一挪就會翻頁、選取範圍也跟著跑掉。
    pan = null;
    // 觸覺回饋交給 Kotlin（WebView 的 vibrate 需要 VIBRATE 權限，這個 App 沒有）。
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
    // 按在把手上：固定另一端、拖這一端。不能走「點別處就取消」那條路，
    // 否則手一碰把手選取就先消失，根本拖不動。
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
      // 點在別處＝取消選取；這一下不要順便翻頁。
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
      // 拖把手：另一端固定，手指所在的詞就是這一端。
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
      // 門檻內的小抖動不算移動；超過就當成翻頁／捲動，長按計時器取消。
      if (Math.abs(touch.clientX - selPress.x0) > SEL_MOVE_TOLERANCE ||
          Math.abs(touch.clientY - selPress.y0) > SEL_MOVE_TOLERANCE) {
        if (selTimer) { clearTimeout(selTimer); selTimer = 0; }
        selPress = null;
      }
      return;
    }
    // 選取中：位移全部拿來延伸範圍，頁面不翻也不捲。
    if (e.cancelable) e.preventDefault();
    var range = selExtend(touch.clientX, touch.clientY);
    if (range && !sameRange(range, SEL.range)) selPaint(range);
  }, { capture: true, passive: false });

  document.addEventListener('touchend', function (e) {
    if (selTimer) { clearTimeout(selTimer); selTimer = 0; }
    if (selGrip) {
      // 拖把手放手：選取留著，把最終範圍交給 Compose 重新定位選單。
      selGrip = null;
      selFixed = null;
      selPress = null;
      if (e.cancelable) e.preventDefault();
      selConsumeClick = true;
      selNotify();
      return;
    }
    if (SEL.on) {
      // 放手後選取要留著（使用者還要按選單）；把這一下 click 吞掉。
      if (e.cancelable) e.preventDefault();
      selConsumeClick = true;
      // 拖曳期間不回報，放手才把最終範圍送到 Compose，選單這時才出現。
      selNotify();
    }
    selPress = null;
  }, { capture: true, passive: false });

  // 手勢被系統取消（來電、切背景）：把手狀態要歸零，否則下一次觸控會誤判成拖把手。
  document.addEventListener('touchcancel', function () {
    if (selTimer) { clearTimeout(selTimer); selTimer = 0; }
    var had = SEL.on;
    selGrip = null;
    selFixed = null;
    selPress = null;
    if (had) selNotify();
  }, { capture: true, passive: true });

  // ── 點擊 ────────────────────────────────────────────────────────────
  document.addEventListener('click', function (e) {
    // 剛結束一次選取：這一下只負責收掉選取，不翻頁。
    if (selConsumeClick) { selConsumeClick = false; return; }
    if (SEL.on) { selClear(true); return; }
    // 剛拖過一次手指：那是翻頁／捲動，不再當成點擊。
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
    // 直排是「由右往左」，所以左邊才是下一頁／下一章；橫排相反。
    if (V) ratio = 1 - ratio;

    if (PAGED) {
      if (ratio < 0.3) { if (!prev()) nudge(-1); return; }
      if (ratio > 0.7) { if (!next()) nudge(1); return; }
      if (window.Android && Android.onTap) Android.onTap('center');
      return;
    }
    // 捲動模式：平常點一下只叫出工具列；已經在章末／章首時，點前進區／
    // 後退區才當成換章——章末按鈕拿掉之後，這就是點擊入口。
    if (ratio > 0.7 && atEndNow()) { next(); return; }
    if (ratio < 0.3 && atStartNow()) { prev(); return; }
    if (window.Android && Android.onTap) Android.onTap('center');
  });

  // ── 上報 ────────────────────────────────────────────────────────────
  var hasLayout = false;
  function viewportReady() {
    return view.clientWidth > 2 * M + 1 && view.clientHeight > 2 * M + 1;
  }
  function report() {
    // 排版途中（#__stage 剛被清掉、位移剛歸零）報出去的位置是假的。
    // 舊版就是在這裡把「章首」寫進進度，於是存檔存到章首、下次打開也回章首。
    if (laying || !hasLayout) return;
    var page = PAGED ? textPage() : 0;
    var total = PAGED ? N : 1;
    if (window.Android && Android.onProgress) Android.onProgress(page, total, frac());
    if (window.Android && Android.onLocation) Android.onLocation(CUR, frac());
  }

  function relayout(f) {
    if (!hasLayout || !viewportReady()) return;
    stopGlide();
    // 字級／行距／留白一改，所有矩形都變了；留著舊選取只會讓覆蓋層停在錯的位置。
    selClear(true);
    measure();
    if (!COVER) {
      if (PAGED) writePos(posOfPage(pageForFrac(f)));
      else writePos(clamp(f, 0, 1) * posMax());
    }
    report();
    reportGeometry();
  }

  // ── 對外介面（Kotlin 與驗證腳本用）──────────────────────────────────
  window.__reader = {
    next: next,
    prev: prev,
    /** 跳到某個絕對章號；章不在 DOM 裡時就地換內容。 */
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
    /** 收掉長按選取；Kotlin 的浮動選單按完就呼叫這個。 */
    clearSelection: function () { selClear(true); },
    /** 選取整章（含正文與標題，不含腳本與樣式）。 */
    selectAll: selSelectAll,
    /** 目前選取的完整文字（不受 4000 字上限影響）；複製時走這條。 */
    selectionText: function () { return SEL.text; },
    setStyle: function (css) {
      var el = document.getElementById('__rdstyle');
      if (el) el.textContent = css;
      var keep = frac();
      // 換字級／行距會整份重排，等瀏覽器排完再量才準。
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

  // 原生捲動沒有結束事件；用 rAF 節流上報，一幀最多一次。
  var scrollTick = 0;
  if (!PAGED) {
    function onScroll() {
      if (scrollTick) return;
      scrollTick = requestAnimationFrame(function () { scrollTick = 0; report(); });
    }
    view.addEventListener('scroll', onScroll, { passive: true });
  }

  /** 診斷：排版結果一行打完，`adb logcat -s ReaderLayout` 就能核對。 */
  function reportGeometry() {
    if (!window.Android || !Android.onMetrics) return;
    var r = view.getBoundingClientRect();
    Android.onMetrics(JSON.stringify({
      ch: CUR, of: COUNT, n: N, page: rawPage(), step: Math.round(P),
      // 分頁模式的自洽條件：可捲動距離必須剛好等於 (正文頁數 + 2) × 步進 減一頁，
      // 也就是「前後各一頁幻影頁」。對不上就代表版面多算或少算了一頁。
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
    if (!viewportReady()) {
      requestAnimationFrame(start);
      return;
    }
    // 首次定位前必須和換章時一樣量測。靜態視窗不保證會有 resize 事件。
    measure();
    hasLayout = true;
    if (!COVER) {
      if (PAGED) writePos(posOfPage(pageForFrac(START)));
      else writePos(clamp(START, 0, 1) * posMax());
    }
    goAnchor(ANCHOR);
    report();
    reportGeometry();
    // 版面排完、瀏覽器把捲動位置放穩之後再多報兩次，
    // 免得進度條停在「排版前的舊位置」。
    requestAnimationFrame(function () {
      requestAnimationFrame(function () { report(); });
    });
    setTimeout(function () { report(); }, 80);
    // ── 字型就緒後的那次重排 ──────────────────────────────────────────
    //
    // **只有載入自訂字型（`@font-face`）時才需要它。**
    //
    // 沒有自訂字型時，正文用的是系統字或 WebView 內建字族——這些在第一帧
    // 就已經可用，`fonts.ready` 幾乎立刻兌現，卻仍會讓整章 `measure()` 再跑一次
    // （全章方塊重新量測、重新分頁，幾十到上百毫秒）。打開書的那段白屏
    // 主要就是這一次多餘的重排。
    //
    // 有自訂字型時必須重排：字型到得比第一帧晚，字寬一變整章頁數就變了，
    // 不重排會出現「字型換了但分頁還是舊的」。
    // 有沒有自訂字型由 Kotlin 直接告知，不在頁內掃 `cssRules`。
    //
    // 原本是逐個 styleSheet 逐條規則掃 `CSSFontFaceRule`（type === 5）。
    // 這本書的每一章都內聯了整份樣式表（實測 HTML 15.4 萬字符），
    // 而 chapter 的 CSS 又帶幾百條規則——掃一遍要把所有規則物件化，
    // 在主執行緒上很貴，而且這件事的答案在組 HTML 時就已經知道了。
    var hasCustomFont = $hasCustomFont;
    if (hasCustomFont && document.fonts && document.fonts.ready) {
      document.fonts.ready.then(function () {
        relayout(frac());
        if (window.Android && Android.onReady) Android.onReady();
      }).catch(function () {
        if (window.Android && Android.onReady) Android.onReady();
      });
    } else if (window.Android && Android.onReady) {
      // 沒有自訂字型：第一帧就是最終版面，直接收掉載入中。
      window.Android.onReady();
    }
  }

  // **用 `DOMContentLoaded`，不要用 `load`。**
  //
  // `load` 要等「所有子資源」都載完才觸發——書裡的圖片、每一章的
  // 外部樣式表（`headLinks` 產生的 `<link rel=stylesheet>`）全都在它的
  // 等待清單上。實測（`adb logcat -s ReaderLayout` 的 `kind:"timing"`）：
  // 一章 6.2 萬字，`loadMs` 要 1000ms，而我們自己真正的排版
  // `measureMs` 只有 44ms —— 那 1 秒不是在排版，是在等資源。
  //
  // 排版只需要 DOM 就緒（`DOMContentLoaded`），不需要圖片；
  // 圖片晚到會由瀏覽器自己觸發重排，畫面自然補上，使用者感覺是
  // 「字先出來、圖隨後填上」，比「整章等到全部資源就緒才顯示」快得多。
  //
  // 樣式表例外：CSS 會影響行高與斷行，必須先到位再排。
  // `document.styleSheets` 的 `cssRules` 在第一帧前已可讀，
  // 這裡等 `readyState` 至少 interactive 即可。
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', start);
  } else {
    start();
  }
})();
</script>
        """.trimIndent()
    }

    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private val HEAD = Regex("""(?is)<head[^>]*>(.*?)</head>""")
    private val BODY = Regex("""(?is)<body[^>]*>(.*?)</body>""")
    private val BODY_TAG = Regex("""(?is)<body\b([^>]*)>""")
    private val LINK = Regex("""(?is)<link\b[^>]*>""")
    /** 文件級的標籤：抽章節片段時要去掉，塞進 `<section>` 裡沒有意義。 */
    private val DOC_META = Regex("""(?is)<title\b[^>]*>.*?</title\s*>|<meta\b[^>]*>|<base\b[^>]*>""")
    private val STYLESHEET = Regex("""(?i)rel\s*=\s*["']?[^"'>]*stylesheet""")
    private val SCRIPT = Regex("""(?is)<script\b[^>]*>.*?</script\s*>|<script\b[^>]*/\s*>""")
    private val HANDLER = Regex("""(?i)\son[a-z]+\s*=\s*(?:"[^"]*"|'[^']*')""")
    private val STYLE_BLOCK = Regex("""(?is)<style\b[^>]*>(.*?)</style\s*>""")
    private val ATTR = Regex(
        """(?i)\b(src|href|poster|xlink:href)\s*=\s*("([^"]*)"|'([^']*)')"""
    )
    private val IMG = Regex("""(?i)<img\b""")
    private val SVG_IMAGE = Regex("""(?i)<svg\b[^>]*>[\s\S]*?<image\b""")
    private val TEXT_ONLY = Regex("""(?is)<[^>]+>""")
}
