package com.yuzlyn.mdeditor.data.importer

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.select.NodeFilter
import org.jsoup.select.NodeFilter.FilterResult

/** jsoup 處理 HTML 結構與實體，轉換時沿用預覽引擎支援的 Markdown 語法。 */
object HtmlReader {
    private val language = Regex("""(?i)language-([\w+#.-]+)""")
    private val inline =
        mapOf(
            "strong" to "**",
            "b" to "**",
            "em" to "*",
            "i" to "*",
            "del" to "~~",
            "s" to "~~",
            "strike" to "~~",
            "mark" to "==",
            "sup" to "^",
            "sub" to "~",
            "code" to "`",
        )

    fun toMarkdown(html: String): String {
        val body = Jsoup.parse(html).body()
        body.select("script, style, noscript").remove()
        // A paragraph wrapping the first child belongs on the same line as its list marker.
        body.select("li > p:first-child").unwrap()
        val writer = MarkdownWriter()
        body.filter(writer)
        return writer.result()
    }

    private class MarkdownWriter : NodeFilter {
        private val output = StringBuilder()
        private val listCounters = ArrayDeque<Int>()
        private val starts = ArrayDeque<Int>()

        override fun head(node: Node, depth: Int): FilterResult {
            if (node is TextNode) output.append(node.wholeText)
            if (node !is Element) return FilterResult.CONTINUE
            val tag = node.normalName()
            when (tag) {
                "pre" -> {
                    val classes = node.selectFirst("[class*=language-]")?.className().orEmpty()
                    val lang = language.find(classes)?.groupValues?.get(1)?.lowercase().orEmpty()
                    output.append("\n\n```").appendLine(lang)
                    output.appendLine(node.wholeText().trim('\r', '\n')).append("```\n\n")
                    return FilterResult.SKIP_ENTIRELY
                }
                "table" -> {
                    appendTable(node)
                    return FilterResult.SKIP_ENTIRELY
                }
                "img" -> {
                    val src = node.attr("src").trim()
                    if (src.isNotEmpty() && !src.startsWith("data:", ignoreCase = true)) {
                        output.append("![${node.attr("alt").trim()}]($src)")
                    }
                }
                "br",
                "hr" -> output.append('\n')
                "li" -> {
                    val number = listCounters.lastOrNull() ?: 0
                    output.append('\n')
                    if (number == 0) output.append("- ")
                    else {
                        output.append("$number. ")
                        listCounters[listCounters.lastIndex] = number + 1
                    }
                }
                "ol",
                "ul" -> {
                    output.append("\n\n")
                    listCounters.addLast(if (tag == "ol") 1 else 0)
                }
                "h1",
                "h2",
                "h3",
                "h4",
                "h5",
                "h6" -> {
                    output.append("\n\n").append("#".repeat(tag.last().digitToInt())).append(' ')
                }
                "a",
                "blockquote" -> starts.addLast(output.length)
                in inline -> {
                    output.append(inline.getValue(tag))
                    starts.addLast(output.length)
                }
                else -> if (node.isBlock) output.append("\n\n")
            }
            return FilterResult.CONTINUE
        }

        override fun tail(node: Node, depth: Int): FilterResult {
            if (node !is Element) return FilterResult.CONTINUE
            val tag = node.normalName()
            when (tag) {
                "a" -> {
                    val label = popText().trim()
                    val href = node.attr("href").trim()
                    if (label.isEmpty() || href.isEmpty() || href.startsWith("javascript:", true)) {
                        output.append(label)
                    } else {
                        output.append("[$label]($href)")
                    }
                }
                "blockquote" -> {
                    val quote =
                        popText().lineSequence().map(String::trim).filter(String::isNotEmpty)
                    output.append("\n\n")
                    quote.forEach { output.append("> ").appendLine(it) }
                    output.append('\n')
                }
                in inline -> {
                    val text = popText().trim()
                    output.append(if (tag == "code") text.replace('`', 'ˋ') else text)
                    output.append(inline.getValue(tag))
                }
                "ol",
                "ul" -> {
                    listCounters.removeLast()
                    output.append("\n\n")
                }
                "li",
                "hr",
                "br" -> Unit
                else -> if (node.isBlock) output.append("\n\n")
            }
            return FilterResult.CONTINUE
        }

        private fun popText(): String {
            val start = starts.removeLast()
            return output.substring(start).also { output.setLength(start) }
        }

        private fun appendTable(table: Element) {
            val rows =
                table
                    .select("tr")
                    .map { row ->
                        row.children()
                            .filter { it.normalName() == "th" || it.normalName() == "td" }
                            .map { it.text().replace("|", "\\|") }
                    }
                    .filter { it.isNotEmpty() }
            val columns = rows.maxOfOrNull { it.size } ?: return
            output.append("\n\n")
            rows.forEachIndexed { index, cells ->
                output.append("| ")
                repeat(columns) { output.append(cells.getOrNull(it).orEmpty()).append(" | ") }
                output.append('\n')
                if (index == 0) output.append("| ").append("--- | ".repeat(columns)).append('\n')
            }
            output.append('\n')
        }

        fun result(): String =
            buildString {
                    var blank = false
                    for (line in output.lineSequence()) {
                        val text = line.replace('\u00A0', ' ')
                        if (text.isBlank() && blank) continue
                        blank = text.isBlank()
                        appendLine(
                            if (text.startsWith("    ") || text.startsWith('\t')) text.trimEnd()
                            else text.trim()
                        )
                    }
                }
                .trim()
    }
}
