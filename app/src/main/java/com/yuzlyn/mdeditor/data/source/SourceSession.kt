package com.yuzlyn.mdeditor.data.source

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

internal fun HttpUrl.origin() = newBuilder().encodedPath("/").query(null).fragment(null).build()

// Only explicitly declared, non-scripted rules can request a sign-in. Never interpret
// a subscription's loginUrl / header as a credential or executable login script.
internal fun JSONObject.copyAuth(input: JSONObject, base: String) {
    if (!input.has("auth")) return
    val auth = input.optJSONObject("auth") ?: fail(Problem.RULE)
    val type = auth.str("type")
    val normalized = JSONObject().put("type", type)
    when (type) {
        "basic" -> Unit
        "form" -> {
            val path = auth.str("path")
            if (
                !path.startsWith('/') ||
                    resolve(base, path).toHttpUrl().origin() != base.toHttpUrl().origin()
            )
                fail(Problem.ADDRESS)
            normalized.put("path", path)
            for (field in listOf("usernameField", "passwordField", "sessionCookie")) {
                val name = auth.str(field)
                if (!name.matches(Regex("[A-Za-z0-9_.-]{1,80}"))) fail(Problem.RULE)
                normalized.put(field, name)
            }
            if (auth.str("usernameField") == auth.str("passwordField")) fail(Problem.RULE)
            if (auth.optBoolean("userOrigin")) {
                // The placeholder identifies the template even after a local site change.
                if (
                    !base.toHttpUrl().host.endsWith(".invalid") ||
                        base.toHttpUrl() != base.toHttpUrl().origin()
                )
                    fail(Problem.ADDRESS)
                normalized.put("userOrigin", true)
                if (auth.has("defaultOrigin"))
                    normalized.put("defaultOrigin", siteOrigin(auth.str("defaultOrigin")))
            } else if (auth.optBoolean("optional")) normalized.put("optional", true)
            // Public form options only. Credentials always come from the sign-in page.
            if (auth.has("fields")) {
                val fields = auth.optJSONObject("fields") ?: fail(Problem.RULE)
                if (fields.length() > 16) fail(Problem.LIMIT)
                val safe = JSONObject()
                for (name in fields.keys()) {
                    if (
                        !name.matches(Regex("[A-Za-z0-9_.-]{1,64}")) ||
                            name in listOf(auth.str("usernameField"), auth.str("passwordField")) ||
                            Regex("(?i)password|cookie|token|secret|authorization")
                                .containsMatchIn(name)
                    )
                        fail(Problem.RULE)
                    val value = fields.opt(name) as? String ?: fail(Problem.RULE)
                    if (value != "{{origin}}" && !value.matches(Regex("[A-Za-z0-9_.-]{0,64}")))
                        fail(Problem.RULE)
                    safe.put(name, value)
                }
                normalized.put("fields", safe)
            }
        }
        else -> fail(Problem.RULE)
    }
    put("auth", normalized)
    if (toString().let { Rules.JS.containsMatchIn(it) }) fail(Problem.RULE)
}

/** One in-memory jar per source. Reject cookies even on sibling hosts and non-default ports. */
internal class SourceCookies(private val origin: HttpUrl) : CookieJar {
    private val cookies = mutableListOf<Cookie>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (url.origin() != origin) return
        for (cookie in cookies) {
            this.cookies.removeAll {
                it.name == cookie.name && it.path == cookie.path && it.domain == cookie.domain
            }
            if (cookie.expiresAt > System.currentTimeMillis() && this.cookies.size < 64)
                this.cookies.add(cookie)
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (url.origin() != origin) return emptyList()
        cookies.removeAll { it.expiresAt <= System.currentTimeMillis() }
        return cookies.filter { it.matches(url) }.sortedByDescending { it.path.length }
    }

    @Synchronized
    fun contains(name: String) =
        cookies.any {
            it.name == name && it.value.isNotEmpty() && it.expiresAt > System.currentTimeMillis()
        }
}

internal class SourceSession(
    val source: Source,
    client: OkHttpClient,
    account: String,
    password: String,
) {
    private val origin = source.base.toHttpUrl().origin()
    private val auth = source.auth ?: fail(Problem.RULE)
    private val cookies = SourceCookies(origin)
    private val basic = auth.str("type") == "basic"
    val valid
        get() = basic || cookies.contains(auth.str("sessionCookie"))

    private val signed =
        client
            .newBuilder()
            .cookieJar(cookies)
            .apply {
                followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                if (basic) {
                    if (':' in account) fail(Problem.AUTH)
                    val header = Credentials.basic(account, password, Charsets.UTF_8)
                    addInterceptor { chain ->
                        val request = chain.request()
                        if (request.url.origin() != origin) fail(Problem.ADDRESS)
                        chain.proceed(request.newBuilder().header("Authorization", header).build())
                    }
                }
            }
            .build()

    init {
        if (!source.enabled || source.scripted) fail(Problem.DISABLED)
        if (source.needsOrigin) fail(Problem.ADDRESS)
        val request = Request.Builder()
        if (basic) request.url(source.base)
        else {
            val endpoint = resolve(source.base, auth.str("path")).toHttpUrl()
            if (endpoint.origin() != origin) fail(Problem.ADDRESS)
            val body =
                FormBody.Builder()
                    .add(auth.str("usernameField"), account)
                    .add(auth.str("passwordField"), password)
            auth.optJSONObject("fields")?.let { fields ->
                for (name in fields.keys()) {
                    val value = fields.getString(name)
                    body.add(name, if (value == "{{origin}}") origin.toString() else value)
                }
            }
            request.url(endpoint).post(body.build())
        }
        signed.confirmSourceLogin(request.build()) { valid }
    }

    fun forUrl(url: HttpUrl): OkHttpClient? = signed.takeIf { url.origin() == origin && valid }
}

// A site may confirm the form on the landing page. Never replay the POST, forward
// Basic auth, or expose a redirect URL to the browser, error messages or storage.
internal fun OkHttpClient.confirmSourceLogin(first: Request, confirmed: () -> Boolean) {
    val form = first.method == "POST"
    val visited = mutableSetOf<HttpUrl>()
    var request = first
    var firstRedirect: Int? = null
    while (true) {
        request =
            newCall(request).execute().use { response ->
                response.checkSourceChallenge()
                if (response.code == 401 || response.code == 403)
                    throw SourceError(Problem.AUTH, response.code)
                if (!response.isSuccessful && (!form || !response.isRedirect))
                    throw SourceError(Problem.NETWORK, response.code)
                if (confirmed()) return
                if (!response.isRedirect)
                    throw SourceError(Problem.AUTH, firstRedirect ?: response.code)

                val stopped = SourceError(Problem.AUTH, response.code)
                if (visited.size >= 3 || response.code !in 301..303 && request.method == "POST")
                    throw stopped
                val location =
                    response.header("Location")?.takeIf { it.isNotBlank() } ?: throw stopped
                val next =
                    try {
                        resolve(request.url.toString(), location).toHttpUrl()
                    } catch (_: SourceError) {
                        throw stopped
                    }
                if (next.origin() != first.url.origin())
                    throw SourceError(Problem.LOGIN_SITE, response.code)
                // Permit a public timestamp but never copy arbitrary form parameters into a GET.
                val query = next.encodedQuery.orEmpty()
                if (query.isNotEmpty() && !query.matches(Regex("ts=[0-9]{1,16}"))) throw stopped
                if (!visited.add(next)) throw stopped
                if (firstRedirect == null) firstRedirect = response.code
                Request.Builder().url(next).get().build()
            }
    }
}
