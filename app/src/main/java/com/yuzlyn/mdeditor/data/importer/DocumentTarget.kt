package com.yuzlyn.mdeditor.data.importer

import android.content.Context
import android.net.Uri
import com.yuzlyn.mdeditor.data.book.BookFormat
import com.yuzlyn.mdeditor.data.book.BookOpener

/** 檔名優先，避免聊天軟體把 Markdown 標成 text/plain，或把所有 ZIP 都當作 EPUB。 */
internal sealed interface DocumentTarget {
    data class Book(val name: String) : DocumentTarget

    data object Pdf : DocumentTarget

    data object Word : DocumentTarget

    data object Note : DocumentTarget
}

internal fun documentTarget(
    displayName: String?,
    path: String?,
    mimeType: String?,
    readHead: () -> ByteArray,
): DocumentTarget {
    val name = displayName?.trim()?.takeIf { it.isNotEmpty() }
    val leaf = path?.substringAfterLast('/')?.substringAfterLast(':')?.takeIf { it.isNotBlank() }
    for (candidate in listOfNotNull(name, leaf)) {
        if (BookFormat.fromFileName(candidate) != null) return DocumentTarget.Book(candidate)
        when (ImportFormat.fromFileName(candidate)) {
            ImportFormat.PDF -> return DocumentTarget.Pdf
            ImportFormat.DOCX -> return DocumentTarget.Word
            null -> Unit
            else -> return DocumentTarget.Note
        }
    }
    fun book(format: BookFormat) =
        DocumentTarget.Book("${name ?: leaf ?: "untitled"}.${format.extensions.first()}")
    val mime = mimeType?.substringBefore(';')?.trim()?.lowercase()
    if (mime == "application/pdf" || mime == "application/x-pdf") return DocumentTarget.Pdf
    if (mime in ImportFormat.DOCX.mimeTypes) return DocumentTarget.Word
    if (mime in ImportFormat.MARKDOWN.mimeTypes || mime in ImportFormat.HTML.mimeTypes)
        return DocumentTarget.Note
    BookFormat.entries
        .firstOrNull { mime in it.mimeTypes && mime != "text/xml" }
        ?.let {
            return book(it)
        }
    val head = readHead()
    BookFormat.sniffHead(head)?.let {
        return book(it)
    }
    return when {
        DocumentImporter.isPdf(head) -> DocumentTarget.Pdf
        DocxReader.looksLikeDocx(head) -> DocumentTarget.Word
        DocumentImporter.looksLikeHtml(head) -> DocumentTarget.Note
        head.isNotEmpty() &&
            (0.toByte() !in head ||
                head.take(2) in listOf(listOf<Byte>(-1, -2), listOf<Byte>(-2, -1))) ->
            book(BookFormat.TXT)
        else -> throw IllegalArgumentException()
    }
}

internal fun resolveDocument(
    context: Context,
    uri: Uri,
    intentType: String? = null,
    displayName: String? = BookOpener.queryDisplayName(context, uri),
): DocumentTarget {
    val resolver = context.contentResolver
    val mime =
        intentType?.takeUnless { it == "*/*" || it == "application/octet-stream" }
            ?: runCatching { resolver.getType(uri) }.getOrNull()
    return documentTarget(displayName, uri.lastPathSegment, mime) {
        requireNotNull(resolver.openInputStream(uri)).use { input ->
            val head = ByteArray(1024)
            var size = 0
            while (size < head.size) {
                val count = input.read(head, size, head.size - size)
                if (count <= 0) break
                size += count
            }
            head.copyOf(size)
        }
    }
}

/** 保留 PDF 原檔名。僅有 MIME 或檔頭可辨識時，補上供書庫及分享使用的副檔名。 */
internal fun resolveShelfName(context: Context, uri: Uri): String {
    val displayName = BookOpener.queryDisplayName(context, uri)
    return when (val target = resolveDocument(context, uri, displayName = displayName)) {
        is DocumentTarget.Book -> target.name
        DocumentTarget.Pdf -> {
            val name =
                displayName?.trim()?.takeIf { it.isNotEmpty() }
                    ?: uri.lastPathSegment?.substringAfterLast('/')
                    ?: "PDF"
            if (name.endsWith(".pdf", true)) name else "$name.pdf"
        }
        else -> throw IllegalArgumentException()
    }
}
