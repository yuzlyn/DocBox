package com.yuzlyn.mdeditor.data.source

import com.google.re2j.Pattern
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/** Legado's HTML selectors, simple JSON paths and XPath share the same extraction pipeline. */
internal class Rules(
    val url: String,
    private val transform: Transform,
    private val key: String = "",
    private val page: Int = 1,
) {
    private var scripts = 0

    fun root(text: String): Any =
        when (text.trimStart('\uFEFF', ' ', '\n', '\r', '\t').firstOrNull()) {
            '[',
            '{' -> parseJson(text)
            else -> Jsoup.parse(text, url)
        }

    private fun select(node: Any, rule: String, list: Boolean): List<Any> {
        if (list && node is JSONArray && rule == "$") return node.values()
        if (rule.isBlank() || rule == "$" || rule == "@") return listOf(node)
        if (rule.length > 1024 || rule.count { it == '@' } > 16) fail(Problem.LIMIT)
        if (node !is Element) {
            val path = rule.replaceFirst(Regex("(?i)^@?json:"), "").removePrefix("$").trimStart('.')
            var found = listOf(node)
            for (segment in path.replace("[", ".").replace("]", "").split('.')) {
                found =
                    found.flatMap { item ->
                        when (item) {
                            is JSONObject ->
                                listOfNotNull(
                                    item.opt(segment.trim('\'', '"')).takeUnless {
                                        it == JSONObject.NULL
                                    }
                                )
                            is JSONArray ->
                                if (segment == "*") item.values()
                                else listOfNotNull(item.opt(segment.toIntOrNull() ?: -1))
                            else -> emptyList()
                        }
                    }
            }
            return found.flatMap { if (it is JSONArray) it.values() else listOf(it) }
        }
        if (rule.startsWith("//") || rule.startsWith(".//") || rule.startsWith("@xpath:", true)) {
            val xpath = if (rule.startsWith('@')) rule.substringAfter(':') else rule
            // jsoup maps XPath results back to DOM elements, not attribute nodes.
            val attr = ATTRIBUTE.find(xpath)?.groupValues?.get(1)
            if (attr != null)
                return node
                    .selectXpath(xpath.substringBeforeLast("/@"))
                    .filter { it.hasAttr(attr) }
                    .map { it.attr(attr) }
            if (xpath.endsWith("/text()"))
                return node
                    .selectXpath(xpath.removeSuffix("/text()"))
                    .flatMap { it.textNodes() }
                    .map { it.wholeText }
            return node.selectXpath(xpath).toList()
        }
        if (
            rule.contains(":matches", true) ||
                rule.contains("~=") ||
                rule.contains(":has(:has", true)
        )
            fail(Problem.RULE)
        return if (list) LegadoSelector.elements(node, rule) else LegadoSelector.strings(node, rule)
    }

    private fun JSONArray.values() =
        (0 until length()).mapNotNull { opt(it)?.takeUnless { v -> v == JSONObject.NULL } }

    suspend fun script(code: String, result: String): String {
        if (++scripts > 256) fail(Problem.LIMIT)
        return transform.evaluate(code.removeSuffix("</js>"), result, url, key, page)
    }

    suspend fun rows(node: Any, raw: String): List<Any> {
        if (raw.isBlank()) fail(Problem.RULE)
        val rule = raw.removePrefix("-").removePrefix("+")
        val marker = JS.find(rule)
        val result =
            if (marker == null) select(node, rule, true)
            else {
                val value = extract(node, rule)
                when (val parsed = root(value)) {
                    is JSONArray -> parsed.values()
                    else -> listOf(parsed)
                }
            }
        if (result.size > 15000) fail(Problem.LIMIT)
        return if (raw.startsWith('-')) result.asReversed() else result
    }

    suspend fun extract(node: Any, raw: String): String {
        if (raw.isBlank()) return ""
        val marker = JS.find(raw)
        val parts = raw.take(marker?.range?.first ?: raw.length).split("##", limit = 4)
        var result = buildString {
            for (value in select(node, parts[0], false)) {
                if (isNotEmpty()) append('\n')
                append(
                    if (value is Element && parts[0].isNotEmpty()) value.text()
                    else value.toString()
                )
                if (length > 3 * MB) fail(Problem.LIMIT)
            }
        }
        if (parts.size >= 2 && parts[1].isNotEmpty()) {
            val replace = parts.getOrNull(2).orEmpty()
            if (parts[1].length > 512 || replace.length > 128) fail(Problem.LIMIT)
            val match = Pattern.compile(parts[1]).matcher(result)
            val output = StringBuffer()
            while (match.find()) {
                match.appendReplacement(output, replace)
                if (output.length > 3 * MB) fail(Problem.LIMIT)
            }
            match.appendTail(output)
            result = output.toString()
        }
        if (marker != null) result = script(raw.substring(marker.range.last + 1), result)
        return result.trim()
    }

    companion object {
        val JS = Regex("(?i)@js:|<js>")
        private val ATTRIBUTE = Regex("/@([a-zA-Z_][a-zA-Z0-9_.:-]*)$")
    }
}
