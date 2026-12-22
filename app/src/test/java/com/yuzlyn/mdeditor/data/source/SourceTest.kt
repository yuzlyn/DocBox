package com.yuzlyn.mdeditor.data.source

import com.yuzlyn.mdeditor.data.ChineseVariants
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.toList
import okhttp3.Dns
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SourceTest {
    private val rule =
        """{
        "bookSourceName":"Shelf", "bookSourceUrl":"https://books.example/",
        "searchUrl":"/find?q={{key}}&p={{page}}",
        "ruleSearch":{"bookList":"class.hit", "name":"a@text", "bookUrl":"a@href", "author":"b@text##^by ##"},
        "ruleBookInfo":{"tocUrl":".toc@href"},
        "ruleToc":{"chapterList":"li", "chapterName":"a@text", "chapterUrl":"a@href", "nextTocUrl":".more@href"},
        "ruleContent":{"content":"#content@html"}
    }"""

    private fun decode(raw: String = rule) = SourceImport.read(raw.reader()).entries.single()

    private val js = Transform { _, _, _, _, _ -> fail(Problem.SCRIPT) }

    private fun engine(lookup: (Query) -> String) =
        RuleSource(Fetch { Page(it.url, lookup(it)) }, js)

    @Test
    fun importIsBoundedAndDoesNotExecuteScripts() {
        val parsed =
            SourceImport.read("\uFEFF [$rule, {}, $rule]  ".reader(), "https://s.example/list.json")
        assertEquals(2, parsed.skipped)
        assertEquals("https://s.example/list.json", parsed.entries.single().subscription)
        assertTrue(decode(rule.replace("a@text", "a@text@js:result")).scripted)
        for (invalid in listOf("[$rule,", "$rule{}", "[$rule,]", "{}", "<html>")) {
            assertThrows(Exception::class.java) { decode(invalid) }
        }
    }

    @Test
    fun legacyFragmentsAreDistinctButNeverSentOnTheWire() = runBlocking {
        val first =
            rule
                .replace("https://books.example/", "http://books.example/#one")
                .replace("/find?", "http://books.example/find?")
        val second = first.replace("#one", "#two")
        val parsed = SourceImport.read("[$first,$second,$first]".reader())
        assertEquals(2, parsed.entries.size)
        assertEquals(1, parsed.skipped)
        val hits =
            engine {
                    assertEquals("https://books.example/find?q=book&p=1", it.url)
                    "<div class=hit><a href='http://books.example/1'>Book</a></div>"
                }
                .search(parsed.entries.first(), "book")
        assertEquals("https://books.example/1", hits.single().url)
    }

    @Test
    fun xpathFieldsAndRootJsonArrays() = runBlocking {
        val reader = Rules("https://books.example/", js)
        val node = reader.root("<div><a href='/a'>One</a></div>")
        assertEquals("/a", reader.extract(node, "//a/@href"))
        assertEquals("One", reader.extract(node, "@xpath://a/text()"))
        assertEquals(2, reader.rows(reader.root("[1,2]"), "$").size)
    }

    @Test
    fun localArchiveSearchAcceptsTitleAndNumber() = runBlocking {
        val src =
            decode(
                JSONObject(rule).put("filterLocal", true).put("searchUrl", "/archive/").toString()
            )
        val e = engine {
            assertEquals("https://books.example/archive/", it.url)
            "<div class=hit><a href='/353/'>Python</a></div><div class=hit><a href='/4/'>Other</a></div>"
        }
        for (term in listOf("python", "353")) assertEquals(
            "Python",
            e.search(src, term).single().title,
        )
    }

    @Test
    fun localCatalogMatchesBothScriptsAndPreservesTitlesAndLinks() = runBlocking {
        val table =
            listOf(File("src/main"), File("app/src/main"))
                .map { it.resolve("assets/dictionaries/trad-simp.tsv") }
                .first { it.isFile }
        val variants = ChineseVariants { table.bufferedReader() }
        val local =
            decode(
                JSONObject(rule).put("filterLocal", true).put("searchUrl", "/archive/").toString()
            )
        val opds = decode("""{"opdsUrl":"https://books.example/opds"}""")
        val e =
            RuleSource(
                Fetch { q ->
                    val html =
                        when (q.url) {
                            opds.base ->
                                """<feed><entry><title>紅樓夢</title>
                    <link rel="http://opds-spec.org/acquisition" href="book.epub"/></entry></feed>"""
                            "https://books.example/archive/" ->
                                """<div class=hit><a href='/1'>西游记</a></div>
                    <div class=hit><a href='/2'>紅樓夢</a></div><div class=hit><a href='/3'>小辣椒与萝卜头</a></div>"""
                            else -> error(q.url)
                        }
                    Page(q.url, html)
                },
                js,
                variants::simplify,
            )
        for (term in listOf("西遊記", "《西游记》", "西遊")) {
            val hit = e.search(local, term).single()
            assertEquals("西游记", hit.title)
            assertEquals("https://books.example/1", hit.url)
        }
        for (src in listOf(local, opds)) assertEquals("紅樓夢", e.search(src, "红楼梦").single().title)
        assertEquals("小辣椒与萝卜头", e.search(local, "蘿蔔").single().title)
        assertTrue(e.search(local, "《》").isEmpty())
    }

    @Test
    fun remoteSearchPreservesOriginalChineseKeyword() = runBlocking {
        val e =
            RuleSource(
                Fetch { q ->
                    assertEquals("https://books.example/find?q=%E6%9B%B8&p=1", q.url)
                    Page(q.url, "<div class=hit><a href='/b'>作品</a></div>")
                },
                js,
            ) {
                it.replace('書', '书')
            }
        assertEquals("作品", e.search(decode(), "書").single().title)
    }

    @Test
    fun networkRestrictionsCheckActualResolutionAndRedirects() {
        for (value in
            listOf(
                "http://s.example",
                "https://user:pass@s.example",
                "file:///etc",
                "https://localhost",
                "https://[::1]",
                "//127.0.0.1",
                "https://192.168.0.1",
            )) {
            assertThrows(SourceError::class.java) { resolve("https://books.example/", value) }
        }
        val fake =
            object : Dns {
                override fun lookup(hostname: String) = listOf(InetAddress.getByName("10.0.0.1"))
            }
        assertThrows(UnknownHostException::class.java) {
            PrivateNetworkGuardDns(fake).lookup("test.example")
        }
        assertThrows(SourceError::class.java) {
            ByteArray(101).inputStream().copyBounded(java.io.ByteArrayOutputStream(), 100)
        }
    }

    @Test
    fun htmlRulesFollowRelativeLinksAndStopCycles() = runBlocking {
        val e = engine { q ->
            when (q.url) {
                "https://books.example/find?q=a%26b+%23&p=2" ->
                    "<div class=hit><a href='/b/1'>Book</a><b>by Jane</b></div>"
                "https://books.example/b/1" -> "<a class=toc href='./chapters'>list</a>"
                "https://books.example/b/chapters" ->
                    "<li><a href='01'>1</a></li><a class=more href='next'>Next</a>"
                "https://books.example/b/next" ->
                    "<li><a href='02'>2</a></li><a class=more href='chapters'>Next</a>"
                "https://books.example/b/01" ->
                    "<main id=content><p>Page one</p><script>unsafe()</script></main>"
                else -> error(q.url)
            }
        }
        val source = decode()
        val hit = e.search(source, "a&b #", 2).single()
        assertEquals("Jane", hit.author)
        val listing = e.details(hit)
        assertEquals(listOf("1", "2"), listing.chapters.map { it.title })
        assertEquals("Page one", e.chapter(source, listing.chapters.first()).text.trim())
    }

    @Test
    fun jsonPathAndPostForm() = runBlocking {
        val raw =
            JSONObject(rule)
                .put("searchUrl", """/api,{"method":"POST","body":"q={{key}}"}""")
                .put(
                    "ruleSearch",
                    JSONObject("""{"bookList":"$.data[*]","name":"$.title","bookUrl":"$.link"}"""),
                )
        val e = engine {
            assertEquals("q=x%26y", it.body)
            """{"data":[{"title":"One","link":"/a.epub"}]}"""
        }
        val book = e.search(decode(raw.toString()), "x&y").single()
        assertEquals("One", book.title)
        assertEquals("epub", book.fileFormat)
    }

    @Test
    fun comicImageOrderIsPreserved() = runBlocking {
        val src = decode(JSONObject(rule).put("bookSourceType", 2).toString())
        val images =
            engine {
                    "<section id=content><img src='1.jpg'><img data-src='/other/2.png'></section>"
                }
                .chapter(src, Chapter("A", "https://books.example/vol/1"))
                .pictures
        assertEquals(
            listOf("https://books.example/vol/1.jpg", "https://books.example/other/2.png"),
            images,
        )
    }

    @Test
    fun opdsOnlyUsesOpenAcquisition() = runBlocking {
        val xml =
            """<feed><title>Books</title><entry><title>Alice</title>
            <link rel="http://opds-spec.org/acquisition/buy" href="buy.epub"/>
            <link rel="http://opds-spec.org/acquisition/open-access" href="free.epub"/></entry></feed>"""
        val json =
            """{"metadata":{"title":"Books"},"publications":[{"metadata":{"title":"Alice"},
            "links":[{"rel":["http://opds-spec.org/acquisition"],"href":"free.epub"}]}]}"""
        for (raw in listOf(xml, json)) {
            val src = SourceImport.read(raw.reader(), "https://books.example/opds").entries.single()
            val results = engine { raw }.search(src, "alice")
            assertEquals("https://books.example/free.epub", results.single().url)
        }
    }

    @Test
    fun customOpdsSearchResolvesOnlyTheChosenBook() = runBlocking {
        val src =
            decode(
                """{"opdsUrl":"https://books.example/feed/","searchUrl":"?query={{key}}&start={{startIndex}}","pageSize":25,"subsection":true}"""
            )
        var count = 0
        val e = engine {
            count++
            if (it.url == "https://books.example/feed/?query=Alice&start=26")
                """<feed><entry><title>Alice</title><link rel="subsection" href="/ebooks/11.opds"/></entry></feed>"""
            else
                """<feed><entry><link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="11.epub.noimages"/></entry></feed>"""
        }
        val hit = e.search(src, "Alice", 2).single()
        assertEquals(1, count)
        assertEquals("epub", e.details(hit).hit.fileFormat)
        assertEquals(2, count)
    }

    @Test
    fun brokenSourceDoesNotHideWorkingSources() = runBlocking {
        val src = decode()
        val slow = src.copy(id = "bad", base = "https://bad.example/")
        val e = engine {
            if (it.url.contains("bad.example")) throw IOException()
            else "<div class=hit><a href='/1'>One</a></div>"
        }
        val results = e.searchAll(listOf(slow, src, src.copy(enabled = false)), "A").toList()
        assertEquals(2, results.size)
        assertEquals(Problem.NETWORK, results.single { it.source == slow }.failure?.problem)
        assertEquals("One", results.single { it.source == src }.books.single().title)
    }

    @Test
    fun offlineDownloadIsResumableAndEscapesSourceText() = runBlocking {
        val dir = FilesForTest.create()
        try {
            val source = decode()
            val listing = Listing(Hit(source, "A", source.base), listOf(Chapter("C", source.base)))
            var loads = 0
            val book =
                OnlineBook(
                    listing,
                    dir.resolve("saved"),
                    dir.resolve("cache"),
                    engine {
                        loads++
                        "<main id=content>&lt;script&gt;test&lt;/script&gt;</main>"
                    },
                )
            book.download(0..0) {}
            dir.resolve("cache").deleteRecursively()
            book.download(0..0) {}
            assertTrue(book.readChapter(0).html.contains("&lt;script&gt;"))
            assertEquals(1, loads)
        } finally {
            dir.deleteRecursively()
        }
        Unit
    }

    private object FilesForTest {
        fun create(): File = java.nio.file.Files.createTempDirectory("source-book").toFile()
    }
}
