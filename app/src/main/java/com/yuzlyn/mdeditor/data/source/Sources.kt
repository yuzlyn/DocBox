package com.yuzlyn.mdeditor.data.source

import java.io.Reader
import java.security.MessageDigest
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.Jsoup
import org.jsoup.parser.Parser

internal fun hashKey(value: String): String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).take(16).joinToString("") {
        "%02x".format(it)
    }

internal fun JSONObject.str(key: String) = if (isNull(key)) "" else optString(key).trim()

internal fun JSONArray?.objects() =
    (0 until (this?.length() ?: 0)).mapNotNull { this?.optJSONObject(it) }

internal fun parseJson(text: String): Any {
    val reader = JSONTokener(text.trim().removePrefix("\uFEFF"))
    val value = reader.nextValue()
    if (reader.nextClean() != '\u0000') fail(Problem.FORMAT)
    return value ?: fail(Problem.FORMAT)
}

// Upgrade legacy links in rule data only. User input and redirects must already use HTTPS.
internal fun ruleLink(base: String, value: String): String {
    val link = value.trim()
    return resolve(
        base,
        if (link.startsWith("http://", true)) "https://" + link.substring(7) else link,
    )
}

internal fun siteOrigin(address: String): String {
    if ('#' in address) fail(Problem.ADDRESS)
    val url = resolve("", address).toHttpUrl()
    if (url != url.origin() || url.host.endsWith(".invalid") || url.host.endsWith(".example"))
        fail(Problem.ADDRESS)
    return url.toString()
}

internal data class Source(
    val id: String,
    val name: String,
    val base: String,
    val config: String,
    val subscription: String = "",
    val enabled: Boolean = true,
    val priority: Boolean = false,
) {
    val auth by lazy { JSONObject(config).optJSONObject("auth") }
    val host
        get() = base.toHttpUrl().host

    val userOrigin
        get() = auth?.optBoolean("userOrigin") == true

    val needsOrigin
        get() = userOrigin && host.endsWith(".invalid")

    fun withOrigin(address: String): Source {
        if (!userOrigin) fail(Problem.ADDRESS)
        // A homepage copied from the browser may contain temporary query parameters.
        // Validate the full URL first. Never store or replay those parameters.
        val homepage = resolve("", address).toHttpUrl().newBuilder().query(null).build()
        return copy(base = siteOrigin(homepage.toString()))
    }

    val defaultOrigin
        get() = auth?.str("defaultOrigin")?.takeIf { userOrigin && it.isNotEmpty() }

    val scripted
        get() = config.contains("@js:", true) || config.contains("<js>", true)
}

private val browserSearchParameters =
    setOf("q", "key", "keyword", "query", "search", "term", "page", "lang", "sort")

internal fun Source.browserHome(): HttpUrl? {
    if (!enabled) return null
    val home = runCatching { resolve("", base).toHttpUrl().origin() }.getOrNull() ?: return null
    return home.takeUnless { it.host.endsWith(".invalid") }
}

/** Only a public GET constructed by the search rule may leave the app on a tap. */
internal fun Source.browserSearch(error: SourceError): String? {
    if (
        error.problem != Problem.VERIFY &&
            !(error.problem == Problem.AUTH && auth?.str("type") == "form")
    )
        return null
    val home = browserHome() ?: return null
    val search =
        error.searchUrl?.let { runCatching { resolve("", it).toHttpUrl() }.getOrNull() }
            ?: return null
    if (search.origin() != home) return null
    // OkHttp models a trailing '?' as a single unnamed parameter. It carries no data.
    if (search.encodedQuery.isNullOrEmpty())
        return search.toString().takeUnless { search.encodedPath == "/" }
    return search.toString().takeIf {
        search.queryParameterNames.all { it.lowercase() in browserSearchParameters }
    }
}

internal enum class BrowserAction {
    Home,
    SignIn,
    Search,
}

internal data class SourceBrowserLink(val url: String, val action: BrowserAction)

internal fun Source.browserLink(error: SourceError): SourceBrowserLink? {
    // The action describes the actual destination. A challenge in the app says
    // nothing about whether the browser still needs to sign in or verify.
    browserSearch(error)?.let {
        return SourceBrowserLink(it, BrowserAction.Search)
    }
    val action =
        when {
            error.problem == Problem.VERIFY -> BrowserAction.Home
            error.problem == Problem.AUTH && auth != null -> BrowserAction.SignIn
            else -> return null
        }
    return browserHome()?.let { SourceBrowserLink(it.toString(), action) }
}

internal data class ImportBatch(val entries: List<Source>, val skipped: Int)

internal data class Hit(
    val source: Source,
    val title: String,
    val url: String,
    val author: String = "",
    val cover: String = "",
    val summary: String = "",
    val fileFormat: String = "",
    val formatHint: String = "",
) {
    val id = hashKey(source.id + "\n" + url)
    val group
        get() = title.trim().lowercase() to author.trim().lowercase()
}

internal data class Chapter(val title: String, val url: String)

internal data class Listing(
    val hit: Hit,
    val chapters: List<Chapter>,
    val volumes: List<Hit> = emptyList(),
)

internal data class Body(val text: String = "", val pictures: List<String> = emptyList())

internal interface SourceAdapter {
    suspend fun search(source: Source, keyword: String, page: Int = 1): List<Hit>

    suspend fun details(hit: Hit): Listing

    suspend fun chapter(source: Source, chapter: Chapter): Body
}

/** Read one object at a time. Large subscription arrays must not retain a DOM per rule. */
internal object SourceImport {
    fun read(reader: Reader, subscription: String = ""): ImportBatch {
        val input = reader.buffered()
        var total = 0
        fun next(): Int {
            if (++total > 32 * MB) fail(Problem.LIMIT)
            return input.read()
        }
        fun token(): Int {
            var c = next()
            while (c >= 0 && (c.toChar().isWhitespace() || c == 0xfeff)) c = next()
            return c
        }
        var c = token()
        val list = c == '['.code
        if (list) c = token()
        val unique = linkedMapOf<String, Source>()
        var skipped = 0
        do {
            if (c == '<'.code && !list && subscription.isNotBlank()) {
                val xml = buildString {
                    while (c >= 0) {
                        if (length > 3 * MB) fail(Problem.LIMIT)
                        append(c.toChar())
                        c = next()
                    }
                }
                val feed =
                    Jsoup.parse(xml, subscription, Parser.xmlParser()).selectFirst("feed")
                        ?: fail(Problem.FORMAT)
                val source = opds(subscription, feed.selectFirst("title")?.text().orEmpty())
                return ImportBatch(listOf(source), 0)
            }
            if (c != '{'.code) fail(Problem.FORMAT)
            val raw = StringBuilder()
            var depth = 0
            var quoted = false
            var escape = false
            do {
                if (c < 0) fail(Problem.FORMAT)
                val ch = c.toChar()
                raw.append(ch)
                when {
                    escape -> escape = false
                    quoted && ch == '\\' -> escape = true
                    ch == '"' -> quoted = !quoted
                    !quoted && (ch == '{' || ch == '[') -> depth++
                    !quoted && (ch == '}' || ch == ']') -> depth--
                }
                if (depth > 48 || raw.length > 3 * MB) fail(Problem.LIMIT)
                c = next()
            } while (depth > 0)
            val source =
                try {
                    decode(parseJson(raw.toString()) as JSONObject, subscription)
                } catch (e: Exception) {
                    if (!list) throw e else null
                }
            if (source == null || unique.put(source.id, source) != null) skipped++
            if (unique.size > 5000) fail(Problem.LIMIT)
            while (c >= 0 && c.toChar().isWhitespace()) c = next()
            if (!list || c != ','.code) break
            c = token()
        } while (true)
        if (list && c == ']'.code) c = token() else if (list) fail(Problem.FORMAT)
        if (c >= 0 || unique.isEmpty()) fail(Problem.FORMAT)
        return ImportBatch(unique.values.toList(), skipped)
    }

    private fun opds(url: String, name: String): Source {
        val base = resolve("", url)
        return Source(
            hashKey("opds:$base"),
            name.take(100).ifBlank { base.toHttpUrl().host },
            base,
            "{\"opds\":true}",
            url,
        )
    }

    private fun decode(json: JSONObject, subscription: String): Source {
        if (subscription.isNotEmpty() && (json.has("publications") || json.has("navigation"))) {
            return opds(subscription, json.optJSONObject("metadata")?.str("title").orEmpty())
        }
        if (json.has("opdsUrl")) {
            val source = opds(json.str("opdsUrl"), json.str("name"))
            val config =
                JSONObject(source.config).apply {
                    copyAuth(json, source.base)
                    // Some catalogs have no usable OpenSearch descriptor. The subscription
                    // can supply a same-origin query and a per-title OPDS navigation step.
                    val template = json.str("searchUrl")
                    if (template.isNotEmpty()) {
                        if (
                            template.length > 8192 ||
                                "{{key}}" !in template ||
                                Rules.JS.containsMatchIn(template)
                        )
                            fail(Problem.RULE)
                        val size = json.optInt("pageSize", 1)
                        if (size !in 1..1000) fail(Problem.RULE)
                        put("searchUrl", template)
                        put("pageSize", size)
                        put("subsection", json.optBoolean("subsection"))
                    }
                }
            return source.copy(config = config.toString(), subscription = subscription)
        }
        val declared = json.str("bookSourceUrl").ifBlank { json.str("baseUrl") }
        val base = ruleLink("", declared)
        // Different rule sets on a single site may be distinguished by a fragment.
        val fragment = declared.substringAfter('#', "")
        val identity = if (fragment.isEmpty()) base else "$base#$fragment"
        val name = json.str("bookSourceName").ifBlank { json.str("name") }.take(100)
        if (name.isEmpty() || json.optInt("bookSourceType", 0) !in listOf(0, 2, 3))
            fail(Problem.FORMAT)
        if (json.str("searchUrl").isBlank()) fail(Problem.RULE)
        val config = JSONObject()
        for (key in listOf("ruleSearch", "ruleBookInfo", "ruleToc", "ruleContent")) {
            if (json.str(key).isNotBlank())
                config.put(key, json.optJSONObject(key) ?: JSONObject(json.str(key)))
        }
        val search = config.optJSONObject("ruleSearch") ?: fail(Problem.RULE)
        if (listOf("bookList", "name", "bookUrl").any { search.str(it).isEmpty() })
            fail(Problem.RULE)
        config.put("searchUrl", json.str("searchUrl"))
        config.put("filterLocal", json.optBoolean("filterLocal"))
        config.put("comic", json.optInt("bookSourceType") == 2 || json.str("type") == "comic")
        config.put("group", json.str("bookSourceGroup").take(100))
        val header = runCatching { JSONObject(json.str("header")) }.getOrNull()
        config.put("agent", header?.str("User-Agent").orEmpty().take(512))
        config.copyAuth(json, base)
        val raw = config.toString()
        if (raw.length > 128 * 1024) fail(Problem.LIMIT)
        return Source(
            hashKey(identity),
            name,
            base,
            raw,
            subscription,
            json.optBoolean("enabled", true),
        )
    }
}
