package com.yuzlyn.mdeditor.data.source

import com.yuzlyn.mdeditor.data.book.Xml
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup

internal const val MB = 1024 * 1024

internal enum class Problem {
    ADDRESS,
    FORMAT,
    LIMIT,
    VERIFY,
    DNS,
    TIMEOUT,
    TLS,
    NETWORK,
    RULE,
    SCRIPT,
    EMPTY,
    DISABLED,
    STORAGE,
    AUTH,
    LOGIN_SITE,
    NOT_BOOK,
}

internal class SourceError(
    val problem: Problem,
    val status: Int? = null,
    val searchUrl: String? = null,
) : Exception(problem.name)

internal fun fail(problem: Problem): Nothing = throw SourceError(problem)

// 只檢查回應開頭，保留正文給書源解析器，避免把一般的 503 誤判成驗證頁。
internal fun okhttp3.Response.checkSourceChallenge() {
    if (code !in listOf(200, 403, 429, 503, 513) || isRedirect) return
    if (
        header("cf-mitigated").equals("challenge", true) ||
            (body?.contentType()?.let { it.subtype.contains("html") } != false &&
                verificationTitle.containsMatchIn(peekBody(8192).string()))
    ) {
        throw SourceError(Problem.VERIFY, code)
    }
}

private val verificationTitle =
    Regex(
        """(?i)<title[^>]*>\s*(?:checking your browser|verifying your browser|just a moment\.{3}|請驗證您是人類|正在驗證您的瀏覽器|请验证您是人类|正在验证您的浏览器)"""
    )

internal fun resolve(base: String, link: String): String {
    val url =
        link.trim().toHttpUrlOrNull()
            ?: base.toHttpUrlOrNull()?.resolve(link.trim())
            ?: fail(Problem.ADDRESS)
    if (
        !url.isHttps ||
            url.username.isNotEmpty() ||
            url.password.isNotEmpty() ||
            isPrivateNetworkLiteral(url.host) ||
            url.toString().length > 8192
    )
        fail(Problem.ADDRESS)
    return url.newBuilder().fragment(null).build().toString()
}

internal fun InputStream.copyBounded(out: OutputStream, limit: Int) {
    val buffer = ByteArray(16384)
    var remaining = limit
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        remaining -= count
        if (remaining < 0) fail(Problem.LIMIT)
        out.write(buffer, 0, count)
    }
}

internal data class Page(val url: String, val text: String)

internal data class Query(
    val url: String,
    val body: String? = null,
    val agent: String = "",
    val source: Source? = null,
)

internal fun interface Fetch {
    suspend fun load(query: Query): Page
}

// Some download pages send an immediate HTML refresh instead of HTTP 302.
// Only follow a single same-origin HTTPS destination. Never run page scripts.
internal fun downloadRefresh(url: String, input: InputStream): String {
    val out = ByteArrayOutputStream()
    input.copyBounded(out, MB)
    val page = Jsoup.parse(out.toString("UTF-8"), url)
    val content =
        page.selectFirst("head meta[http-equiv=refresh]")?.attr("content") ?: fail(Problem.NOT_BOOK)
    val link =
        Regex("""(?i)^\s*0\s*;\s*url\s*=\s*(.+)$""")
            .matchEntire(content)
            ?.groupValues
            ?.get(1)
            ?.trim()
            ?.trim('\'', '"') ?: fail(Problem.NOT_BOOK)
    val target = resolve(url, link)
    if (target == url || target.toHttpUrl().origin() != url.toHttpUrl().origin())
        fail(Problem.NOT_BOOK)
    return target
}

/** All traffic uses the same network guard. Subscriptions always use the anonymous client. */
internal object SourceNetwork : Fetch {
    private val client =
        OkHttpClient.Builder()
            .guardPrivateNetwork()
            .proxy(Proxy.NO_PROXY)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()

    private fun OkHttpClient.forFiles() =
        newBuilder().callTimeout(5, TimeUnit.MINUTES).readTimeout(30, TimeUnit.SECONDS).build()

    private val files = client.forFiles()
    private val sessions = ConcurrentHashMap<String, SourceSession>()

    fun signedIn(source: Source) =
        sessions[source.id]?.let {
            it.source.copy(priority = source.priority) == source && it.valid
        } == true

    suspend fun signIn(source: Source, account: String, password: String) {
        val session =
            runInterruptible(Dispatchers.IO) { SourceSession(source, client, account, password) }
        sessions[source.id] = session
    }

    fun signOut(source: Source) {
        sessions.remove(source.id)
    }

    suspend fun <T> read(
        query: Query,
        file: Boolean = false,
        consume: (String, InputStream, String?) -> T,
    ): T =
        runInterruptible(Dispatchers.IO) {
            var url = resolve("", query.url)
            var post = query.body
            val source = query.source
            val auth = source?.auth
            val session =
                source
                    ?.let { sessions[it.id] }
                    ?.takeIf {
                        it.source.copy(priority = source?.priority ?: false) == source && it.valid
                    }
            if (auth != null && !auth.optBoolean("optional") && session == null) fail(Problem.AUTH)
            var refreshed = false
            var allowSession = true
            repeat(5) {
                val request = Request.Builder().url(url)
                if (query.agent.isNotBlank()) request.header("User-Agent", query.agent)
                post?.let {
                    request.post(
                        it.toRequestBody("application/x-www-form-urlencoded".toMediaType())
                    )
                }
                val signed =
                    if (
                        allowSession && session != null && sessions[session.source.id] === session
                    ) {
                        session.forUrl(url.toHttpUrl())
                    } else null
                // A redirect away from the origin permanently drops auth for this chain.
                if (signed == null) allowSession = false
                val transport =
                    when {
                        !file -> signed ?: client
                        signed == null -> files
                        else -> signed.forFiles()
                    }
                transport.newCall(request.build()).execute().use { response ->
                    if (!file || !response.isSuccessful) response.checkSourceChallenge()
                    if (response.isRedirect) {
                        url = resolve(url, response.header("Location") ?: fail(Problem.ADDRESS))
                        // Never forward a search POST body to a redirect target.
                        post = null
                    } else {
                        if (
                            response.code == 401 &&
                                auth != null &&
                                url.toHttpUrl().origin() == source.base.toHttpUrl().origin()
                        ) {
                            if (session != null) sessions.remove(source.id, session)
                            fail(Problem.AUTH)
                        }
                        if (!response.isSuccessful)
                            throw SourceError(Problem.NETWORK, response.code)
                        val body = response.body ?: fail(Problem.EMPTY)
                        if (
                            file &&
                                body.contentType()?.subtype in listOf("html", "json", "xhtml+xml")
                        ) {
                            if (refreshed) fail(Problem.NOT_BOOK)
                            url = downloadRefresh(url, body.byteStream())
                            refreshed = true
                            return@repeat
                        }
                        return@runInterruptible consume(
                            url,
                            body.byteStream(),
                            body.contentType()?.charset()?.name(),
                        )
                    }
                }
            }
            fail(Problem.NETWORK)
        }

    override suspend fun load(query: Query) =
        read(query) { url, input, encoding ->
            val out = ByteArrayOutputStream()
            input.copyBounded(out, 3 * MB)
            Page(
                url,
                if (encoding != null) out.toString(encoding) else Xml.decode(out.toByteArray()),
            )
        }
}
