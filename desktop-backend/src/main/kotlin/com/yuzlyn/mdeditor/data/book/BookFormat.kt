package com.yuzlyn.mdeditor.data.book

import java.io.File
import java.io.RandomAccessFile

/**
 * 可以**原生阅读**的电子书格式。
 *
 * 这里和 `data.importer.ImportFormat` 是两件事：那边是“导入成 Markdown 笔记”， 这边是“原样排版读出来”。电子书不该被拆成纯文字——书里的目录、注释、
 * 图片、CSS 排版都是内容的一部分，转成 Markdown 等于把它们全丢了。
 */
enum class BookFormat(
    val id: String,
    val label: String,
    val extensions: List<String>,
    val mimeTypes: List<String>,
) {
    EPUB("epub", "EPUB", listOf("epub"), listOf("application/epub+zip")),
    MOBI("mobi", "MOBI", listOf("mobi", "prc"), listOf("application/x-mobipocket-ebook")),
    AZW3("azw3", "AZW3", listOf("azw3", "azw"), listOf("application/vnd.amazon.ebook")),
    FB2("fb2", "FB2", listOf("fb2"), listOf("application/x-fictionbook+xml", "text/xml"));

    companion object {
        fun fromFileName(name: String?): BookFormat? {
            val extension = name?.substringAfterLast('.', "")?.lowercase() ?: return null
            if (extension.isEmpty()) return null
            return entries.firstOrNull { extension in it.extensions }
        }

        fun fromId(id: String?): BookFormat? =
            id?.takeIf { it.isNotBlank() }?.let { value -> entries.firstOrNull { it.id == value } }

        /**
         * 依档头判断格式，认不得就回 null。
         *
         * 用户手上的电子书常常没有副档名（云端硬盘转存、聊天软件下载）， 只靠档名会整批漏掉，所以导入前一定要问一次档头。
         */
        fun sniff(file: File): BookFormat? {
            if (!file.isFile) return null
            return runCatching {
                    RandomAccessFile(file, "r").use { raf ->
                        val head = ByteArray(80)
                        val read = raf.read(head)
                        if (read < 8) return null
                        // ZIP：EPUB 一定是 ZIP，但 ZIP 不一定是 EPUB，稍后还要看 container.xml。
                        if (head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte())
                            return EPUB
                        // PalmDB："BOOKMOBI" / "TEXtREAd" 位于 60。
                        if (read >= 68) {
                            val type = String(head, 60, 8, Charsets.US_ASCII)
                            if (type == "BOOKMOBI" || type == "TEXtREAd") {
                                // MOBI 与 AZW3 是同一个容器，靠 record 0 的文件版本分辨：
                                // KF8（AZW3）版本号 ≥ 8，另外复合档的 EXTH 会带 boundary。
                                return sniffPalmDb(raf)
                            }
                        }
                        // FB2 是 XML 文字档。
                        val text =
                            String(head, 0, read, Charsets.UTF_8)
                                .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                                .lowercase()
                        if (text.startsWith("<?xml") || text.startsWith("<fictionbook")) {
                            if (
                                String(head, 0, read, Charsets.UTF_8).contains("FictionBook", true)
                            ) {
                                return FB2
                            }
                        }
                        null
                    }
                }
                .getOrNull()
        }

        /**
         * 只看开头几十个字节的判断，给“还没落地成文件”的 Uri 用。
         *
         * 分不出 MOBI 与 AZW3 没关系——两者共用同一个容器，[MobiBook] 自己会看 版本号决定走 MOBI6 还是 KF8。这里只需要回答“这是不是书”。
         */
        fun sniffHead(head: ByteArray): BookFormat? {
            if (head.size < 8) return null
            if (head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()) {
                // PK 不等于 EPUB：DOCX／XLSX／ODT 也都是 zip。标准 EPUB 的第一个
                // 条目固定是不压缩的 `mimetype`，内容 `application/epub+zip` 会落在
                // 前 80 个字节内；没有这个字符串就当“不是书”，交给导入器处理。
                // 少了这道检查，.docx 会被丢进阅读器，用户只看到“不是 EPUB”。
                val zipHead = String(head, 0, head.size, Charsets.US_ASCII)
                return if (zipHead.contains("application/epub+zip", ignoreCase = true)) {
                    EPUB
                } else {
                    null
                }
            }
            if (head.size >= 68) {
                val type = String(head, 60, 8, Charsets.US_ASCII)
                if (type == "BOOKMOBI" || type == "TEXtREAd") return MOBI
            }
            val text =
                String(head, 0, head.size, Charsets.UTF_8)
                    .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            if (text.startsWith("<?xml", true) && text.contains("FictionBook", true)) return FB2
            return null
        }

        /** 读 PalmDB 的 record 0，看 MOBI header 的版本号与 EXTH boundary。 */
        private fun sniffPalmDb(raf: RandomAccessFile): BookFormat {
            val header = ByteArray(78)
            raf.seek(0)
            if (raf.read(header) < 78) return MOBI
            val recordCount = u16(header, 76)
            if (recordCount <= 0) return MOBI
            val offsetBytes = ByteArray(4)
            raf.seek(78)
            if (raf.read(offsetBytes) < 4) return MOBI
            val firstRecord = u32(offsetBytes, 0)
            if (firstRecord <= 0) return MOBI
            val record = ByteArray(300)
            raf.seek(firstRecord.toLong())
            val read = raf.read(record)
            if (read < 40) return MOBI
            if (String(record, 16, 4, Charsets.US_ASCII) != "MOBI") return MOBI
            val version = u32(record, 36)
            if (version >= 8) return AZW3
            return MOBI
        }

        private fun u16(bytes: ByteArray, offset: Int): Int {
            if (offset + 2 > bytes.size) return 0
            return ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
        }

        private fun u32(bytes: ByteArray, offset: Int): Int {
            if (offset + 4 > bytes.size) return 0
            return ((bytes[offset].toInt() and 0xFF) shl 24) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
                (bytes[offset + 3].toInt() and 0xFF)
        }

        /** 文件选择器的 MIME 清单；最后补上“所有文件”，避免某些 provider 把少见格式滤掉。 */
        val pickerMimeTypes: Array<String> =
            (entries.flatMap { it.mimeTypes } + "*/*").distinct().toTypedArray()
    }
}
