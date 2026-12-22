package com.yuzlyn.mdeditor.data.book

import java.util.Base64

/**
 * 书内资源在阅读器 URL 空间里的位置。
 *
 * 为什么要把 key 编码：EPUB 的路径带中文、空格、`#`、`?`，AZW3 的 key 是 `embed:0001:image/jpeg` 这种带冒号的字符串。直接塞进 URL 会因为各家
 * WebView 对百分号编码的处理不一致而 404，改用 base64url 之后字元集只剩 `[A-Za-z0-9_-]`， 没有编码歧义。
 */
object ReaderPaths {

    /** WebViewAssetLoader 注册的虚拟主机。 */
    const val HOST = "appassets.androidplatform.net"

    /** 注册在该主机下的路径前缀。 */
    const val PREFIX = "/reader/"

    const val ORIGIN = "https://$HOST"

    fun chapter(index: Int): String = "${PREFIX}chapter/$index"

    fun absoluteResource(key: String): String = "${PREFIX}raw/${encode(key)}"

    /**
     * 用户导入的字体。
     *
     * 不放在 `raw/` 底下：那一条走的是“书里的资源”（ZIP 内部），字体在 `filesDir/fonts`，来源不同，分开才不会有人以为要把它塞进 EPUB。
     */
    fun fontFile(fileName: String): String = "${PREFIX}font/${encode(fileName)}"

    fun encode(key: String): String = base64UrlEncode(key.toByteArray(Charsets.UTF_8))

    fun decode(token: String): String? =
        runCatching { String(base64UrlDecode(token), Charsets.UTF_8) }.getOrNull()

    /**
     * 去掉 `/reader/` 前缀。
     *
     * WebView 给的是完整路径（`/reader/raw/xxx`），单元测试与内部呼叫用相对路径 （`raw/xxx`）；这里两种都收，两边才不会各说各话。
     */
    private fun relative(path: String): String {
        val trimmed = path.trimStart('/')
        val prefix = PREFIX.trim('/') + "/"
        return if (trimmed.startsWith(prefix)) trimmed.removePrefix(prefix) else trimmed
    }

    /** 从 `reader/raw/<token>` 取出资源 key。 */
    fun resourceKeyFromPath(path: String): String? {
        val trimmed = relative(path)
        if (!trimmed.startsWith("raw/")) return null
        return decode(trimmed.removePrefix("raw/").substringBefore('/'))
    }

    /** 从 `reader/font/<token>` 取出字体档名。 */
    fun fontNameFromPath(path: String): String? {
        val trimmed = relative(path)
        if (!trimmed.startsWith("font/")) return null
        return decode(trimmed.removePrefix("font/").substringBefore('/'))
    }

    /** 从 `reader/chapter/<n>` 取出章节序号。 */
    fun chapterFromPath(path: String): Int? {
        val trimmed = relative(path)
        if (!trimmed.startsWith("chapter/")) return null
        return trimmed.removePrefix("chapter/").substringBefore('/').toIntOrNull()
    }

    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    fun base64UrlEncode(bytes: ByteArray): String = encoder.encodeToString(bytes)

    fun base64UrlDecode(text: String): ByteArray = decoder.decode(text)
}
