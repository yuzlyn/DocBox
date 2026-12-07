package com.yuzlyn.mdeditor.data.dictionary

import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream

/**
 * StarDict 辞书（`.ifo` + `.idx` + `.dict`／`.dict.dz`）的读取器。
 *
 * 为什么要支持它：这是免费辞书最大的现成生态——ECDICT、FreeDict、汉德辞典、
 * 各种语言对照表都同时发布 StarDict 版。用户从上游下载下来就是这三个文件，
 * 不支持这一种，前面做的 JSON／TSV／CEDICT 导入就只覆盖得到一半的来源。
 *
 * 三个文件的分工（全部由 `ifo` 开头描述）：
 * - `.ifo`：纯文字描述档，`bookname`、`wordcount`、`sametypesequence` 都在这里；
 * - `.idx`：排序后的索引，每笔是“词（\0）+ 4 或 8 byte 位移 + 4 byte 长度”；
 * - `.dict`：资料本体，依索引的位移去切；`.dict.dz` 是同一分内容的 dictzip
 *   （gzip 的变体，多了随机存取用的 block 表）。
 *
 * 这里只回资料，不碰 SAF、不写 App 目录；解密、解压到暂存档由呼叫端准备。
 */
internal object StarDictReader {

    /** dictzip 解开后的暂存档上限；再大就不该在手机上一次吃进来。 */
    const val MAX_UNCOMPRESSED_BYTES = 192L * 1024 * 1024

    /** 单一词头的上限。StarDict 的词头都很短，超过这个长度一定是索引坏了。 */
    private const val MAX_WORD_BYTES = 1024

    /** 单一资料块的上限：挡掉索引里被写坏的巨大长度。 */
    private const val MAX_BLOCK_BYTES = 8 * 1024 * 1024

    /** 一条释义的字元上限。与其他解析器一致，避免某条超长条目把词库包撑大。 */
    private const val MAX_DEFINITION_CHARS = 4000

    /**
     * `sametypesequence` 为空时，每个字段前面都有一个型别字节；
     * 这一份清单用来跳过我们不想要的二进制字段（发音档、图片、资源列表）。
     */
    private const val BINARY_TYPES = "WPXr"

    /**
     * `.ifo` 里真正会用到的字段。
     *
     * [sameTypeSequence] 是关键：有值代表每个资料块的字段顺序固定、而且**不写型别字节**；
     * 没值就得逐个字段读型别字节。两种都存在的现实，靠这一个字段决定走哪条路。
     */
    data class Header(
        val bookName: String?,
        val wordCount: Int,
        val sameTypeSequence: String,
        val offsetBits: Int
    )

    fun readHeader(ifo: File): Header {
        val text = try {
            ifo.readText(StandardCharsets.UTF_8)
        } catch (failure: Exception) {
            throw DictionaryException(DictionaryError.UNREADABLE, ifo.name)
        }
        var name: String? = null
        var count = 0
        var same = ""
        var bits = 32
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            val at = line.indexOf('=')
            if (at <= 0) return@forEach
            val key = line.substring(0, at).trim().lowercase()
            val value = line.substring(at + 1).trim()
            when (key) {
                "bookname" -> name = value.takeIf { it.isNotEmpty() }
                "wordcount" -> count = value.toIntOrNull() ?: 0
                "sametypesequence" -> same = value
                "idxoffsetbits" -> bits = value.toIntOrNull() ?: 32
            }
        }
        // 少了 idxoffsetbits 的文件一律是 32 位元；写成 64 却标错的文件很少，
        // 真的遇到时 [parse] 会因为位移超出文件长度而回报 UNREADABLE，不会静默读错。
        return Header(name, count, same, if (bits == 64) 64 else 32)
    }

    /**
     * 读完整本辞书。
     *
     * @param dictFile `.dict`，或已经解压好的 `.dict`；`.dict.dz` 请先呼叫 [unpackDict]。
     * @param workDir 解压 dictzip 时放暂存档的目录（呼叫端负责整个目录的清理）。
     */
    fun parse(ifo: File, idx: File, dictFile: File, workDir: File): Parsed {
        val header = readHeader(ifo)
        val dict = unpackDict(dictFile, workDir)
        val entries = ArrayList<DictionaryEntry>(minOf(header.wordCount, 4096).coerceAtLeast(16))
        try {
            RandomAccessFile(dict, "r").use { data ->
                val dataLength = data.length()
                readIndex(idx, header.offsetBits) { word, offset, size ->
                    if (entries.size >= DictionaryParser.MAX_ENTRIES) {
                        throw DictionaryException(DictionaryError.TOO_LARGE, idx.name)
                    }
                    if (size <= 0) return@readIndex
                    val length = size.coerceAtMost(MAX_BLOCK_BYTES.toLong())
                    if (offset < 0 || offset + length > dataLength) return@readIndex
                    val block = ByteArray(length.toInt())
                    data.seek(offset)
                    data.readFully(block)
                    val definition = decode(block, header.sameTypeSequence)
                    val head = word.trim()
                    if (head.isEmpty() || definition.isEmpty()) return@readIndex
                    entries += DictionaryEntry(
                        head,
                        definition.take(MAX_DEFINITION_CHARS)
                    )
                }
            }
        } catch (failure: DictionaryException) {
            throw failure
        } catch (failure: Exception) {
            throw DictionaryException(DictionaryError.UNREADABLE, dict.name)
        }
        if (entries.isEmpty()) throw DictionaryException(DictionaryError.NO_ENTRIES, ifo.name)
        return Parsed(header.bookName, entries)
    }

    data class Parsed(
        val name: String?,
        val entries: List<DictionaryEntry>
    )

    /**
     * dictzip 其实是合法的 gzip：多出来的随机存取表放在 FEXTRA 字段里，
     * 标准的 `GZIPInputStream` 会跳过它、照样解出完整内容。
     *
     * 没有直接用“边解边查”：`GZIPInputStream` 不支持 seek，而索引是乱序取用的。
     * 先解到暂存档，后面就能照位移直接读；代价是导入期间多占一份磁盘空间。
     */
    fun unpackDict(dictFile: File, workDir: File): File {
        if (!dictFile.name.endsWith(".dz", ignoreCase = true)) return dictFile
        workDir.mkdirs()
        val target = File(workDir, dictFile.name.removeSuffix(".dz") + ".unpacked")
        try {
            GZIPInputStream(dictFile.inputStream().buffered()).use { input ->
                target.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var written = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        written += read
                        if (written > MAX_UNCOMPRESSED_BYTES) {
                            throw DictionaryException(DictionaryError.TOO_LARGE, dictFile.name)
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
        } catch (failure: DictionaryException) {
            target.delete()
            throw failure
        } catch (failure: Exception) {
            target.delete()
            throw DictionaryException(DictionaryError.UNREADABLE, dictFile.name)
        }
        return target
    }

    /** `.idx` 的逐笔回呼；位移与长度都是大端。 */
    private inline fun readIndex(
        idx: File,
        offsetBits: Int,
        onEntry: (word: String, offset: Long, size: Long) -> Unit
    ) {
        val bytes = try {
            if (idx.name.endsWith(".gz", ignoreCase = true)) {
                GZIPInputStream(idx.inputStream().buffered()).use { it.readBytes() }
            } else {
                idx.readBytes()
            }
        } catch (failure: Exception) {
            throw DictionaryException(DictionaryError.UNREADABLE, idx.name)
        }
        if (bytes.isEmpty()) throw DictionaryException(DictionaryError.EMPTY, idx.name)
        // 32 位元：词 + 4 + 4；64 位元：词 + 8 + 4。词长不定，只能一笔一笔往前推。
        val offsetBytes = offsetBits / 8
        var at = 0
        while (at < bytes.size) {
            val end = indexOfNul(bytes, at)
            if (end < 0) break
            val wordLength = end - at
            if (wordLength <= 0 || wordLength > MAX_WORD_BYTES) {
                at = end + 1
                continue
            }
            val cursor = end + 1
            if (cursor + offsetBytes + 4 > bytes.size) break
            var offset = 0L
            for (i in 0 until offsetBytes) {
                offset = (offset shl 8) or (bytes[cursor + i].toLong() and 0xFF)
            }
            var size = 0L
            for (i in 0 until 4) {
                size = (size shl 8) or (bytes[cursor + offsetBytes + i].toLong() and 0xFF)
            }
            val word = String(bytes, at, wordLength, StandardCharsets.UTF_8)
            onEntry(word, offset, size)
            at = cursor + offsetBytes + 4
        }
    }

    private fun indexOfNul(bytes: ByteArray, from: Int): Int {
        var at = from
        while (at < bytes.size) {
            if (bytes[at] == 0.toByte()) return at
            at++
        }
        return -1
    }

    /**
     * 把一个资料块拆成字段。
     *
     * 有 `sametypesequence` 时字段顺序固定、不带型别字节；没有时每个字段前面
     * 有一个型别字节。两种的共同点是：**除了最后一个字段，其余都以 NUL 结束**
     * （StarDict 没有字段长度字段，这是它唯一能切开相邻文字字段的办法）。
     * 因此一律“先找 NUL，找不到就把剩下的全算成这一个字段”。
     */
    private fun decode(block: ByteArray, sameTypeSequence: String): String {
        val builder = StringBuilder()
        if (sameTypeSequence.isNotEmpty()) {
            var at = 0
            for (index in sameTypeSequence.indices) {
                if (at >= block.size) break
                val type = sameTypeSequence[index]
                val last = index == sameTypeSequence.lastIndex
                val end = if (last) block.size else indexOfNul(block, at)
                if (end < 0) {
                    // 没有分隔符：剩下的都属于这个字段，后面的型别只能放弃。
                    appendField(builder, type, block, at, block.size)
                    break
                }
                appendField(builder, type, block, at, end)
                at = end + 1
            }
        } else {
            var at = 0
            while (at < block.size) {
                val type = block[at].toInt().toChar()
                at++
                if (at >= block.size) break
                val end = indexOfNul(block, at)
                val stop = if (end < 0) block.size else end
                appendField(builder, type, block, at, stop)
                if (end < 0) break
                at = end + 1
            }
        }
        return builder.toString()
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
            .trim()
    }

    private fun appendField(builder: StringBuilder, type: Char, block: ByteArray, from: Int, to: Int) {
        if (type in BINARY_TYPES) return
        if (to <= from) return
        val raw = String(block, from, to - from, StandardCharsets.UTF_8)
        when (type) {
            // 音标：StarDict 用 `t`（国际音标）与 `y`（汉语拼音）分开存，
            // 两种都放到方括号里，跟 ECDICT／CEDICT 的释义同一个样子。
            't', 'y' -> {
                val text = raw.trim()
                if (text.isEmpty()) return
                if (builder.isNotEmpty()) builder.append('\n')
                builder.append('[').append(text.trim('[', ']')).append(']')
            }

            // 纯文字：不动内容，只把段落接起来。
            'm', 'l', 'n' -> {
                val text = raw.trim()
                if (text.isEmpty()) return
                if (builder.isNotEmpty()) builder.append('\n')
                builder.append(text)
            }

            // 标记语言：HTML（h）、Pango（g）、XDXF（x）、金山词霸（k）都是标签包文字，
            // 去掉标签、还原实体就是可读的释义；留着标签只会在面板上印出一堆角括号。
            'h', 'g', 'x', 'k' -> {
                val text = stripMarkup(raw)
                if (text.isEmpty()) return
                if (builder.isNotEmpty()) builder.append('\n')
                builder.append(text)
            }

            else -> {
                val text = raw.trim()
                if (text.isEmpty() || text.any { it.code < 0x20 && it != '\n' && it != '\t' }) return
                if (builder.isNotEmpty()) builder.append('\n')
                builder.append(text)
            }
        }
    }

    /**
     * 去掉标签、还原常见实体。
     *
     * 刻意不引入 HTML 解析器：词条是片段、不是完整文件，这里只需要
     * “标签丢掉、换行留住、实体解开”，多一个依赖换不到什么。
     *
     * 块级标签（`div`／`p`／`li`／`ol`…）开头与结尾都要断行，不能只断结尾：
     * FreeDict 的条目是 `<div>英文释义<div>中文</div></div>`，只断结尾的话
     * 中文会黏在英文句尾变成“…of”.蜂”，两种语言糊成一行，查词时很难读。
     */
    internal fun stripMarkup(raw: String): String {
        val out = StringBuilder(raw.length)
        var index = 0
        while (index < raw.length) {
            val c = raw[index]
            when {
                c == '<' -> {
                    val end = raw.indexOf('>', index)
                    if (end < 0) {
                        index = raw.length
                    } else {
                        val tag = raw.substring(index + 1, end).trim().lowercase()
                        // 取出标签名：`</div>`、`<div class="x">`、`<br/>` 都要认得。
                        val name = tag.removePrefix("/").takeWhile { it.isLetterOrDigit() }
                        when {
                            name == "br" -> out.append('\n')
                            name in CELL_TAGS -> out.append(' ')
                            name in BLOCK_TAGS -> out.append('\n')
                        }
                        index = end + 1
                    }
                }

                c == '&' -> {
                    val end = raw.indexOf(';', index)
                    // 实体名很少超过 8 个字元；找不到分号就当成一般的 & 字元。
                    if (end in (index + 1)..(index + 10)) {
                        val name = raw.substring(index + 1, end)
                        val decoded = decodeEntity(name)
                        if (decoded != null) {
                            out.append(decoded)
                            index = end + 1
                        } else {
                            out.append(c)
                            index++
                        }
                    } else {
                        out.append(c)
                        index++
                    }
                }

                else -> {
                    out.append(c)
                    index++
                }
            }
        }
        return out.toString()
            .replace("\r\n", "\n")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
            .trim()
    }

    /** 表格储存格只留一个空白，不然整张表会被拆成一行一栏。 */
    private val CELL_TAGS = setOf("td", "th")

    /** 这些标签前后都要断行；漏掉任何一个都会让两种语言黏在同一行。 */
    private val BLOCK_TAGS = setOf(
        "p", "div", "ol", "ul", "li", "tr", "table", "dl", "dt", "dd",
        "blockquote", "pre", "section", "article",
        "h1", "h2", "h3", "h4", "h5", "h6"
    )

    private fun decodeEntity(name: String): String? = when {
        name == "amp" -> "&"
        name == "lt" -> "<"
        name == "gt" -> ">"
        name == "quot" -> "\""
        name == "apos" -> "'"
        name == "nbsp" -> " "
        name.startsWith("#x", ignoreCase = true) ->
            name.substring(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }

        name.startsWith("#") ->
            name.substring(1).toIntOrNull()?.let { String(Character.toChars(it)) }

        else -> null
    }
}
