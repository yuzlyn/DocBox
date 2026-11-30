package com.yuzlyn.mdeditor.data.dictionary

import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream

/**
 * StarDict 辭書（`.ifo` + `.idx` + `.dict`／`.dict.dz`）的讀取器。
 *
 * 為什麼要支援它：這是免費辭書最大的現成生態——ECDICT、FreeDict、漢德辭典、
 * 各種語言對照表都同時發佈 StarDict 版。使用者從上游下載下來就是這三個檔案，
 * 不支援這一種，前面做的 JSON／TSV／CEDICT 匯入就只覆蓋得到一半的來源。
 *
 * 三個檔案的分工（全部由 `ifo` 開頭描述）：
 * - `.ifo`：純文字描述檔，`bookname`、`wordcount`、`sametypesequence` 都在這裡；
 * - `.idx`：排序後的索引，每筆是「詞（\0）+ 4 或 8 byte 位移 + 4 byte 長度」；
 * - `.dict`：資料本體，依索引的位移去切；`.dict.dz` 是同一份內容的 dictzip
 *   （gzip 的變體，多了隨機存取用的 block 表）。
 *
 * 這裡只回資料，不碰 SAF、不寫 App 目錄；解密、解壓到暫存檔由呼叫端準備。
 */
internal object StarDictReader {

    /** dictzip 解開後的暫存檔上限；再大就不該在手機上一次吃進來。 */
    const val MAX_UNCOMPRESSED_BYTES = 192L * 1024 * 1024

    /** 單一詞頭的上限。StarDict 的詞頭都很短，超過這個長度一定是索引壞了。 */
    private const val MAX_WORD_BYTES = 1024

    /** 單一資料塊的上限：擋掉索引裡被寫壞的巨大長度。 */
    private const val MAX_BLOCK_BYTES = 8 * 1024 * 1024

    /** 一條釋義的字元上限。與其他解析器一致，避免某條超長條目把詞庫包撐大。 */
    private const val MAX_DEFINITION_CHARS = 4000

    /**
     * `sametypesequence` 為空時，每個欄位前面都有一個型別位元組；
     * 這一份清單用來跳過我們不想要的二進位欄位（發音檔、圖片、資源列表）。
     */
    private const val BINARY_TYPES = "WPXr"

    /**
     * `.ifo` 裡真正會用到的欄位。
     *
     * [sameTypeSequence] 是關鍵：有值代表每個資料塊的欄位順序固定、而且**不寫型別位元組**；
     * 沒值就得逐個欄位讀型別位元組。兩種都存在的現實，靠這一個欄位決定走哪條路。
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
        // 少了 idxoffsetbits 的檔案一律是 32 位元；寫成 64 卻標錯的檔案很少，
        // 真的遇到時 [parse] 會因為位移超出檔案長度而回報 UNREADABLE，不會靜默讀錯。
        return Header(name, count, same, if (bits == 64) 64 else 32)
    }

    /**
     * 讀完整本辭書。
     *
     * @param dictFile `.dict`，或已經解壓好的 `.dict`；`.dict.dz` 請先呼叫 [unpackDict]。
     * @param workDir 解壓 dictzip 時放暫存檔的目錄（呼叫端負責整個目錄的清理）。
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
     * dictzip 其實是合法的 gzip：多出來的隨機存取表放在 FEXTRA 欄位裡，
     * 標準的 `GZIPInputStream` 會跳過它、照樣解出完整內容。
     *
     * 沒有直接用「邊解邊查」：`GZIPInputStream` 不支援 seek，而索引是亂序取用的。
     * 先解到暫存檔，後面就能照位移直接讀；代價是匯入期間多佔一份磁碟空間。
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

    /** `.idx` 的逐筆回呼；位移與長度都是大端。 */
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
        // 32 位元：詞 + 4 + 4；64 位元：詞 + 8 + 4。詞長不定，只能一筆一筆往前推。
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
     * 把一個資料塊拆成欄位。
     *
     * 有 `sametypesequence` 時欄位順序固定、不帶型別位元組；沒有時每個欄位前面
     * 有一個型別位元組。兩種的共同點是：**除了最後一個欄位，其餘都以 NUL 結束**
     * （StarDict 沒有欄位長度欄位，這是它唯一能切開相鄰文字欄位的辦法）。
     * 因此一律「先找 NUL，找不到就把剩下的全算成這一個欄位」。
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
                    // 沒有分隔符：剩下的都屬於這個欄位，後面的型別只能放棄。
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
            // 音標：StarDict 用 `t`（國際音標）與 `y`（漢語拼音）分開存，
            // 兩種都放到方括號裡，跟 ECDICT／CEDICT 的釋義同一個樣子。
            't', 'y' -> {
                val text = raw.trim()
                if (text.isEmpty()) return
                if (builder.isNotEmpty()) builder.append('\n')
                builder.append('[').append(text.trim('[', ']')).append(']')
            }

            // 純文字：不動內容，只把段落接起來。
            'm', 'l', 'n' -> {
                val text = raw.trim()
                if (text.isEmpty()) return
                if (builder.isNotEmpty()) builder.append('\n')
                builder.append(text)
            }

            // 標記語言：HTML（h）、Pango（g）、XDXF（x）、金山詞霸（k）都是標籤包文字，
            // 去掉標籤、還原實體就是可讀的釋義；留著標籤只會在面板上印出一堆角括號。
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
     * 去掉標籤、還原常見實體。
     *
     * 刻意不引入 HTML 解析器：詞條是片段、不是完整文件，這裡只需要
     * 「標籤丟掉、換行留住、實體解開」，多一個依賴換不到什麼。
     *
     * 塊級標籤（`div`／`p`／`li`／`ol`…）開頭與結尾都要斷行，不能只斷結尾：
     * FreeDict 的條目是 `<div>英文釋義<div>中文</div></div>`，只斷結尾的話
     * 中文會黏在英文句尾變成「…of”.蜂」，兩種語言糊成一行，查詞時很難讀。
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
                        // 取出標籤名：`</div>`、`<div class="x">`、`<br/>` 都要認得。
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
                    // 實體名很少超過 8 個字元；找不到分號就當成一般的 & 字元。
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

    /** 表格儲存格只留一個空白，不然整張表會被拆成一行一欄。 */
    private val CELL_TAGS = setOf("td", "th")

    /** 這些標籤前後都要斷行；漏掉任何一個都會讓兩種語言黏在同一行。 */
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
