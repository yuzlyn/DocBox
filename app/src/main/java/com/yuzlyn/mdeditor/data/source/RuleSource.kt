package com.yuzlyn.mdeditor.data.source

import java.net.URLEncoder
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import org.jsoup.Jsoup

internal class RuleSource(
    private val fetch: Fetch,
    private val js: Transform,
    private val simplify: (String) -> String = { it },
) : SourceAdapter {
    private fun format(hint: String) =
        hint
            .trim()
            .removePrefix(".")
            .lowercase()
            .takeIf { it in setOf("epub", "mobi", "azw3", "fb2") }
            .orEmpty()

    override suspend fun search(source: Source, keyword: String, page: Int): List<Hit> {
        val config = JSONObject(source.config)
        // Static catalogs can compare both scripts locally without sending extra queries.
        val term = keyword.trim().removeSurrounding("《", "》").trim().ifEmpty { keyword }
        val chinese = term.any { it.code in 0x3400..0x9fff }
        val folded = if (chinese) simplify(term) else term
        fun matches(text: String) =
            text.contains(term, true) || (chinese && simplify(text).contains(folded, true))
        if (config.optBoolean("opds")) return Opds.search(fetch, source, keyword, page, ::matches)
        val rules = config.getJSONObject("ruleSearch")
        var template = config.getString("searchUrl")
        // 已匯入的可換站點範本也要與網站搜尋表單一致。第一頁為空查詢，翻頁才加 page。
        if (source.userOrigin && page == 1 && template == "/s/{{keyPath}}?page={{page}}") {
            template = "/s/{{keyPath}}?"
        }
        val searchScript = Rules.JS.find(template)
        searchScript?.let {
            template =
                Rules(source.base, js, keyword, page)
                    .script(template.substring(it.range.last + 1), template.take(it.range.first))
        }
        val split = Regex(",\\s*(?=\\{)").find(template)
        val options =
            if (split == null) JSONObject()
            else JSONObject(template.substring(split.range.last + 1))
        val charset = options.str("charset").ifEmpty { "UTF-8" }
        val encoded = URLEncoder.encode(keyword, charset)
        fun expand(value: String) =
            value
                .replace("{{page}}", page.toString())
                .replace("{{key}}", encoded)
                .replace("{{keyPath}}", encoded.replace("+", "%20"))
        val url =
            ruleLink(source.base, expand(template.take(split?.range?.first ?: template.length)))
        if (url.toHttpUrl().host != source.host) fail(Problem.ADDRESS)
        val body =
            if (options.str("method").equals("POST", true)) expand(options.str("body")) else null
        val response =
            try {
                fetch.load(Query(url, body, config.str("agent"), source))
            } catch (error: SourceError) {
                // 只保留一般搜尋的原始網址，不轉交表單、腳本產生的網址或伺服器重新導向。
                val requiresLogin =
                    error.problem == Problem.AUTH && source.auth?.str("type") == "form"
                if (
                    (!requiresLogin && error.problem != Problem.VERIFY) ||
                        body != null ||
                        searchScript != null
                )
                    throw error
                throw SourceError(error.problem, error.status, url)
            }
        val reader = Rules(response.url, js, keyword, page)
        val root = reader.root(response.text)
        val local = config.optBoolean("filterLocal")
        val rows = reader.rows(root, rules.str("bookList"))
        val hits = mutableListOf<Hit>()
        for (item in if (local) rows else rows.take(100)) {
            suspend fun field(name: String) = reader.extract(item, rules.str(name))
            val title = field("name").take(240)
            val author = field("author").take(200)
            val direct = field("downloadUrl").lineSequence().first()
            val hint = field("fileFormat")
            if (hint.isNotEmpty() && format(hint).isEmpty()) continue
            val link = direct.ifBlank { field("bookUrl").lineSequence().first() }
            if (title.isBlank() || link.isBlank()) continue
            if (local && !matches(title) && !matches(author) && !link.trim('/').equals(term, true))
                continue
            val target = runCatching { ruleLink(response.url, link) }.getOrNull() ?: continue
            val cover = field("coverUrl").lineSequence().first()
            val file =
                fileExtension(target).ifBlank { if (direct.isNotEmpty()) format(hint) else "" }
            if (direct.isNotEmpty() && file.isEmpty()) continue
            hits +=
                Hit(
                    source,
                    title,
                    target,
                    author,
                    if (cover.isBlank()) ""
                    else runCatching { ruleLink(response.url, cover) }.getOrDefault(""),
                    field("intro").take(1500),
                    file,
                    format(hint),
                )
            if (hits.size == 100) break
        }
        return hits.distinctBy { it.url }
    }

    override suspend fun details(hit: Hit): Listing {
        if (hit.fileFormat.isNotBlank()) return Listing(hit, emptyList())
        val config = JSONObject(hit.source.config)
        if (config.optBoolean("opds")) return Opds.details(fetch, hit)
        val info = config.optJSONObject("ruleBookInfo") ?: JSONObject()
        val toc = config.optJSONObject("ruleToc") ?: JSONObject()
        val agent = config.str("agent")
        var response = fetch.load(Query(hit.url, agent = agent, source = hit.source))
        var reader = Rules(response.url, js)
        var root = reader.root(response.text)
        suspend fun field(name: String) = reader.extract(root, info.str(name))
        val summary = field("intro").take(1500).ifBlank { hit.summary }
        val cover = field("coverUrl")
        val updated =
            hit.copy(
                summary = summary,
                cover =
                    if (cover.isBlank()) hit.cover
                    else runCatching { ruleLink(response.url, cover) }.getOrDefault(hit.cover),
            )
        if (info.str("downloadUrl").isNotEmpty()) {
            val hint = format(field("fileFormat")).ifBlank { hit.formatHint }
            val links =
                field("downloadUrl")
                    .lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .mapNotNull { runCatching { ruleLink(response.url, it) }.getOrNull() }
                    .distinct()
                    .take(101)
                    .toList()
            if (links.size > 100) fail(Problem.LIMIT)
            val files =
                links.mapNotNull { link ->
                    val extension = fileExtension(link).ifEmpty { hint }
                    if (extension.isEmpty()) null
                    else updated.copy(url = link, fileFormat = extension)
                }
            if (files.size == 1) return Listing(files.single(), emptyList())
            if (files.size > 1) {
                val names = field("volumeNames").lines().map { it.trim().take(240) }
                val named =
                    names.size == files.size &&
                        names.none { it.isBlank() } &&
                        names.distinct().size == names.size
                return Listing(
                    updated,
                    emptyList(),
                    files.mapIndexed { index, file ->
                        file.copy(
                            title = if (named) names[index] else "${updated.title} · ${index + 1}"
                        )
                    },
                )
            }
            if (
                toc.str("chapterList").isEmpty() &&
                    toc.str("lineList").isEmpty() &&
                    config.optJSONObject("ruleContent") == null
            ) {
                if (hit.source.auth != null && !SourceNetwork.signedIn(hit.source))
                    fail(Problem.AUTH)
                fail(Problem.NOT_BOOK)
            }
        }
        val tocLink = field("tocUrl").lineSequence().first()
        if (toc.str("lineList").isNotBlank()) {
            // Some catalogs publish one title per line and address chapters by ordinal.
            if ("{{index}}" !in tocLink) fail(Problem.NOT_BOOK)
            fun chapterUrl(index: Int) =
                ruleLink(response.url, tocLink.replace("{{index}}", index.toString()))
            val index = fetch.load(Query(chapterUrl(0), agent = agent, source = hit.source))
            val parser = Rules(index.url, js)
            val names =
                parser
                    .extract(parser.root(index.text), toc.str("lineList"))
                    .lineSequence()
                    .map { it.trim().trim('\uFEFF').trim() }
                    .filter { it.isNotBlank() }
                    .take(15001)
                    .toList()
            if (names.isEmpty()) fail(Problem.EMPTY)
            if (names.size > 15000) fail(Problem.LIMIT)
            return Listing(
                updated,
                names.mapIndexed { i, name -> Chapter(name.take(240), chapterUrl(i + 1)) },
            )
        }
        val tocUrl = tocLink.takeIf { it.isNotBlank() }?.let { ruleLink(response.url, it) }
        if (toc.str("chapterList").isEmpty()) {
            if (config.optJSONObject("ruleContent")?.str("content").isNullOrEmpty())
                fail(Problem.RULE)
            return Listing(updated, listOf(Chapter(hit.title, tocUrl ?: hit.url)))
        }
        val chapters = linkedMapOf<String, Chapter>()
        val visited = mutableSetOf<String>()
        var next = tocUrl ?: response.url
        while (visited.add(next)) {
            if (visited.size > 20) fail(Problem.LIMIT)
            if (next != response.url) {
                response = fetch.load(Query(next, agent = agent, source = hit.source))
                reader = Rules(response.url, js)
                root = reader.root(response.text)
            }
            for (item in reader.rows(root, toc.str("chapterList"))) {
                val name = reader.extract(item, toc.str("chapterName")).take(240)
                val link = reader.extract(item, toc.str("chapterUrl")).lineSequence().first()
                if (name.isEmpty() || link.isEmpty()) continue
                val url = runCatching { ruleLink(response.url, link) }.getOrNull() ?: continue
                chapters[url] = Chapter(name, url)
                if (chapters.size > 15000) fail(Problem.LIMIT)
            }
            val more = reader.extract(root, toc.str("nextTocUrl")).lineSequence().first()
            if (more.isBlank()) break
            next = ruleLink(response.url, more)
        }
        if (chapters.isEmpty()) fail(Problem.EMPTY)
        return Listing(updated, chapters.values.toList())
    }

    override suspend fun chapter(source: Source, chapter: Chapter): Body {
        val config = JSONObject(source.config)
        val rule = config.optJSONObject("ruleContent") ?: fail(Problem.RULE)
        val content = rule.str("content").ifBlank { fail(Problem.RULE) }
        val text = StringBuilder()
        val images = linkedSetOf<String>()
        val visited = mutableSetOf<String>()
        var next = chapter.url
        while (visited.add(next)) {
            if (visited.size > 20) fail(Problem.LIMIT)
            val response = fetch.load(Query(next, agent = config.str("agent"), source = source))
            val reader = Rules(response.url, js)
            val root = reader.root(response.text)
            val result = reader.extract(root, content)
            val html = result.contains('<') && result.contains('>')
            if (config.optBoolean("comic")) {
                val paths =
                    if (html)
                        Jsoup.parseBodyFragment(result).select("img").map {
                            it.attr("data-src").ifBlank { it.attr("src") }
                        }
                    else result.lines()
                paths.filter { it.isNotBlank() }.forEach { images += ruleLink(response.url, it) }
                if (images.size > 500) fail(Problem.LIMIT)
            } else {
                text.appendLine(
                    if (html) Jsoup.parseBodyFragment(result).body().wholeText() else result
                )
                if (text.length > 3 * MB) fail(Problem.LIMIT)
            }
            val more = reader.extract(root, rule.str("nextContentUrl")).lineSequence().first()
            if (more.isBlank()) break
            next = ruleLink(response.url, more)
        }
        if (text.isBlank() && images.isEmpty()) fail(Problem.EMPTY)
        return Body(text.toString().trimEnd(), images.toList())
    }
}
