package com.yuzlyn.mdeditor.data.source

import java.net.URLEncoder
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.parser.Parser

internal fun fileExtension(url: String, mime: String = ""): String =
    when (mime.substringBefore(';')) {
        "application/epub+zip" -> "epub"
        "application/x-mobipocket-ebook" -> "mobi"
        "application/x-fictionbook+xml" -> "fb2"
        else ->
            url.substringBefore('?')
                .substringAfterLast('.', "")
                .lowercase()
                .takeIf { it in setOf("epub", "mobi", "azw3", "fb2") }
                .orEmpty()
    }

/** OPDS acquisition links only. Do not treat samples, payment and navigation as books. */
internal object Opds {
    suspend fun details(fetch: Fetch, hit: Hit): Listing {
        val page = fetch.load(Query(hit.url, source = hit.source))
        val links = Jsoup.parse(page.text, page.url, Parser.xmlParser()).select("entry > link")
        val file =
            links.firstOrNull {
                acquisition(it.attr("rel")) && it.attr("type") == "application/epub+zip"
            } ?: fail(Problem.EMPTY)
        return Listing(
            hit.copy(url = resolve(page.url, file.attr("href")), fileFormat = "epub"),
            emptyList(),
        )
    }

    suspend fun search(
        fetch: Fetch,
        source: Source,
        keyword: String,
        page: Int,
        matches: (String) -> Boolean,
    ): List<Hit> {
        val found = mutableListOf<Hit>()
        val config = JSONObject(source.config)
        val custom = config.str("searchUrl")
        var searched = custom.isNotBlank()
        val first =
            if (searched) {
                val path =
                    custom
                        .replace("{{key}}", URLEncoder.encode(keyword, "UTF-8"))
                        .replace("{{page}}", page.toString())
                        .replace(
                            "{{startIndex}}",
                            ((page - 1L) * config.optInt("pageSize", 1) + 1).toString(),
                        )
                resolve(source.base, path).also {
                    if (it.toHttpUrl().origin() != source.base.toHttpUrl().origin())
                        fail(Problem.ADDRESS)
                }
            } else source.base
        var response = fetch.load(Query(first, source = source))
        fun add(title: String, author: String, href: String, type: String) {
            val format = fileExtension(href, type)
            if (title.isBlank() || href.isBlank() || format.isBlank()) return
            if (!searched && !matches("$title $author")) return
            val url = runCatching { resolve(response.url, href) }.getOrNull() ?: return
            found += Hit(source, title.take(240), url, author.take(200), fileFormat = format)
        }
        repeat(2) {
            val search =
                if (response.text.trimStart().startsWith("{")) {
                    val catalog = JSONObject(response.text)
                    for (entry in catalog.optJSONArray("publications").objects()) {
                        val meta = entry.optJSONObject("metadata") ?: continue
                        val author =
                            meta.optJSONArray("author")?.optJSONObject(0)?.str("name")
                                ?: meta.optJSONObject("author")?.str("name")
                                ?: meta.str("author")
                        for (link in entry.optJSONArray("links").objects()) {
                            if (
                                acquisition(link.str("rel")) ||
                                    link.optJSONArray("rel")?.let { relations ->
                                        (0 until relations.length()).any {
                                            acquisition(relations.optString(it))
                                        }
                                    } == true
                            )
                                add(meta.str("title"), author, link.str("href"), link.str("type"))
                        }
                    }
                    catalog
                        .optJSONArray("links")
                        .objects()
                        .firstOrNull { it.str("rel") == "search" }
                        ?.str("href")
                } else {
                    val feed = Jsoup.parse(response.text, response.url, Parser.xmlParser())
                    for (entry in feed.select("feed > entry")) {
                        if (config.optBoolean("subsection")) {
                            val href =
                                entry.selectFirst("link[rel=subsection]")?.attr("href").orEmpty()
                            val title = entry.selectFirst("title")?.text().orEmpty()
                            if (href.isBlank() || title.isBlank()) continue
                            val url = resolve(response.url, href)
                            if (url.toHttpUrl().origin() != source.base.toHttpUrl().origin())
                                continue
                            found +=
                                Hit(
                                    source,
                                    title.take(240),
                                    url,
                                    entry.select("content").text().take(200),
                                )
                            continue
                        }
                        for (link in entry.select("link")) if (acquisition(link.attr("rel"))) {
                            add(
                                entry.selectFirst("title")?.text().orEmpty(),
                                entry.select("author > name").text(),
                                link.attr("href"),
                                link.attr("type"),
                            )
                        }
                    }
                    feed.selectFirst("feed > link[rel=search]")?.attr("href")
                }
            if (searched || search.isNullOrBlank()) return found.distinctBy { it.url }.take(100)
            val template =
                if (search.contains("{searchTerms")) search
                else {
                    val descriptor =
                        fetch.load(Query(resolve(response.url, search), source = source))
                    Jsoup.parse(descriptor.text, descriptor.url, Parser.xmlParser())
                        .selectFirst("Url[template]")
                        ?.attr("template")
                } ?: return found
            if (!template.contains("{searchTerms")) return found
            val query =
                template
                    .replace(Regex("\\{searchTerms\\??}"), URLEncoder.encode(keyword, "UTF-8"))
                    .replace(Regex("\\{startPage\\??}"), page.toString())
            val url = resolve(response.url, query)
            if (url.toHttpUrl().host != source.host) fail(Problem.ADDRESS)
            response = fetch.load(Query(url, source = source))
            found.clear()
            searched = true
        }
        return found
    }

    private fun acquisition(rel: String) =
        rel.removePrefix("https://").removePrefix("http://") in
            setOf("opds-spec.org/acquisition", "opds-spec.org/acquisition/open-access")
}
