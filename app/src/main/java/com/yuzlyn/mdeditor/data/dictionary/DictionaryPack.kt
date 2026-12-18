package com.yuzlyn.mdeditor.data.dictionary

import java.io.Closeable
import java.io.DataInput
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

/**
 * 詞庫的二進位格式。
 *
 * 為什麼不存 JSON／TSV 原檔、每次都重新解析：查詞是「按一下就要有」的動作，
 * 一本十萬條的辭書重掃一次要幾十毫秒到上百毫秒，而且 GC 會跟著抖。
 * 這裡在匯入時排好序、寫成固定格式，查詢時只做 `log₂(n)` 次 seek + 讀一小段。
 *
 * 格式（全部大端）：
 * ```
 * "DXDC01"        6 bytes
 * version         int
 * kindLength      int
 * count           int
 * nameLength      int
 * kind            ASCII（"en-zh" 這種穩定 id，不是 enum ordinal）
 * name            UTF-8
 * offsets[count]  long × count   ← 每條記錄的絕對位移
 * records         依 key 遞增排序
 * ```
 * 每條記錄：`varint keyLen | key | varint headLen | headword | varint defLen | definition`。
 *
 * 為什麼排序存：二分查找不需要把整本辭書讀進記憶體，只有 header 的 offsets
 * 會進記憶體（十萬條約 800KB）。這也是「匯入 16MB 辭書不必先吃掉 16MB」的原因。
 *
 * kind 存字串而不是 enum 序號：序號會跟著程式碼裡的宣告順序跑，哪天在中間插入
 * 一種語言，舊辭書就會被讀成別的種類，而且沒有任何錯誤訊息。
 */
internal object DictionaryPack {

    private const val MAGIC = "DXDC01"
    private const val VERSION = 2
    private const val FIXED_HEADER = 6 + 4 + 4 + 4 + 4
    private const val MAX_COUNT = 2_000_000
    private const val MAX_NAME_BYTES = 8 * 1024

    /**
     * 寫出一本辭書。
     *
     * 先寫到呼叫端給的暫存檔，成功後才改名——匯入到一半斷電時，
     * 目錄裡不會留下一本「看起來有、查起來壞」的辭書。
     */
    fun write(
        dest: File,
        kind: DictionaryKind,
        name: String?,
        entries: List<DictionaryEntry>
    ) {
        val records = ArrayList<Record>(entries.size)
        entries.forEach { entry ->
            val key = DictionaryQuery.normalize(entry.headword)
            val definition = entry.definition.trim()
            if (key.isEmpty() || definition.isEmpty()) return@forEach
            records += Record(key, entry.headword.trim(), definition)
        }
        if (records.isEmpty()) throw DictionaryException(DictionaryError.NO_ENTRIES)
        // 同一個詞可能有多條釋義；以詞頭再排一次，輸出才是穩定的（重跑匯入不會亂序）。
        records.sortWith(compareBy({ it.key }, { it.headword }))

        val kindBytes = kind.id.toByteArray(StandardCharsets.US_ASCII)
        val nameBytes = (name?.take(120) ?: "").toByteArray(StandardCharsets.UTF_8)
        if (nameBytes.size > MAX_NAME_BYTES) throw DictionaryException(DictionaryError.TOO_LARGE)

        try {
            RandomAccessFile(dest, "rw").use { file ->
                file.setLength(0)
                file.write(MAGIC.toByteArray(StandardCharsets.US_ASCII))
                file.writeInt(VERSION)
                file.writeInt(kindBytes.size)
                file.writeInt(records.size)
                file.writeInt(nameBytes.size)
                file.write(kindBytes)
                file.write(nameBytes)
                val offsetsStart = FIXED_HEADER + kindBytes.size + nameBytes.size
                // 先把 offsets 的位置佔住，記錄寫完再回頭填；順序反過來就得先算完所有長度。
                file.write(ByteArray(records.size * 8))
                val offsets = LongArray(records.size)
                records.forEachIndexed { index, record ->
                    offsets[index] = file.filePointer
                    writeField(file, record.key)
                    writeField(file, record.headword)
                    writeField(file, record.definition)
                }
                file.seek(offsetsStart.toLong())
                offsets.forEach { file.writeLong(it) }
            }
        } catch (failure: DictionaryException) {
            throw failure
        } catch (failure: Exception) {
            throw DictionaryException(DictionaryError.STORE_FAILED, failure.javaClass.simpleName)
        }
    }

    /** 只讀 header；列表頁不必打開整本辭書。 */
    fun readInfo(file: File, id: String, builtin: Boolean): DictionaryInfo? {
        if (!file.isFile || file.length() < FIXED_HEADER) return null
        return try {
            RandomAccessFile(file, "r").use { input ->
                readHeader(input, id, builtin, file.length())
            }
        } catch (_: Exception) {
            // 壞檔就當不存在：列表少一本，總比整個詞庫頁打不開好。
            null
        }
    }

    /**
     * 直接從 assets 讀 header。
     *
     * 為什麼需要這條路：內建詞庫包合計八十幾 MB，若為了「列出有哪幾本」
     * 就先全部複製到 `filesDir`，使用者一打開詞庫頁就被吃掉等量儲存空間。
     * 這裡只讀前面幾十個位元組，展開延後到真正查那個語言時才做。
     *
     * [bytes] 拿不到（assets 沒有便宜的大小查詢），列表也不顯示它，填 0。
     */
    fun readInfo(input: InputStream, id: String, builtin: Boolean): DictionaryInfo? =
        try {
            DataInputStream(input).use { stream -> readHeader(stream, id, builtin, 0L) }
        } catch (_: Exception) {
            null
        }

    private fun readHeader(
        input: DataInput,
        id: String,
        builtin: Boolean,
        bytes: Long
    ): DictionaryInfo {
        val magic = ByteArray(6)
        input.readFully(magic)
        if (String(magic, StandardCharsets.US_ASCII) != MAGIC) {
            throw DictionaryException(DictionaryError.UNREADABLE)
        }
        if (input.readInt() != VERSION) throw DictionaryException(DictionaryError.UNREADABLE)
        val kindLength = input.readInt()
        if (kindLength !in 1..32) throw DictionaryException(DictionaryError.UNREADABLE)
        val count = input.readInt()
        if (count !in 1..MAX_COUNT) throw DictionaryException(DictionaryError.UNREADABLE)
        val nameLength = input.readInt()
        if (nameLength !in 0..MAX_NAME_BYTES) throw DictionaryException(DictionaryError.UNREADABLE)
        val kindBytes = ByteArray(kindLength)
        input.readFully(kindBytes)
        val kind = DictionaryKind.fromId(String(kindBytes, StandardCharsets.US_ASCII))
            ?: throw DictionaryException(DictionaryError.UNREADABLE)
        val nameBytes = ByteArray(nameLength)
        input.readFully(nameBytes)
        val name = if (nameLength == 0) {
            null
        } else {
            String(nameBytes, StandardCharsets.UTF_8).takeIf { it.isNotBlank() }
        }
        return DictionaryInfo(id, kind, name, builtin, count, bytes)
    }

    fun open(file: File, info: DictionaryInfo): DictionaryIndex {
        val input = try {
            RandomAccessFile(file, "r")
        } catch (failure: Exception) {
            throw DictionaryException(DictionaryError.UNREADABLE, file.name)
        }
        try {
            val magic = ByteArray(6)
            input.readFully(magic)
            if (String(magic, StandardCharsets.US_ASCII) != MAGIC) {
                throw DictionaryException(DictionaryError.UNREADABLE, file.name)
            }
            if (input.readInt() != VERSION) {
                throw DictionaryException(DictionaryError.UNREADABLE, file.name)
            }
            // kind 只拿來核對 info；真正查詞用的是呼叫端傳進來的 info.kind。
            val kindLength = input.readInt()
            if (kindLength !in 1..32) {
                throw DictionaryException(DictionaryError.UNREADABLE, file.name)
            }
            val count = input.readInt()
            if (count !in 1..MAX_COUNT) {
                throw DictionaryException(DictionaryError.UNREADABLE, file.name)
            }
            val nameLength = input.readInt()
            if (nameLength !in 0..MAX_NAME_BYTES) {
                throw DictionaryException(DictionaryError.UNREADABLE, file.name)
            }
            input.seek(input.filePointer + kindLength + nameLength)
            val length = input.length()
            val offsets = LongArray(count)
            val chunk = java.nio.ByteBuffer.allocate(minOf(count, 8192) * Long.SIZE_BYTES)
            chunk.limit(0)
            for (index in 0 until count) {
                if (!chunk.hasRemaining()) {
                    val bytes = minOf(chunk.capacity(), (count - index) * Long.SIZE_BYTES)
                    input.readFully(chunk.array(), 0, bytes)
                    chunk.position(0).limit(bytes)
                }
                val offset = chunk.long
                if (offset < FIXED_HEADER || offset >= length) {
                    throw DictionaryException(DictionaryError.UNREADABLE, file.name)
                }
                offsets[index] = offset
            }
            return DictionaryIndex(input, info, offsets)
        } catch (failure: DictionaryException) {
            runCatching { input.close() }
            throw failure
        } catch (failure: Exception) {
            runCatching { input.close() }
            throw DictionaryException(DictionaryError.UNREADABLE, file.name)
        }
    }

    private fun writeField(file: RandomAccessFile, value: String) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        writeVarint(file, bytes.size)
        file.write(bytes)
    }

    private fun writeVarint(file: RandomAccessFile, value: Int) {
        var rest = value
        while (rest and 0x7F.inv() != 0) {
            file.write((rest and 0x7F) or 0x80)
            rest = rest ushr 7
        }
        file.write(rest)
    }

    private data class Record(
        val key: String,
        val headword: String,
        val definition: String
    )
}

/**
 * 打開後的辭書。查詢期間持有檔案句柄，用完一定要 [close]。
 *
 * 不把整本讀進記憶體：十萬條的辭書若全部載入，光是字串物件就上百 MB，
 * 而查詞一次只需要三、四條。
 */
class DictionaryIndex internal constructor(
    private val file: RandomAccessFile,
    val info: DictionaryInfo,
    private val offsets: LongArray
) : Closeable {

    val count: Int get() = offsets.size

    /** 精確查詢（已正規化）。同一個鍵有多條釋義時全部回傳，最多 [limit] 條。 */
    fun exact(query: String, limit: Int = 4): List<DictionaryEntry> {
        if (query.isEmpty() || limit <= 0) return emptyList()
        var index = lowerBound(query)
        val result = ArrayList<DictionaryEntry>(limit)
        while (index < offsets.size && result.size < limit) {
            val record = recordAt(index)
            if (record.key != query) break
            result += DictionaryEntry(record.headword, record.definition)
            index++
        }
        return result
    }

    /** 以 [prefix] 開頭的詞頭，給「查不到時」的候選。 */
    fun suggest(prefix: String, limit: Int = 6): List<String> {        if (prefix.isEmpty() || limit <= 0) return emptyList()
        var index = lowerBound(prefix)
        val result = LinkedHashSet<String>()
        var scanned = 0
        while (index < offsets.size && result.size < limit && scanned < 256) {
            val record = recordAt(index)
            if (!record.key.startsWith(prefix)) break
            result += record.headword
            index++
            scanned++
        }
        return result.toList()
    }

    /**
     * 查詞面板實際走的那條路。
     *
     * 漢字沒有空白可以斷詞，長按在 JS 裡只能圈到「一整串到標點為止」的字
     * （例如「明月幾時有」）。先照整串查一次；查不到就把這串字裡長度 6 到 1
     * 的每一個窗口都試一遍，取最長的命中——「明月」就會被找出來。
     *
     * 拉丁文字不做這種滑窗：英文句子裡每個 `a`、`in` 都是詞，
     * 切碎之後只會查到一堆無關的介系詞。
     */
    fun lookup(query: String, limit: Int = 4): List<DictionaryEntry> {
        if (query.isEmpty() || limit <= 0) return emptyList()
        val direct = exact(query, limit)
        if (direct.isNotEmpty()) return direct
        if (query.none { isHan(it) }) return emptyList()
        val longest = minOf(MAX_CJK_WINDOW, query.length)
        // 只掃到兩個字：漢語辭書幾乎每個常用字都有一條，掃到一個字會讓
        // 「第一章」這種句子命中「一」、然後顯示一個完全不相干的釋義。
        // 單字查詢在上面的 exact 已經處理過，不需要靠滑窗。
        for (length in longest downTo 2) {
            var start = 0
            while (start + length <= query.length) {
                val window = query.substring(start, start + length)
                if (window.any { isHan(it) }) {
                    val hit = exact(window, limit)
                    if (hit.isNotEmpty()) return hit
                }
                start++
            }
        }
        return emptyList()
    }

    override fun close() {
        runCatching { file.close() }
    }

    private fun isHan(char: Char): Boolean =
        Character.UnicodeScript.of(char.code) == Character.UnicodeScript.HAN

    private data class Record(
        val key: String,
        val headword: String,
        val definition: String
    )

    /** 第一條 `key >= target` 的索引。 */
    private fun lowerBound(target: String): Int {
        var low = 0
        var high = offsets.size - 1
        var answer = offsets.size
        while (low <= high) {
            val middle = (low + high) ushr 1
            val key = keyAt(middle)
            val order = key.compareTo(target)
            if (order >= 0) {
                answer = middle
                high = middle - 1
            } else {
                low = middle + 1
            }
        }
        return answer
    }

    private fun keyAt(index: Int): String {
        file.seek(offsets[index])
        return readString(MAX_KEY_BYTES)
    }

    private fun recordAt(index: Int): Record {
        file.seek(offsets[index])
        val key = readString(MAX_KEY_BYTES)
        val headword = readString(MAX_KEY_BYTES)
        val definition = readString(MAX_DEFINITION_BYTES)
        return Record(key, headword, definition)
    }

    private fun readString(maxBytes: Int): String {
        val length = readVarint()
        if (length < 0 || length > maxBytes || file.filePointer + length > file.length()) {
            throw DictionaryException(DictionaryError.UNREADABLE, info.id)
        }
        val bytes = ByteArray(length)
        file.readFully(bytes)
        return String(bytes, StandardCharsets.UTF_8)
    }

    private fun readVarint(): Int {
        var result = 0
        var shift = 0
        while (shift <= 28) {
            val byte = file.readUnsignedByte()
            result = result or ((byte and 0x7F) shl shift)
            if (byte and 0x80 == 0) return result
            shift += 7
        }
        throw DictionaryException(DictionaryError.UNREADABLE, info.id)
    }

    private companion object {
        const val MAX_KEY_BYTES = 4 * 1024
        const val MAX_DEFINITION_BYTES = 4 * 1024 * 1024

        /** 漢語詞條很少超過六個字；再長的窗口只是多掃、不會多命中。 */
        const val MAX_CJK_WINDOW = 6
    }
}
