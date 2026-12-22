package com.yuzlyn.mdeditor.data.book

import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isRegularFile

/**
 * 把本机文件变成可随机读取的 [Book]。
 *
 * 手机版要把 `content://` 先复制到快取再开；桌面版的书本来就在磁盘上， 所以这里只剩“按档名或档头分派给对应解析器”。
 */
object BookOpener {

    fun open(path: Path, displayName: String? = null): Book {
        if (!path.isRegularFile()) throw BookException(BookError.FILE_NOT_FOUND)
        return open(path.toFile(), displayName ?: path.fileName?.toString())
    }

    fun open(file: File, displayName: String? = null): Book {
        if (!file.isFile) throw BookException(BookError.FILE_NOT_FOUND)
        val name = displayName?.takeIf { it.isNotBlank() } ?: file.name
        val format = BookFormat.fromFileName(name) ?: BookFormat.sniff(file)
        return when (format) {
            BookFormat.EPUB -> EpubBook.open(file)
            BookFormat.MOBI,
            BookFormat.AZW3 -> MobiBook.open(file)
            BookFormat.FB2 -> Fb2Book.open(file)
            null ->
                when {
                    // 档名不可信时看档头；ZIP 也可能不是 EPUB。
                    EpubBook.isZip(file) -> EpubBook.open(file)
                    else -> throw BookException(BookError.UNKNOWN_FORMAT)
                }
        }
    }

    /**
     * 看档头判断是不是书。
     *
     * 只用来回答“要不要开阅读器”，所以只读前 80 个字节、不落地。 用户手上的书常常没有副档名，只看档名会整批漏掉。
     */
    fun sniff(path: Path): BookFormat? = sniff(path.toFile())

    fun sniff(file: File): BookFormat? =
        runCatching {
                Files.newInputStream(file.toPath()).use { stream ->
                    val head = ByteArray(80)
                    var read = 0
                    while (read < head.size) {
                        val count = stream.read(head, read, head.size - read)
                        if (count <= 0) break
                        read += count
                    }
                    BookFormat.sniffHead(head.copyOf(read))
                }
            }
            .getOrNull()

    /** 文件是不是电子书（用在“开启文件”时决定走阅读器还是笔记导入）。 */
    fun looksLikeBook(path: Path): Boolean =
        BookFormat.fromFileName(path.fileName?.toString()) != null || sniff(path) != null
}
