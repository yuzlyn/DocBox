package com.yuzlyn.mdeditor.data.book

/**
 * 把用户导入的字体接进阅读器的 CSS。
 *
 * 为什么要 `!important`：出版转档的书十之八九在 `body`、`p` 或 `font` 标签上 写死 font-family，不盖就等于没选。但 `pre`／`code`
 * 刻意不盖——程序码区块 用等宽字才对得齐，那是内容的一部分，不是“这本书的字体”。
 */
object ReaderFontCss {

    /** 覆盖用的 family 名称。用双底线开头，避免撞到书自己的字体名。 */
    private const val FAMILY = "__rd_custom_font"

    fun css(fileName: String): String {
        if (fileName.isBlank() || fileName == "system") return ""
        val url = ReaderPaths.ORIGIN + ReaderPaths.fontFile(fileName)
        return """
            @font-face {
              font-family: "$FAMILY";
              src: url("$url");
              font-display: block;
            }
            body, body p, body div, body span, body li, body td, body th,
            body h1, body h2, body h3, body h4, body h5, body h6,
            body blockquote, body dd, body dt, body section, body article, body font {
              font-family: "$FAMILY", serif !important;
            }
        """
            .trimIndent()
    }
}
