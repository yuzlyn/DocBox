package com.yuzlyn.mdeditor.data.source

import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SourceDownloadsTest {
    private val base = "https://books.example/"

    private fun source(raw: String) = SourceImport.read(raw.reader()).entries.single()

    private val form =
        """{
        "name":"Example", "baseUrl":"$base",
        "auth":{"type":"form","path":"/login","usernameField":"email","passwordField":"password",
            "sessionCookie":"sid","optional":true,"fields":{"action":"login","returnUrl":"{{origin}}"}},
        "searchUrl":"/s/{{keyPath}}?page={{page}}",
        "ruleSearch":{"bookList":"@css:article","name":"[slot=title]@text||title","author":"[slot=author]@text",
            "bookUrl":"href","downloadUrl":"download","fileFormat":"extension"},
        "ruleBookInfo":{"downloadUrl":"a@href"}
    }"""
    private val web = source(form)
    private val basic =
        source("""{"name":"Books","opdsUrl":"${base}feed","auth":{"type":"basic"}}""")
    private val js = Transform { _, _, _, _, _ -> fail(Problem.SCRIPT) }

    private fun engine(reply: (Query) -> String) = RuleSource(Fetch { Page(it.url, reply(it)) }, js)

    @Test
    fun challengePageIsDistinctFromOfflineAndDoesNotConsumeContent() {
        fun response(code: Int, title: String) =
            Response.Builder()
                .request(okhttp3.Request.Builder().url(base).build())
                .code(code)
                .message("test")
                .protocol(Protocol.HTTP_1_1)
                .body("<title>$title</title>".toResponseBody())
                .build()
        for (status in listOf(200, 503, 513)) {
            val error =
                assertThrows(SourceError::class.java) {
                    response(status, "Checking your browser ...").checkSourceChallenge()
                }
            assertEquals(Problem.VERIFY, error.problem)
            assertEquals(status, error.status)
        }
        val normal = response(503, "Maintenance")
        normal.checkSourceChallenge()
        assertEquals("<title>Maintenance</title>", normal.body!!.string())
        assertEquals(Problem.TIMEOUT, java.net.SocketTimeoutException().asSourceError().problem)
        assertEquals(Problem.DNS, java.net.UnknownHostException().asSourceError().problem)
        assertEquals(Problem.TLS, javax.net.ssl.SSLException("test").asSourceError().problem)
    }

    @Test
    fun browserSearchUsesTheOriginalGetAndDoesNotRetry() = runBlocking {
        var requests = 0
        val reader = engine {
            requests++
            throw SourceError(Problem.VERIFY, 513)
        }
        val error = runCatching { reader.search(web, "海 A&B", 2) }.exceptionOrNull() as SourceError
        assertEquals(1, requests)
        assertEquals(513, error.status)
        assertEquals("${base}s/%E6%B5%B7%20A%26B?page=2", web.browserLink(error)?.url)

        val config =
            JSONObject(form).put("searchUrl", """/find,{"method":"POST","body":"q={{key}}"}""")
        val post = web.copy(config = config.toString())
        val challenge = runCatching { reader.search(post, "test") }.exceptionOrNull() as SourceError
        assertNull(challenge.searchUrl)
        assertEquals(SourceBrowserLink(base, BrowserAction.Home), post.browserLink(challenge))
    }

    @Test
    fun editableSiteUsesTheBrowserFormOnPageOneAndKeepsPagination() = runBlocking {
        val template = JSONObject(form).put("baseUrl", "https://fixture.invalid/")
        template.getJSONObject("auth").put("userOrigin", true)
        val entry = source(template.toString()).withOrigin("https://zh.example.org/")
        suspend fun check(problem: Problem, term: String, page: Int, expected: String) {
            val requests = mutableListOf<String>()
            val reader = engine {
                requests.add(it.url)
                throw SourceError(problem, 403)
            }
            val error =
                runCatching { reader.search(entry, term, page) }.exceptionOrNull() as SourceError
            assertEquals(listOf(expected), requests)
            assertEquals(
                SourceBrowserLink(expected, BrowserAction.Search),
                entry.browserLink(error),
            )
        }
        for (problem in listOf(Problem.VERIFY, Problem.AUTH)) {
            check(problem, "test", 1, "${entry.base}s/test?")
            check(problem, "海 A&B", 1, "${entry.base}s/%E6%B5%B7%20A%26B?")
            check(problem, "test", 2, "${entry.base}s/test?page=2")
        }
        val reader = engine { throw SourceError(Problem.VERIFY, 403) }
        val error = runCatching { reader.search(web, "test") }.exceptionOrNull() as SourceError
        assertEquals("${base}s/test?page=1", web.browserLink(error)?.url)
    }

    @Test
    fun onlyOfferAValidatedLinkForBrowserChallenges() {
        fun target(link: String) = web.browserLink(SourceError(Problem.VERIFY, 403, link))
        val home = SourceBrowserLink(base, BrowserAction.Home)
        assertEquals(
            SourceBrowserLink("${base}find?q=test", BrowserAction.Search),
            target("${base}find?q=test#other"),
        )
        for (other in
            listOf(
                "https://other.example/",
                "http://books.example/",
                "https://books.example:444/s/test",
                "https://user@books.example/",
                "file:///tmp/test",
                "${base}find?q=test&token=value",
                "${base}?",
                "${base}s/test?=value",
                "${base}s/test?&token=test",
            )) {
            assertEquals(home, target(other))
        }
        assertEquals(
            SourceBrowserLink(base, BrowserAction.SignIn),
            web.browserLink(SourceError(Problem.AUTH, 403)),
        )
        assertNull(web.browserLink(SourceError(Problem.NETWORK, 403)))
        assertNull(web.copy(enabled = false).browserLink(SourceError(Problem.VERIFY)))
        assertNull(web.copy(base = "https://127.0.0.1/").browserLink(SourceError(Problem.VERIFY)))
        assertEquals(
            home,
            web.copy(base = "${base}catalog?key=private").browserLink(SourceError(Problem.VERIFY)),
        )
    }

    @Test
    fun signedOutFormSearchCanContinueInBrowserWithoutSubmittingCredentials() = runBlocking {
        val required = source(form.replace("\"optional\":true", "\"optional\":false"))
        val reader = RuleSource(SourceNetwork, js)
        suspend fun failure(entry: Source) =
            runCatching { reader.search(entry, "海 A&B", 2) }.exceptionOrNull() as SourceError
        val error = failure(required)
        assertEquals(Problem.AUTH, error.problem)
        assertEquals("${base}s/%E6%B5%B7%20A%26B?page=2", required.browserSearch(error))
        assertFalse(SourceNetwork.signedIn(required))
        for (url in
            listOf(
                "https://other.example/s/book",
                "http://books.example/s/book",
                "${base}s/book?token=test",
            )) {
            assertNull(required.browserSearch(SourceError(Problem.AUTH, searchUrl = url)))
        }
        val post =
            required.copy(
                config =
                    JSONObject(required.config)
                        .put("searchUrl", """/find,{"method":"POST","body":"q={{key}}"}""")
                        .toString()
            )
        assertNull(failure(post).searchUrl)
        assertNull(basic.browserSearch(SourceError(Problem.AUTH, searchUrl = "${base}s/book")))
    }

    @Test
    fun sameOriginCookiesRespectPathsExpiryAndIsolation() {
        val host = base.toHttpUrl()
        val url = host.resolve("/book/1")!!
        val jar = SourceCookies(host)
        val cookie = Cookie.parse(url, "sid=test; Secure; HttpOnly; Path=/book")!!
        jar.saveFromResponse(url, listOf(cookie))
        assertEquals(listOf(cookie), jar.loadForRequest(url))
        assertTrue(SourceCookies(host).loadForRequest(url).isEmpty())
        for (other in
            listOf(
                "https://books.example:444/book",
                "https://cdn.books.example/book",
                "https://books.example/other",
            )) {
            assertTrue(jar.loadForRequest(other.toHttpUrl()).isEmpty())
        }
        jar.saveFromResponse(url, listOf(Cookie.parse(url, "sid=deleted; Max-Age=0; Path=/book")!!))
        assertFalse(jar.contains("sid"))
    }

    @Test
    fun explicitAuthIsValidatedAndSecretsAreNotImported() {
        assertEquals("basic", basic.auth?.str("type"))
        assertTrue(basic.subscription.isEmpty())
        val json = JSONObject(form)
        json.getJSONObject("auth").put("password", "not-a-setting")
        assertFalse(source(json.toString()).config.contains("not-a-setting"))
        for (bad in
            listOf("//other.example/login", "https://other.example", "/\\other.example/login")) {
            json.getJSONObject("auth").put("path", bad)
            assertThrows(SourceError::class.java) { source(json.toString()) }
        }
        json.getJSONObject("auth").put("path", "/login")
        json.put("searchUrl", "@js:result")
        assertThrows(SourceError::class.java) { source(json.toString()) }
        for (key in listOf("email", "password", "token")) {
            val unsafe = JSONObject(form)
            unsafe.getJSONObject("auth").getJSONObject("fields").put(key, "fixed")
            assertThrows(SourceError::class.java) { source(unsafe.toString()) }
        }
    }

    @Test
    fun loginTemplatesRequireAnExplicitSiteAndNoAnonymousTraffic() {
        val template = JSONObject(form).put("baseUrl", "https://fixture.invalid/")
        template.getJSONObject("auth").put("userOrigin", true)
        val entry = source(template.toString())
        assertTrue(entry.needsOrigin)
        assertFalse(entry.auth!!.optBoolean("optional"))
        assertEquals(
            Problem.AUTH,
            assertThrows(SourceError::class.java) {
                    runBlocking { SourceNetwork.load(Query(entry.base, source = entry)) }
                }
                .problem,
        )
        for (address in
            listOf(
                "http://example.org/",
                "https://example.org/path",
                "https://example.org/path?ts=1234",
                "https://fixture.invalid/",
                "https://user@example.org/",
                "https://127.0.0.1/",
            )) {
            assertThrows(SourceError::class.java) { entry.withOrigin(address) }
        }
        val configured = entry.withOrigin("https://example.org")
        assertEquals("https://example.org/", configured.base)
        assertEquals(configured, entry.withOrigin("https://example.org/?ts=1234#home"))
        assertEquals(
            "https://example.org:444/",
            entry.withOrigin("https://example.org:444/?id=3").base,
        )
        assertEquals(entry.id, configured.id)
        assertFalse(configured.needsOrigin)
        assertThrows(SourceError::class.java) { source(template.put("baseUrl", base).toString()) }
    }

    @Test
    fun templateDefaultUsesTheSameOriginChecksAsManualEntry() {
        val template = JSONObject(form).put("baseUrl", "https://fixture.invalid/")
        val auth = template.getJSONObject("auth").put("userOrigin", true)
        val id = source(template.toString()).id
        for (bad in
            listOf(
                "http://example.org",
                "https://127.0.0.1",
                "https://example.org/#frag",
                "https://example.org/?id=3",
                "https://example.org/login",
                "https://user@example.org/",
                "https://fixture.invalid/",
            )) {
            auth.put("defaultOrigin", bad)
            assertThrows(SourceError::class.java) { source(template.toString()) }
        }
        auth.put("defaultOrigin", "https://example.org")
        val entry = source(template.toString())
        assertEquals(id, entry.id)
        assertEquals("https://example.org/", entry.defaultOrigin)
        assertTrue(entry.needsOrigin)
    }

    @Test
    fun successfulBasicAuthIsBoundToItsOriginAndRejectedCredentialsFail() {
        fun client(status: Int) =
            OkHttpClient.Builder()
                .followRedirects(false)
                .addInterceptor { chain ->
                    val request = chain.request()
                    if (request.method == "POST") {
                        val fields = request.body as FormBody
                        assertEquals("test+user", fields.value(0))
                        assertEquals("test&pass", fields.value(1))
                        assertEquals("/login", request.url.encodedPath)
                        val options =
                            (2 until fields.size).associate { fields.name(it) to fields.value(it) }
                        assertEquals(mapOf("action" to "login", "returnUrl" to base), options)
                        assertNull(request.url.query)
                    }
                    Response.Builder()
                        .request(request)
                        .code(status)
                        .message("test")
                        .protocol(Protocol.HTTP_1_1)
                        .body("".toResponseBody())
                        .build()
                }
                .build()
        val session = SourceSession(basic, client(200), "test", "test")
        assertNotNull(session.forUrl(base.toHttpUrl()))
        assertNull(session.forUrl("https://other.example/".toHttpUrl()))
        assertNull(session.forUrl("https://books.example:8080/".toHttpUrl()))
        for (status in listOf(401, 403, 200, 302)) {
            // A successful response or a redirect alone cannot confirm a form login.
            val error =
                assertThrows(SourceError::class.java) {
                    if (status == 401) SourceSession(basic, client(status), "test", "test")
                    else SourceSession(web, client(status), "test+user", "test&pass")
                }
            assertEquals(Problem.AUTH, error.problem)
            assertEquals(status, error.status)
        }
        assertEquals(
            Problem.AUTH,
            assertThrows(SourceError::class.java) {
                    runBlocking { SourceNetwork.load(Query(basic.base, source = basic)) }
                }
                .problem,
        )
    }

    private fun loginClient(requests: MutableList<Request>, reply: (Int) -> Pair<Int, String?>) =
        OkHttpClient.Builder()
            .followRedirects(false)
            .addInterceptor { chain ->
                val request = chain.request()
                requests.add(request)
                val (status, location) = reply(requests.size)
                Response.Builder()
                    .request(request)
                    .code(status)
                    .message("fixture")
                    .protocol(Protocol.HTTP_1_1)
                    .apply { if (location != null) header("Location", location) }
                    .body(
                        (if (status == 503) "<title>Checking your browser</title>" else "")
                            .toResponseBody()
                    )
                    .build()
            }
            .build()

    @Test
    fun formRedirectConfirmsOnlyAfterSameSiteGetWithoutReplayingTheForm() {
        val first =
            Request.Builder()
                .url("${base}login")
                .post(FormBody.Builder().add("field", "fixture").build())
                .build()
        for (status in 301..303) {
            val seen = mutableListOf<Request>()
            val client =
                loginClient(seen) {
                    when (it) {
                        1 -> status to "/books/step"
                        2 -> 302 to "../?ts=0612#ignored"
                        else -> 200 to null
                    }
                }
            client.confirmSourceLogin(first) { seen.size == 3 }
            assertEquals(listOf("POST", "GET", "GET"), seen.map { it.method })
            assertEquals("${base}?ts=0612", seen.last().url.toString())
            assertTrue(seen.drop(1).all { it.body == null && it.headers.size == 0 })
            seen.clear()
            client.confirmSourceLogin(first) { true }
            assertEquals(1, seen.size)
        }
    }

    @Test
    fun loginNeverFollowsUnsafeRedirectsOrResubmitsAfter307Or308() {
        for ((code, location) in
            listOf(
                301 to null,
                301 to "",
                301 to "http://books.example/",
                301 to "https://user@books.example/",
                301 to "https://127.0.0.1/",
                301 to "/?password=test",
                301 to "//other.example/",
                302 to "https://books.example:444/",
                307 to "/next",
                308 to "/next",
            )) {
            val seen = mutableListOf<Request>()
            val error =
                assertThrows(SourceError::class.java) {
                    SourceSession(web, loginClient(seen) { code to location }, "fixture", "fixture")
                }
            assertEquals(1, seen.size)
            assertEquals(code, error.status)
            assertEquals(
                if (location == "//other.example/" || code == 302) Problem.LOGIN_SITE
                else Problem.AUTH,
                error.problem,
            )
            assertNull(error.searchUrl)
        }
        val seen = mutableListOf<Request>()
        assertThrows(SourceError::class.java) {
            SourceSession(basic, loginClient(seen) { 301 to "/next" }, "fixture", "fixture")
        }
        assertEquals(1, seen.size)
    }

    @Test
    fun loginStopsOnLoopsDenialOrChallengeAndRequiresPositiveConfirmation() {
        fun checkFailure(
            count: Int,
            problem: Problem,
            status: Int,
            next: (Int) -> Pair<Int, String?>,
        ) {
            val seen = mutableListOf<Request>()
            val client = loginClient(seen) { if (it == 1) 301 to "/step" else next(it) }
            val failure =
                assertThrows(SourceError::class.java) {
                    SourceSession(web, client, "fixture", "fixture")
                }
            assertEquals(count, seen.size)
            assertEquals(1, seen.count { it.method == "POST" })
            assertEquals(problem, failure.problem)
            assertEquals(status, failure.status)
        }
        checkFailure(2, Problem.AUTH, 301) { 200 to null }
        checkFailure(2, Problem.AUTH, 403) { 403 to null }
        checkFailure(2, Problem.VERIFY, 503) { 503 to null }
        checkFailure(2, Problem.AUTH, 301) { 301 to "/step" }
        checkFailure(4, Problem.AUTH, 302) { 302 to "/step/$it" }
        checkFailure(2, Problem.LOGIN_SITE, 302) { 302 to "https://other.example/" }
    }

    @Test
    fun websiteCardAndDetailResolveOnlySupportedDownloads() = runBlocking {
        val e = engine { q ->
            assertEquals(web, q.source)
            when (q.url) {
                "${base}s/A%20B?page=1" ->
                    """<article href="/book/1" download="/dl/1" extension="EPUB">
                    <div slot="title">One</div><div slot="author">Author</div></article>
                    <article href="/book/2" extension="mobi" title="Two"></article>
                    <article href="/book/3" download="/dl/3" extension="pdf" title="Three"></article>"""
                "${base}book/2" -> """<a href="/dl/2">Download</a>"""
                else -> error(q.url)
            }
        }
        val hits = e.search(web, "A B")
        assertEquals(listOf("One", "Two"), hits.map { it.title })
        assertEquals("Author", hits.first().author)
        assertEquals("epub", e.details(hits.first()).hit.fileFormat)
        assertEquals("${base}dl/2", e.details(hits.last()).hit.url)
        assertEquals("mobi", e.details(hits.last()).hit.fileFormat)
    }

    @Test
    fun immediateRefreshIsBoundedAndSameOrigin() {
        fun next(content: String) =
            downloadRefresh(
                base,
                """<meta http-equiv="Refresh" content="$content">""".byteInputStream(),
            )
        assertEquals("${base}title.epub?file=1", next("0; URL=/title.epub?file=1"))
        for (bad in
            listOf(
                "0; url=https://other.example/",
                "5; url=/login",
                "0; url=/",
                "0; url=javascript:void(0)",
            )) {
            assertThrows(SourceError::class.java) { next(bad) }
        }
    }

    @Test
    fun importedRulesResolveVolumesAndChapterFallback() = runBlocking {
        val source =
            source(
                """{
            "name":"Local", "baseUrl":"$base", "filterLocal":true, "searchUrl":"/index",
            "ruleSearch":{"bookList":"@css:a","name":"text","author":"previousFont","bookUrl":"href"},
            "ruleBookInfo":{"downloadUrl":"@css:a@href","tocUrl":"@css:main@data-index"},
            "ruleToc":{"lineList":"pre@text"},"ruleContent":{"content":"pre@text"}
        }"""
            )
        val e = engine { q ->
            assertEquals(source, q.source)
            when (q.url.removePrefix(base)) {
                "index" -> """<font>作者</font><br><a href="/1">書一</a><a href="/2">書二</a>"""
                "1" -> """<a href="01.epub"></a><a href="02.epub"></a>"""
                "2" -> """<main data-index="/chapter/{{index}}"></main>"""
                "chapter/0" -> "<pre>第一章\n\uFEFF第二章</pre>"
                "chapter/2" -> "<pre>內容</pre>"
                else -> error(q.url)
            }
        }
        val hits = e.search(source, "作者")
        assertEquals(listOf("書一", "書二"), hits.map { it.title })
        assertEquals(
            listOf("01.epub", "02.epub"),
            e.details(hits.first()).volumes.map { it.url.substringAfterLast('/') },
        )
        val chapters = e.details(hits.last()).chapters
        assertEquals(listOf("第一章", "第二章"), chapters.map { it.title })
        assertEquals("內容", e.chapter(source, chapters.last()).text)
    }
}
