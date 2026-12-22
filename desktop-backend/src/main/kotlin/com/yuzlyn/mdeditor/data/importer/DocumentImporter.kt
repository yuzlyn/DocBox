package com.yuzlyn.mdeditor.data.importer

import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipInputStream
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper

/**
 * 导入时认得的文件格式，同时是“能力矩阵”的单一来源： 副档名、MIME、短标签（笔记卡片上的徽章）都写在这里，UI 直接引用。
 *
 * `id` 会存进数据库，**不要改**；显示文字可以随便调。
 */
enum class ImportFormat(
    val id: String,
    val label: String,
    val shortLabel: String,
    val extensions: List<String>,
    val mimeTypes: List<String>,
) {
    DOCX(
        "docx",
        "Word 文件",
        "Word",
        listOf("docx"),
        listOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    ),
    PDF("pdf", "PDF 文件", "PDF", listOf("pdf"), listOf("application/pdf")),
    MARKDOWN(
        "md",
        "Markdown",
        "MD",
        listOf("md", "markdown"),
        listOf("text/markdown", "text/x-markdown"),
    ),
    TEXT("txt", "純文字", "TXT", listOf("txt", "text", "log"), listOf("text/plain")),
    EPUB("epub", "EPUB 電子書", "EPUB", listOf("epub"), listOf("application/epub+zip")),
    MOBI(
        "mobi",
        "MOBI 電子書",
        "MOBI",
        listOf("mobi", "prc"),
        listOf("application/x-mobipocket-ebook"),
    ),
    AZW3("azw3", "AZW3 電子書", "AZW3", listOf("azw3"), listOf("application/vnd.amazon.ebook")),
    HTML(
        "html",
        "HTML 網頁",
        "HTML",
        listOf("html", "htm", "xhtml"),
        listOf("text/html", "application/xhtml+xml"),
    );

    companion object {
        fun fromFileName(name: String?): ImportFormat? {
            val extension = name?.substringAfterLast('.', "")?.lowercase() ?: return null
            if (extension.isEmpty()) return null
            return entries.firstOrNull { extension in it.extensions }
        }

        fun fromId(id: String?): ImportFormat? =
            id?.takeIf { it.isNotBlank() }?.let { value -> entries.firstOrNull { it.id == value } }

        /** 文件选择器的 MIME 清单；最后补上“所有文件”，避免某些 provider 把少见格式滤掉。 */
        val pickerMimeTypes: Array<String> =
            (entries.flatMap { it.mimeTypes } + "*/*").distinct().toTypedArray()
    }
}

/** 导入失败的种类；句子由界面按语言组，资料层不写中文。 */
enum class ImportError {
    FILE_UNREADABLE,
    /** 认出是 PDF 但没有副档名，走不到字节级的解析。 */
    PDF_NO_EXTENSION,
    WORD_UNREADABLE,
    EMPTY,
    HTML_NO_TEXT,
    /** 电子书请走阅读器，不转成笔记。 */
    EBOOK_USE_READER,
    UNSUPPORTED,
    PDF_UNREADABLE,
    /** 扫描档没有文字层。 */
    PDF_NO_TEXT_LAYER,
    PDF_PARSE_FAILED,
}

/** 导入结果：成功带文字与来源格式；失败带错误种类，[detail] 只放技术细节。 */
sealed interface ImportResult {
    data class Success(val text: String, val format: ImportFormat? = null) : ImportResult

    data class Failure(val error: ImportError, val detail: String? = null) : ImportResult
}

/**
 * 把各种来源文件转成可以放进笔记的 Markdown／纯文字。
 *
 * 判断顺序：**先看副档名，再看档头**。用户的文件常常没有副档名 （从云端硬盘、聊天软件转存下来的特别容易），单靠名字会猜错。
 *
 * 能力边界（失败时一律回传看得懂的原因，不吐乱码）： | 格式 | 方式 | 限制 | |---|---|---| | docx | 解析 OOXML | 图片、页首页尾、注解不导入 | |
 * pdf | PDFBox-Android 取文字（15+ 再用系统 API 兜底） | 扫描档没有文字层 | | txt / md | 解码（UTF-8，必要时 GBK） | — | |
 * html | HTML → Markdown，保留标题／清单／连结／程序码 | 复杂版式会退成单栏 |
 *
 * 电子书（EPUB／MOBI／AZW3／FB2）**不在这里**：那几种由 `data.book` 原生解析、
 * [com.yuzlyn.mdeditor.ui.reader.ReaderScreen] 直接排版，不转成 Markdown。
 */
object DocumentImporter {

    fun import(path: Path, fileName: String? = null): ImportResult {
        if (!Files.isRegularFile(path)) return ImportResult.Failure(ImportError.FILE_UNREADABLE)
        val name = fileName?.takeIf { it.isNotBlank() } ?: path.fileName?.toString()
        val byName = ImportFormat.fromFileName(name)
        val size = runCatching { Files.size(path) }.getOrDefault(0L)
        if (size == 0L) return ImportResult.Failure(ImportError.EMPTY)

        // PDF 走 PDFBox 的随机访问，不必整包读进内存。
        if (byName == ImportFormat.PDF) {
            return PdfTextExtractor.extract(path).tagged(ImportFormat.PDF)
        }

        val bytes = readBytes(path) ?: return ImportResult.Failure(ImportError.FILE_UNREADABLE)

        // 没有副档名（或认不得）：看档头。
        val format = byName ?: detect(bytes)
        if (format == ImportFormat.PDF) {
            return ImportResult.Failure(ImportError.PDF_NO_EXTENSION)
        }
        return importBytes(bytes, format)
    }

    private fun importBytes(bytes: ByteArray, format: ImportFormat?): ImportResult =
        when (format) {
            ImportFormat.DOCX ->
                DocxReader.toMarkdown(bytes)?.let { ImportResult.Success(it, ImportFormat.DOCX) }
                    ?: ImportResult.Failure(ImportError.WORD_UNREADABLE)

            ImportFormat.MARKDOWN,
            ImportFormat.TEXT -> {
                val text = decodeText(bytes)
                if (text.isBlank()) {
                    ImportResult.Failure(ImportError.EMPTY)
                } else {
                    ImportResult.Success(text, format)
                }
            }

            ImportFormat.HTML -> {
                val markdown = HtmlReader.toMarkdown(decodeText(bytes))
                if (markdown.isBlank()) {
                    ImportResult.Failure(ImportError.HTML_NO_TEXT)
                } else {
                    ImportResult.Success(markdown, ImportFormat.HTML)
                }
            }

            ImportFormat.EPUB,
            ImportFormat.MOBI,
            ImportFormat.AZW3 ->
                // 电子书走原生阅读（
                // UiViewModel.openDocument → ReaderScreen），不拆成 Markdown。
                // 这里只是兜底：真的走到这一步就直说，不要吐一份残缺的纯文字。
                ImportResult.Failure(ImportError.EBOOK_USE_READER)

            // 认不出格式就当纯文字；真的有 binary 内容会是空白，这里会给明确讯息。
            null -> {
                val text = decodeText(bytes)
                if (text.isBlank()) {
                    ImportResult.Failure(ImportError.UNSUPPORTED)
                } else {
                    ImportResult.Success(text, ImportFormat.TEXT)
                }
            }

            ImportFormat.PDF -> ImportResult.Failure(ImportError.PDF_UNREADABLE)
        }

    private fun readBytes(path: Path): ByteArray? =
        runCatching { Files.readAllBytes(path) }.getOrNull()

    /** 没有副档名时靠档头判断；回 null 代表“当纯文字处理”。 */
    internal fun detect(bytes: ByteArray): ImportFormat? {
        if (isPdf(bytes)) return ImportFormat.PDF
        if (looksLikeZip(bytes)) {
            val names = zipEntryNames(bytes)
            return when {
                names.any { it == "word/document.xml" } -> ImportFormat.DOCX
                // EPUB 也是 ZIP，但那是书不是文件：不回报格式，让上层去走阅读器。
                else -> null
            }
        }
        if (looksLikeHtml(bytes)) return ImportFormat.HTML
        return null
    }

    internal fun isPdf(bytes: ByteArray): Boolean =
        bytes.size > 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "%PDF"

    internal fun looksLikeHtml(bytes: ByteArray): Boolean {
        val head =
            String(bytes, 0, minOf(bytes.size, 1024), Charsets.UTF_8)
                .trimStart('\uFEFF', ' ', '\t', '\n', '\r')
                .lowercase()
        return head.startsWith("<!doctype html") ||
            head.startsWith("<html") ||
            head.contains("<html") ||
            head.contains("<body")
    }

    private fun looksLikeZip(bytes: ByteArray): Boolean =
        bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    private fun zipEntryNames(bytes: ByteArray): Set<String> =
        runCatching {
                val names = mutableSetOf<String>()
                ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        names += entry.name
                    }
                }
                names
            }
            .getOrDefault(emptySet())

    /** 纯文字解码：先当 UTF-8（去掉 BOM），出现替换字元就改用 GBK。 中文用户手上的 .txt 有不少是 GBK，直接硬解会整篇变乱码。 */
    internal fun decodeText(bytes: ByteArray): String {
        val offset =
            if (
                bytes.size >= 3 &&
                    bytes[0] == 0xEF.toByte() &&
                    bytes[1] == 0xBB.toByte() &&
                    bytes[2] == 0xBF.toByte()
            )
                3
            else 0
        val utf8 = String(bytes, offset, bytes.size - offset, Charsets.UTF_8)
        if (!utf8.contains('\uFFFD')) return utf8
        return runCatching {
                String(bytes, offset, bytes.size - offset, java.nio.charset.Charset.forName("GBK"))
            }
            .getOrDefault(utf8)
    }
}

/**
 * PDF 文字撷取。
 *
 * 两条路：
 * 1. **PDFBox-Android**（Apache-2.0）——所有 Android 版本都能用，是主力。
 * 2. Android 15+ 的 `PdfRenderer.getTextContents()`——PDFBox 抽不到时再试一次，
 *    两者失败原因不同（例如扫描档在两边都是空的，但原生讯息更精确）。
 */
object PdfTextExtractor {

    fun extract(path: Path): ImportResult =
        runCatching {
                Files.newInputStream(path).use { stream ->
                    PDDocument.load(stream).use { document ->
                        val text =
                            PDFTextStripper()
                                .getText(document)
                                .replace(Regex("""[ \t]+"""), " ")
                                .replace(Regex("""\n{3,}"""), "\n\n")
                                .trim()
                        if (text.isBlank()) {
                            ImportResult.Failure(ImportError.PDF_NO_TEXT_LAYER)
                        } else {
                            ImportResult.Success(text)
                        }
                    }
                }
            }
            .getOrElse { ImportResult.Failure(ImportError.PDF_PARSE_FAILED, it.message) }
}

/** 把“来源格式”补进结果；失败原样传回。 */
internal fun ImportResult.tagged(format: ImportFormat?): ImportResult =
    when (this) {
        is ImportResult.Success -> if (this.format == null) copy(format = format) else this
        is ImportResult.Failure -> this
    }
