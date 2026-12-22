package com.yuzlyn.mdeditor.data.export

/** 导出格式。MIME 与副档名放在一起，分享与“储存副本”共用同一份定义。 */
enum class NoteExportFormat(val label: String, val extension: String, val mimeType: String) {
    MARKDOWN("Markdown", "md", "text/markdown"),
    TEXT("純文字", "txt", "text/plain"),
    WORD(
        "Word 文件",
        "docx",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    ),
    PDF("PDF 文件", "pdf", "application/pdf"),
    IMAGE("圖片", "png", "image/png"),
}

/** 列级规则：一定要用“水平空白”而不是 `\s`。 `\s*` 会把上一行结尾的换行也吃掉，清单项目一多就会少一个空行。 */
private val HeadingLine = Regex("""^[ \t]{0,3}#{1,6}[ \t]+""")
private val QuoteLine = Regex("""^[ \t]{0,3}>[ \t]?""")
private val ListItem = Regex("""^[ \t]*[-*+][ \t]+""")
private val TableSeparator = Regex("""^[ \t]*\|?[ \t:|-]+\|[ \t:|-]*$""")
private val HorizontalRule = Regex("""^([-*_][ \t]*){3,}$""")

private val ImageSyntax = Regex("""!\[([^\]]*)]\([^)]*\)""")
private val LinkSyntax = Regex("""\[([^\]]*)]\([^)]*\)""")
private val InlineCode = Regex("""`([^`]*)`""")
private val BoldStar = Regex("""\*\*(.+?)\*\*""")
private val BoldUnderscore = Regex("""__(.+?)__""")
private val Strike = Regex("""~~(.+?)~~""")
private val Highlight = Regex("""==(.+?)==""")
private val ItalicStar = Regex("""(?<![\w*])\*(?!\s)([^*\n]+?)(?<!\s)\*(?![\w*])""")
private val ItalicUnderscore = Regex("""(?<![\w_])_(?!\s)([^_\n]+?)(?<!\s)_(?![\w_])""")

/**
 * 把 Markdown 清成纯文字。
 *
 * 逐行处理，不是整篇套 regex：行级规则（标题、清单、表格分隔列）一旦用 多行 regex，很容易把换行一起吃进去，清单或表格就会少一行空白。 Word／PDF／图片都不吃 Markdown
 * 记号，直接印出 `**粗体**` 会很丑。
 */
internal fun markdownToPlainText(markdown: String): String {
    val cleaned =
        markdown
            .lineSequence()
            .mapNotNull { raw ->
                val line = raw.trimEnd()
                when {
                    line.trimStart().startsWith("```") -> null
                    TableSeparator.matches(line) -> null
                    HorizontalRule.matches(line.trim()) -> null
                    else -> {
                        var text =
                            line
                                .replace(HeadingLine, "")
                                .replace(QuoteLine, "")
                                .replace(ListItem, "・")
                        text = ImageSyntax.replace(text, "$1")
                        text = LinkSyntax.replace(text, "$1")
                        text = InlineCode.replace(text, "$1")
                        text = BoldStar.replace(text, "$1")
                        text = BoldUnderscore.replace(text, "$1")
                        text = Strike.replace(text, "$1")
                        text = Highlight.replace(text, "$1")
                        text = ItalicStar.replace(text, "$1")
                        text = ItalicUnderscore.replace(text, "$1")
                        text
                    }
                }
            }
            .joinToString("\n")

    // 收掉替换后留下的多余空白行（最多保留一个空行）。
    return cleaned.replace(Regex("""\n{3,}"""), "\n\n").trim()
}

/** 档名：去掉各平台不接受的字元，并限制长度，避免 SAF 直接拒收。 */
internal fun sanitizeFileName(raw: String, fallback: String = "note"): String {
    val cleaned = raw.replace(Regex("""[\\/:*?"<>|\n\r\t]"""), "_").trim().trim('.').take(40)
    return cleaned.ifBlank { fallback }
}
