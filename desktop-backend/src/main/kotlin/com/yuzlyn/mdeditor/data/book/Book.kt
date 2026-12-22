package com.yuzlyn.mdeditor.data.book

import java.io.Closeable
import java.util.Locale

/** 书的诠释资料；缺的字段一律给 null，UI 自己决定怎么收尾。 */
data class BookMetadata(
    val title: String,
    val author: String? = null,
    val language: String? = null,
    val publisher: String? = null,
    val description: String? = null,
    val format: BookFormat,
)

/** 目录的一项。`chapter` 是线性阅读序号，不是原始文件序号。 */
data class TocEntry(
    val title: String,
    val chapter: Int,
    val depth: Int = 0,
    /** 章内锚点（EPUB 的 `#id`、KF8 的 `kindle:pos` 偏移），没有就是 null。 */
    val anchor: String? = null,
)

/** 一章的内容。`basePath` 是这一章在书里的所在目录，用来解析相对路径。 */
class ChapterContent(val html: String, val basePath: String)

/** 一包资源（图片、CSS、字体）。 */
class BookResource(val bytes: ByteArray, val mime: String)

/**
 * 开书失败的种类。
 *
 * 资料层只负责说“哪一种错”，句子交给界面按语言组——以前这里直接塞中文， 切成英文法文时阅读器就跳出一句中文，看起来像没翻译完。
 */
enum class BookError {
    /** 档名与档头都认不出来。 */
    UNKNOWN_FORMAT,
    INVALID_PATH,
    FILE_NOT_FOUND,
    /** 开得了但读不到，多半是授权失效。 */
    FILE_UNREADABLE,
    FILE_EMPTY,
    FILE_TOO_SMALL,
    NOT_EPUB,
    NOT_MOBI,
    NOT_FB2,
    /** EPUB 的 container.xml 没指定 OPF。 */
    EPUB_NO_ROOTFILE,
    EPUB_OPF_UNREADABLE,
    /** 解析成功但没有可读章节。 */
    NO_CONTENT,
    CHAPTER_NOT_FOUND,
    CHAPTER_UNREADABLE,
    DRM_PROTECTED,
    /** 记录表、索引、压缩表彼此对不上，通常是文件下载不完整或被改过。 */
    CORRUPT_STRUCTURE,
    UNSUPPORTED_COMPRESSION,
    PARSE_FAILED,
    OPEN_FAILED,
}

/**
 * 解析或开启书籍失败。
 *
 * [detail] 只放语言中立的技术细节（路径、章节序号、压缩编号）， 界面会把它放在括号里接在译文后面；不要往这里塞句子。
 */
class BookException(val error: BookError, val detail: String? = null, cause: Throwable? = null) :
    Exception(
        buildString {
            append(error.name)
            if (detail != null) append(" (").append(detail).append(')')
        },
        cause,
    )

/**
 * 一本可以读的书。
 *
 * 设计上刻意不把整本书读进内存：章节与资源都是**按需**取， 一本 200MB 的漫画 EPUB 也只会占用当前章节的量。
 *
 * 资源用“key”当识别码而不是文件路径，因为两种容器的最底层完全不同： EPUB 是 ZIP 内的相对路径，AZW3 是 `kindle:embed:0001` 这种记录编号。
 * 呼叫端不该知道这些差异，只要把 [resolveHref] 的结果原样丢给 [readResource] 就好。
 */
interface Book : Closeable {

    val metadata: BookMetadata

    /** 线性阅读顺序的章节数。 */
    val chapterCount: Int

    val toc: List<TocEntry>

    /** 翻页方向：`ltr` 或 `rtl`。直排中文书常是 `rtl`。 */
    val readingDirection: String

    /** 取出第 [index] 章的原始标记（EPUB 是 XHTML，MOBI 是 HTML）。 */
    suspend fun readChapter(index: Int): ChapterContent

    /** 把章节内的相对连结解析成资源 key。 解析不出来（外部网址、邮件连结、空的锚点）就回 null。 */
    fun resolveHref(basePath: String, href: String): String?

    /** 这个 key 是不是另一章的正文？是就回章节序号，用来实现章节之间的跳转。 */
    fun chapterOfResource(key: String): Int?

    /** 读一个资源；找不到回 null。 */
    suspend fun readResource(key: String): BookResource?

    /** 封面图（原始字节），没有回 null。 */
    suspend fun cover(): ByteArray?
}

/** XML／HTML 的共用小工具。书里的标记不保证合法，所以全部走宽容解析。 */
internal object Xml {

    /** 把一个标签的所有属性抓成 map；属性名忽略命名空间前缀。 */
    fun attrs(tag: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        TAG_ATTR.findAll(tag).forEach { match ->
            val name = match.groupValues[1].substringAfter(':').lowercase(Locale.ROOT)
            val value = match.groupValues[2].ifEmpty { match.groupValues[3] }
            result[name] = unescape(value)
        }
        return result
    }

    private val TAG_ATTR = Regex("""([\w:.-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")

    fun unescape(text: String): String {
        if (text.indexOf('&') < 0) return text
        val builder = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            val amp = text.indexOf('&', index)
            if (amp < 0) {
                builder.append(text, index, text.length)
                break
            }
            builder.append(text, index, amp)
            val end = text.indexOf(';', amp)
            if (end < 0 || end - amp > 10) {
                builder.append('&')
                index = amp + 1
                continue
            }
            val entity = text.substring(amp + 1, end)
            val decoded = decodeEntity(entity)
            if (decoded == null) {
                builder.append(text, amp, end + 1)
            } else {
                builder.append(decoded)
            }
            index = end + 1
        }
        return builder.toString()
    }

    private fun decodeEntity(entity: String): String? =
        when {
            entity.equals("amp", true) -> "&"
            entity.equals("lt", true) -> "<"
            entity.equals("gt", true) -> ">"
            entity.equals("quot", true) -> "\""
            entity.equals("apos", true) -> "'"
            entity.equals("nbsp", true) -> "\u00A0"
            entity.startsWith("#x", true) || entity.startsWith("#X", true) ->
                entity.drop(2).toIntOrNull(16)?.let(::codePoint)
            entity.startsWith("#") -> entity.drop(1).toIntOrNull()?.let(::codePoint)
            else -> null
        }

    private fun codePoint(value: Int): String? =
        runCatching { String(Character.toChars(value)) }.getOrNull()

    /** 去掉标签，留下纯文字（目录标题、描述这类场合用）。 */
    fun textOf(html: String): String =
        unescape(html.replace(Regex("""(?s)<[^>]*>"""), " ")).replace(Regex("""\s+"""), " ").trim()

    fun attr(tag: String, name: String): String? = attrs(tag)[name.lowercase(Locale.ROOT)]

    /** 读 XML 宣告或 `<meta charset>` 指定的编码；认不得回 null。 */
    fun charsetOf(bytes: ByteArray): java.nio.charset.Charset? {
        if (
            bytes.size >= 3 &&
                bytes[0] == 0xEF.toByte() &&
                bytes[1] == 0xBB.toByte() &&
                bytes[2] == 0xBF.toByte()
        ) {
            return Charsets.UTF_8
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return Charsets.UTF_16BE
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return Charsets.UTF_16LE
        }
        val head = String(bytes, 0, minOf(bytes.size, 1024), Charsets.ISO_8859_1)
        val declared = DECL.find(head)?.groupValues?.get(1) ?: META.find(head)?.groupValues?.get(1)
        if (declared.isNullOrBlank()) return null
        return runCatching { java.nio.charset.Charset.forName(declared.trim()) }.getOrNull()
    }

    private val DECL = Regex("""(?i)encoding\s*=\s*["']([\w.:-]+)["']""")
    private val META = Regex("""(?i)<meta[^>]+charset\s*=\s*["']?([\w.:-]+)""")

    /** 字节 → 字符串：先看宣告，再看 UTF-8 是否解得开，最后退回 GBK。 */
    fun decode(bytes: ByteArray): String {
        charsetOf(bytes)?.let { charset ->
            return runCatching { String(bytes, charset) }
                .getOrDefault("")
                .ifBlank { String(bytes, Charsets.UTF_8) }
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        if (!utf8.contains('\uFFFD')) return utf8
        return runCatching { String(bytes, java.nio.charset.Charset.forName("GBK")) }
            .getOrDefault(utf8)
    }
}

/** 让 `#fragment` 这种纯锚点保持原样：交给 WebView 自己卷动，不必绕一圈。 */
internal fun isPureAnchor(href: String): Boolean = href.isEmpty() || href.startsWith("#")

/** 外部链接（http/https/mailto）不进阅读器，交给系统处理。 */
internal fun isExternal(href: String): Boolean =
    href.startsWith("http://", true) ||
        href.startsWith("https://", true) ||
        href.startsWith("mailto:", true) ||
        href.startsWith("tel:", true)

/** 依副档名给 MIME；书里的 manifest 常常不写，猜错会让图片显示不出来。 */
internal fun mimeOfPath(path: String): String =
    when (path.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "jpg",
        "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        "svg" -> "image/svg+xml"
        "css" -> "text/css"
        "xhtml",
        "html",
        "htm" -> "application/xhtml+xml"
        "ncx" -> "application/x-dtbncx+xml"
        "opf" -> "application/oebps-package+xml"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "mp3" -> "audio/mpeg"
        "mp4" -> "video/mp4"
        "js" -> "text/javascript"
        "xml" -> "application/xml"
        else -> "application/octet-stream"
    }

/** 用档头补 MIME：AZW3 的资源没有附档名，只能看魔数。 */
internal fun sniffMime(bytes: ByteArray): String? {
    if (bytes.size < 4) return null
    fun at(index: Int) = bytes[index].toInt() and 0xFF
    return when {
        at(0) == 0xFF && at(1) == 0xD8 -> "image/jpeg"
        at(0) == 0x89 && at(1) == 0x50 && at(2) == 0x4E && at(3) == 0x47 -> "image/png"
        at(0) == 0x47 && at(1) == 0x49 && at(2) == 0x46 -> "image/gif"
        at(0) == 'B'.code && at(1) == 'M'.code -> "image/bmp"
        at(0) == 'R'.code && at(1) == 'I'.code && at(2) == 'F'.code && at(3) == 'F'.code ->
            if (bytes.size > 11 && at(8) == 'W'.code) "image/webp" else null
        at(0) == 0x00 && at(1) == 0x01 && at(2) == 0x00 && at(3) == 0x00 -> "font/ttf"
        at(0) == 'O'.code && at(1) == 'T'.code && at(2) == 'T'.code && at(3) == 'O'.code ->
            "font/otf"
        at(0) == 'w'.code && at(1) == 'O'.code && at(2) == 'F'.code -> "font/woff"
        at(0) == '<'.code -> "image/svg+xml"
        else -> null
    }
}
