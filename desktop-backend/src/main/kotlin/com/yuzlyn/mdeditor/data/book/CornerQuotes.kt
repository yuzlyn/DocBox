package com.yuzlyn.mdeditor.data.book

/**
 * 弯引号 “” 改排成直角引号“”。
 *
 * 中文排版的引号传统上是“”与‘’；弯引号是西文标点，夹在汉字里会留出半形空白、 行首行尾也对不齐。这里只改**显示**这一步：书档一个字节都不动，
 * 关掉设定就回到原样，导出、复制、搜寻也都不受影响。
 *
 * 三条必须守住的边界：
 * 1. **只碰文字**。`alt="说“”"` 这种属性值、`<style>` 里的 `content: ""`、 注解、脚本都不是正文，改了会让替代文字、锚点或样式跑掉。所以这里用一个
 *    最小标签扫描器，而不是直接对整份 HTML 做字符串替换。
 * 2. **只碰中文**。判断以**整章**为单位：这一章里有汉字（或日文假名）才动手， 纯西文书整章原样放过。不逐节点判断，是因为中文书里引用英文原句很常见，
 *    逐节点会出现“同一段前一个引号换了、后一个没换”的半吊子结果。
 * 3. **实体也算**。EPUB 很常见 `&ldquo;` / `&#8220;` 这种写法，与字面引号一视同仁。
 */
internal object CornerQuotes {

    private const val CURLY_OPEN = '\u201C'
    private const val CURLY_CLOSE = '\u201D'
    private const val CORNER_OPEN = '「'
    private const val CORNER_CLOSE = '」'

    /** 两个成对的引号实体，含十进制与十六进制写法。 */
    private val QUOTE_ENTITY =
        Regex("""&(ldquo|rdquo|#8220|#8221|#x201c|#x201d);""", RegexOption.IGNORE_CASE)

    /**
     * 转换 [html] 里的正文引号；标签、属性、`<style>` / `<script>` 区块原样保留。
     *
     * 没有任何可转的字元、或整章没有一个东亚文字（西文书）时，直接回传原字符串。
     */
    fun apply(html: String): String {
        if (!needsRewrite(html) || !hasEastAsian(html)) return html
        val out = StringBuilder(html.length + 16)
        var index = 0
        while (index < html.length) {
            val tagStart = html.indexOf('<', index)
            if (tagStart < 0) {
                appendText(out, html, index, html.length)
                break
            }
            if (tagStart > index) appendText(out, html, index, tagStart)
            index =
                when {
                    html.startsWith("<!--", tagStart) -> {
                        val end = html.indexOf("-->", tagStart)
                        val stop = if (end < 0) html.length else end + 3
                        out.append(html, tagStart, stop)
                        stop
                    }
                    else -> copyTag(out, html, tagStart)
                }
        }
        return out.toString()
    }

    private fun needsRewrite(html: String): Boolean =
        html.indexOf(CURLY_OPEN) >= 0 ||
            html.indexOf(CURLY_CLOSE) >= 0 ||
            html.contains("&ldquo", ignoreCase = true) ||
            html.contains("&rdquo", ignoreCase = true) ||
            html.contains("&#8220", ignoreCase = true) ||
            html.contains("&#8221", ignoreCase = true) ||
            html.contains("&#x201c", ignoreCase = true) ||
            html.contains("&#x201d", ignoreCase = true)

    /**
     * 复制一个标签（属性值里的 `>` 不算结束），回传下一个要处理的位置。
     *
     * `<style>` / `<script>` 是原始文字元素，内容不是正文，整段跳过。
     */
    private fun copyTag(out: StringBuilder, html: String, start: Int): Int {
        var index = start + 1
        var quote = '\u0000'
        while (index < html.length) {
            val ch = html[index]
            if (quote != '\u0000') {
                if (ch == quote) quote = '\u0000'
            } else if (ch == '"' || ch == '\'') {
                quote = ch
            } else if (ch == '>') {
                index++
                break
            }
            index++
        }
        out.append(html, start, index)
        if (index >= html.length) return index
        val name = tagName(html, start, index)
        if (name != "style" && name != "script") return index
        val close = html.indexOf("</$name", index, ignoreCase = true)
        if (close < 0) return index
        out.append(html, index, close)
        return close
    }

    private fun tagName(html: String, start: Int, end: Int): String {
        var index = start + 1
        if (index < end && html[index] == '/') index++
        val from = index
        while (index < end) {
            val ch = html[index]
            if (ch == '>' || ch == '/' || ch.isWhitespace()) break
            index++
        }
        return html.substring(from, index).lowercase()
    }

    /** 一个文本节点：只换引号本身，其余字元原样写回。 */
    private fun appendText(out: StringBuilder, html: String, start: Int, end: Int) {
        val raw = html.substring(start, end)
        val converted = raw.replace(CURLY_OPEN, CORNER_OPEN).replace(CURLY_CLOSE, CORNER_CLOSE)
        if (!QUOTE_ENTITY.containsMatchIn(converted)) {
            out.append(converted)
            return
        }
        out.append(
            QUOTE_ENTITY.replace(converted) { match ->
                val name = match.groupValues[1].lowercase()
                if (name == "ldquo" || name == "#8220" || name == "#x201c") {
                    CORNER_OPEN.toString()
                } else {
                    CORNER_CLOSE.toString()
                }
            }
        )
    }

    /**
     * 这段内容有汉字或日文假名吗。
     *
     * 假名也算：日文的标准引号本来就是“”，换过去只会更对，不会更错。
     */
    private fun hasEastAsian(text: String): Boolean =
        text.any { ch ->
            val code = ch.code
            code in 0x3400..0x4DBF || // 扩充 A
                code in 0x4E00..0x9FFF || // 基本区
                code in 0xF900..0xFAFF || // 相容表意文字
                code in 0x3040..0x30FF // 平假名、片假名
        }
}
