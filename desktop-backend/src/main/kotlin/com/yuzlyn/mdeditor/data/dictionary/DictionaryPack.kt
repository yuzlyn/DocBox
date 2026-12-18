package com.yuzlyn.mdeditor.data.dictionary

import java.io.Closeable
import java.io.DataInput
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

/**
 * 词库的二进制格式。
 *
 * 为什么不存 JSON／TSV 原档、每次都重新解析：查词是“按一下就要有”的动作，
 * 一本十万条的辞书重扫一次要几十毫秒到上百毫秒，而且 GC 会跟着抖。
 * 这里在导入时排好序、写成固定格式，查询时只做 `log₂(n)` 次 seek + 读一小段。
 *
 * 格式（全部大端）：
 * ```
 * "DXDC01"        6 bytes
 * version         int
 * kindLength      int
 * count           int
 * nameLength      int
 * kind            ASCII（"en-zh" 这种稳定 id，不是 enum ordinal）
 * name            UTF-8
 * offsets[count]  long × count   ← 每条记录的绝对位移
 * records         依 key 递增排序
 * ```
 * 每条记录：`varint keyLen | key | varint headLen | headword | varint defLen | definition`。
 *
 * 为什么排序存：二分查找不需要把整本辞书读进内存，只有 header 的 offsets
 * 会进内存（十万条约 800KB）。这也是“导入 16MB 辞书不必先吃掉 16MB”的原因。
 *
 * kind 存字符串而不是 enum 序号：序号会跟着程序码里的宣告顺序跑，哪天在中间插入
 * 一种语言，旧辞书就会被读成别的种类，而且没有任何错误讯息。
 */
internal object DictionaryPack {

    private const val MAGIC = "DXDC01"
    private const val VERSION = 2
    private const val FIXED_HEADER = 6 + 4 + 4 + 4 + 4
    private const val MAX_COUNT = 2_000_000
    private const val MAX_NAME_BYTES = 8 * 1024

    /**
     * 写出一本辞书。
     *
     * 先写到呼叫端给的暂存档，成功后才改名——导入到一半断电时，
     * 目录里不会留下一本“看起来有、查起来坏”的辞书。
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
        // 同一个词可能有多条释义；以词头再排一次，输出才是稳定的（重跑导入不会乱序）。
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
                // 先把 offsets 的位置占住，记录写完再回头填；顺序反过来就得先算完所有长度。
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

    /** 只读 header；列表页不必打开整本辞书。 */
    fun readInfo(file: File, id: String, builtin: Boolean): DictionaryInfo? {
        if (!file.isFile || file.length() < FIXED_HEADER) return null
        return try {
            RandomAccessFile(file, "r").use { input ->
                readHeader(input, id, builtin, file.length())
            }
        } catch (_: Exception) {
            // 坏档就当不存在：列表少一本，总比整个词库页打不开好。
            null
        }
    }

    /**
     * 直接从 assets 读 header。
     *
     * 为什么需要这条路：内建词库包合计八十几 MB，若为了“列出有哪几本”
     * 就先全部复制到 `filesDir`，用户一打开词库页就被吃掉等量储存空间。
     * 这里只读前面几十个字节，展开延后到真正查那个语言时才做。
     *
     * [bytes] 拿不到（assets 没有便宜的大小查询），列表也不显示它，填 0。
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
            // kind 只拿来核对 info；真正查词用的是呼叫端传进来的 info.kind。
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
 * 打开后的辞书。查询期间持有文件句柄，用完一定要 [close]。
 *
 * 不把整本读进内存：十万条的辞书若全部载入，光是字符串对象就上百 MB，
 * 而查词一次只需要三、四条。
 */
class DictionaryIndex internal constructor(
    private val file: RandomAccessFile,
    val info: DictionaryInfo,
    private val offsets: LongArray
) : Closeable {

    val count: Int get() = offsets.size

    /** 精确查询（已正规化）。同一个键有多条释义时全部回传，最多 [limit] 条。 */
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

    /** 以 [prefix] 开头的词头，给“查不到时”的候选。 */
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
     * 查词面板实际走的那条路。
     *
     * 汉字没有空白可以断词，长按在 JS 里只能圈到“一整串到标点为止”的字
     * （例如“明月几时有”）。先照整串查一次；查不到就把这串字里长度 6 到 1
     * 的每一个窗口都试一遍，取最长的命中——“明月”就会被找出来。
     *
     * 拉丁文字不做这种滑窗：英文句子里每个 `a`、`in` 都是词，
     * 切碎之后只会查到一堆无关的介系词。
     */
    fun lookup(query: String, limit: Int = 4): List<DictionaryEntry> {
        if (query.isEmpty() || limit <= 0) return emptyList()
        val direct = exact(query, limit)
        if (direct.isNotEmpty()) return direct
        if (query.none { isHan(it) }) return emptyList()
        val longest = minOf(MAX_CJK_WINDOW, query.length)
        // 只扫到两个字：汉语辞书几乎每个常用字都有一条，扫到一个字会让
        // “第一章”这种句子命中“一”、然后显示一个完全不相干的释义。
        // 单字查询在上面的 exact 已经处理过，不需要靠滑窗。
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

    /** 第一条 `key >= target` 的索引。 */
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

        /** 汉语词条很少超过六个字；再长的窗口只是多扫、不会多命中。 */
        const val MAX_CJK_WINDOW = 6
    }
}
