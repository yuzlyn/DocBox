package com.yuzlyn.mdeditor.data.dictionary

import com.fasterxml.jackson.core.JsonFactory
import com.fasterxml.jackson.core.StreamReadConstraints
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import java.io.IOException
import java.io.UncheckedIOException
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVRecord

/**
 * 把用户导入的辞书文件读成词条。
 *
 * 为什么要自己定格式：词典格式（StarDict、MDX、Kindle 词库）每一种都要一整套 二进制解析，而用户真正想做的通常只是“把手上的一份对照表放进来”。
 * 所以这里只认两种最常见、用文字编辑器就能做的格式：
 * 1. **JSON**（推荐，能带书名与类型）：
 *
 * ```json
 * { "name": "我的英汉词典", "kind": "en-zh",
 *   "entries": [ { "headword": "apple", "definition": "n. 苹果" } ] }
 * ```
 *
 * `entries` 也接受 `[["apple", "n. 苹果"]]` 或 `{ "apple": "n. 苹果" }`。
 * 2. **分隔文字**（TSV／CSV／`::`／`=`）：一行一条， 第一个分隔符左边是词头、右边是释义。`# name:` 与 `# kind:` 可选。 有 TAB 就用 TAB，其次
 *    `::`、`=`、逗号——逗号只切第一个， 所以“apple, n. 苹果, 苹果树”不会被切成三段。
 *
 * 解析器只回资料，不碰文件系统；文件大小与编码由 [DictionaryStore] 顾。
 */
object DictionaryParser {

    /**
     * 单一辞书的条目上限。
     *
     * 内建汉英（CC-CEDICT，含繁体别名）约 20.3 万条，所以上限放在 25 万； 再高的量，列表、备份与移动设备上的内存都会变得不合理。
     */
    const val MAX_ENTRIES = 250_000

    /** 读进内存的字元上限。JSON 需要整份载入，这个上限同时保护低内存装置。 */
    const val MAX_CHARS = 16 * 1024 * 1024

    data class Parsed(
        val name: String?,
        val kind: DictionaryKind?,
        val entries: List<DictionaryEntry>,
    )

    /**
     * @param fileName 只放进错误细节（语言中立），不参与解析。
     * @param limit 条目上限。默认就是 [MAX_ENTRIES]；只有开发机上编内建词库
     *   （`DictionaryAssetBuilderTest`）才会放大——用户的导入永远走默认值， 手机上的内存护栏不受影响。
     * @param maxChars 字元上限，理由同上：WordNet 的 TSV 有 22MB， 而 16MB 这道墙是给手机上的用户导入用的。
     */
    fun parse(
        text: String,
        fileName: String? = null,
        limit: Int = MAX_ENTRIES,
        maxChars: Int = MAX_CHARS,
    ): Parsed {
        val body = text.removePrefix("\uFEFF").trim()
        if (body.isEmpty()) throw DictionaryException(DictionaryError.EMPTY, fileName)
        if (body.length > maxChars) throw DictionaryException(DictionaryError.TOO_LARGE, fileName)
        if (body.startsWith("{") || body.startsWith("[")) return parseJson(body, fileName, limit)
        // 第三方词库的原档多半不是“词头 + 释义”两栏，先认两种最常见的格式：
        // CEDICT 家族（CC-CEDICT／CFDICT／HanDeDict）与 ECDICT 的 CSV。
        // 认不出来才退回我们自己的 TSV／CSV／`::`／`=`。
        parseCedict(body, fileName, limit)?.let {
            return it
        }
        parseEcdict(body, fileName, limit)?.let {
            return it
        }
        return parseDelimited(body, fileName, limit)
    }

    // ── 第三方格式 ──────────────────────────────────────────────────────

    /**
     * CEDICT 家族：`传统 简体 [pin1 yin1] /gloss1/gloss2/`。
     *
     * CC-CEDICT（汉英）、CFDICT（汉法）、HanDeDict（汉德）都是这个格式； 认得它，用户就能从上游下载原档直接导入，不必先自己转成 TSV。
     * 简繁各收一条（相同时只收一条），`CL:` 这种量词标注先略过。
     */
    private val cedictLine = Regex("""^(\S+)\s+(\S+)\s+\[([^\]]*)]\s+/(.*)/\s*$""")

    private fun parseCedict(body: String, fileName: String?, limit: Int): Parsed? {
        val entries = ArrayList<DictionaryEntry>()
        var total = 0
        var matched = 0
        for (line in body.lineSequence()) {
            if (line.isBlank() || line.startsWith("#")) continue
            total++
            val m = cedictLine.matchEntire(line) ?: continue
            matched++
            val (traditional, simplified, pinyin, gloss) = m.destructured
            val parts = gloss.split('/').filter { it.isNotBlank() && !it.startsWith("CL:") }
            if (parts.isEmpty()) continue
            val definition = ("[" + pinyin + "] " + parts.joinToString("；")).take(400)
            addEntry(entries, DictionaryEntry(simplified, definition), fileName, limit)
            if (traditional != simplified) {
                addEntry(entries, DictionaryEntry(traditional, definition), fileName, limit)
            }
        }
        // 至少三条、且过半的行都符合，才当成 CEDICT；否则可能只是长得像的 TSV。
        if (matched < 2 || matched * 2 < total) return null
        return Parsed(null, null, entries)
    }

    /**
     * ECDICT（`skywind3000/ECDICT`，MIT）：第一行是 `word,phonetic,definition,translation,…` 的 CSV。
     *
     * 取 `word` 当词头、`translation`（中文）当释义；没有中文才退回英文 `definition`。定义里的 `\n` 是字面上的两个字元，导入时换成真正的换行。
     */
    private fun parseEcdict(body: String, fileName: String?, limit: Int): Parsed? {
        val firstLine = body.lineSequence().firstOrNull() ?: return null
        if (',' !in firstLine || !firstLine.contains("word", ignoreCase = true)) return null

        try {
            CSVFormat.RFC4180.parse(body.reader()).use { csv ->
                val rows = csv.iterator()
                if (!rows.hasNext()) return null
                val header = rows.next().toList()
                val wordAt = header.indexOfFirst { it.equals("word", ignoreCase = true) }
                val translationAt =
                    header.indexOfFirst { it.equals("translation", ignoreCase = true) }
                val definitionAt =
                    header.indexOfFirst { it.equals("definition", ignoreCase = true) }
                val phoneticAt = header.indexOfFirst { it.equals("phonetic", ignoreCase = true) }
                if (wordAt < 0 || (translationAt < 0 && definitionAt < 0)) return null

                val entries = ArrayList<DictionaryEntry>()
                for (row in rows) {
                    val word = row.cell(wordAt)
                    if (word.isEmpty()) continue
                    val meaning =
                        row.cell(translationAt)
                            .ifEmpty { row.cell(definitionAt) }
                            .replace("\\n", "\n")
                            .trim()
                    if (meaning.isEmpty()) continue
                    val phonetic = row.cell(phoneticAt)
                    val definition = if (phonetic.isEmpty()) meaning else "[$phonetic] $meaning"
                    addEntry(entries, DictionaryEntry(word, definition.take(800)), fileName, limit)
                }
                return if (entries.size >= 3) Parsed(null, null, entries) else null
            }
        } catch (_: UncheckedIOException) {
            return null
        } catch (_: IOException) {
            return null
        }
    }

    private fun CSVRecord.cell(index: Int): String =
        if (index in 0 until size()) get(index).trim() else ""

    // ── JSON ────────────────────────────────────────────────────────────

    private val reader =
        ObjectMapper(
                JsonFactory.builder()
                    .streamReadConstraints(
                        StreamReadConstraints.builder().maxNestingDepth(32).build()
                    )
                    .build()
            )
            .readerFor(Any::class.java)
            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)

    private fun parseJson(body: String, fileName: String?, limit: Int): Parsed {
        val root =
            try {
                reader.readValue<Any?>(body)
            } catch (_: IOException) {
                null
            } ?: throw DictionaryException(DictionaryError.BAD_JSON, fileName)
        val map = root as? Map<*, *>
        val name = (map?.get("name") ?: map?.get("title")) as? String
        val kind = DictionaryKind.fromId((map?.get("kind") ?: map?.get("type")) as? String)
        val rawEntries =
            if (map == null) {
                root
            } else {
                map["entries"] ?: map["words"] ?: map["data"]
            } ?: throw DictionaryException(DictionaryError.NO_ENTRIES, fileName)

        val entries = ArrayList<DictionaryEntry>()
        when (rawEntries) {
            is List<*> ->
                rawEntries.forEach { item ->
                    entryOf(item)?.let { addEntry(entries, it, fileName, limit) }
                }

            is Map<*, *> ->
                rawEntries.forEach { (key, value) ->
                    val head = key as? String ?: return@forEach
                    val definition = definitionOf(value) ?: return@forEach
                    addEntry(entries, DictionaryEntry(head.trim(), definition), fileName, limit)
                }

            else -> throw DictionaryException(DictionaryError.NO_ENTRIES, fileName)
        }
        return Parsed(name?.trim()?.takeIf { it.isNotEmpty() }, kind, entries)
    }

    private fun entryOf(item: Any?): DictionaryEntry? =
        when (item) {
            is Map<*, *> -> {
                val head = firstString(item, "headword", "word", "w", "term", "key")
                val definition =
                    definitionOf(
                        item["definition"]
                            ?: item["def"]
                            ?: item["d"]
                            ?: item["meaning"]
                            ?: item["translation"]
                            ?: item["value"]
                    )
                if (head.isNullOrBlank() || definition.isNullOrBlank()) {
                    null
                } else {
                    DictionaryEntry(head.trim(), definition)
                }
            }

            is List<*> -> {
                val head = item.firstOrNull() as? String
                val definition =
                    item
                        .drop(1)
                        .mapNotNull { it as? String }
                        .joinToString("\n")
                        .takeIf { it.isNotBlank() }
                if (head.isNullOrBlank() || definition == null) {
                    null
                } else {
                    DictionaryEntry(head.trim(), definition)
                }
            }

            else -> null
        }

    private fun firstString(map: Map<*, *>, vararg keys: String): String? =
        keys.firstNotNullOfOrNull { key -> (map[key] as? String)?.takeIf { it.isNotBlank() } }

    private fun definitionOf(value: Any?): String? =
        when (value) {
            is String -> value.takeIf { it.isNotBlank() }
            is List<*> ->
                value
                    .filterIsInstance<String>()
                    .filter { it.isNotBlank() }
                    .joinToString("\n")
                    .takeIf { it.isNotBlank() }

            else -> null
        }

    // ── 分隔文字 ────────────────────────────────────────────────────────

    private fun parseDelimited(body: String, fileName: String?, limit: Int): Parsed {
        var name: String? = null
        var kind: DictionaryKind? = null
        var delimiter: String? = null
        val entries = ArrayList<DictionaryEntry>()

        body.lineSequence().forEach { rawLine ->
            val line = rawLine.trimEnd('\r')
            if (line.isBlank()) return@forEach
            if (line.startsWith("#")) {
                val header = line.removePrefix("#").trim()
                when {
                    header.startsWith("name:", ignoreCase = true) ->
                        name = header.substringAfter(':').trim().takeIf { it.isNotEmpty() }

                    header.startsWith("kind:", ignoreCase = true) ->
                        kind = DictionaryKind.fromId(header.substringAfter(':'))
                }
                return@forEach
            }
            if (delimiter == null) {
                delimiter =
                    detectDelimiter(line)
                        ?: throw DictionaryException(DictionaryError.UNSUPPORTED, fileName)
                if (delimiter == "," && '"' in body) {
                    parseQuotedCsv(body, fileName, limit)?.let {
                        return Parsed(name, kind, it)
                    }
                }
            }
            val at = line.indexOf(delimiter!!)
            if (at <= 0) return@forEach
            val head = line.substring(0, at).trim()
            val definition = line.substring(at + delimiter!!.length).trim()
            if (head.isEmpty() || definition.isEmpty()) return@forEach
            addEntry(entries, DictionaryEntry(head, unescape(definition)), fileName, limit)
        }

        return Parsed(name, kind, entries)
    }

    /** Keep extra commas in definitions and allow quoted fields to span lines. */
    private fun parseQuotedCsv(
        body: String,
        fileName: String?,
        limit: Int,
    ): List<DictionaryEntry>? {
        val format = CSVFormat.RFC4180.builder().setCommentMarker('#').get()
        val entries = ArrayList<DictionaryEntry>()
        try {
            format.parse(body.reader()).use { csv ->
                for (row in csv) {
                    if (row.size() < 2) continue
                    val head = row.cell(0)
                    val meaning = (1 until row.size()).joinToString(",") { row[it] }.trim()
                    if (head.isEmpty() || meaning.isEmpty()) continue
                    addEntry(entries, DictionaryEntry(head, unescape(meaning)), fileName, limit)
                }
            }
        } catch (_: IOException) {
            return null
        } catch (_: UncheckedIOException) {
            return null
        }
        return entries
    }

    private fun detectDelimiter(line: String): String? =
        when {
            line.contains('\t') -> "\t"
            line.contains("::") -> "::"
            line.contains('=') -> "="
            line.contains(',') -> ","
            else -> null
        }

    /** 释义里的 `\n` 是用户在单行里打出来的换行；真的换行则由多行字段提供。 */
    private fun unescape(text: String): String = text.replace("\\n", "\n").replace("\\t", "\t")

    private fun addEntry(
        target: MutableList<DictionaryEntry>,
        entry: DictionaryEntry,
        fileName: String?,
        limit: Int,
    ) {
        if (target.size >= limit) {
            throw DictionaryException(DictionaryError.TOO_LARGE, fileName)
        }
        target += entry
    }
}
