package com.yuzlyn.mdeditor.data.dictionary

import com.yuzlyn.mdeditor.data.BoundedJson
import java.io.IOException
import java.io.UncheckedIOException
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVRecord

/**
 * 把使用者匯入的辭書檔案讀成詞條。
 *
 * 為什麼要自己定格式：詞典格式（StarDict、MDX、Kindle 詞庫）每一種都要一整套 二進位解析，而使用者真正想做的通常只是「把手上的一份對照表放進來」。
 * 所以這裡只認兩種最常見、用文字編輯器就能做的格式：
 * 1. **JSON**（推薦，能帶書名與類型）：
 *
 * ```json
 * { "name": "我的英漢詞典", "kind": "en-zh",
 *   "entries": [ { "headword": "apple", "definition": "n. 蘋果" } ] }
 * ```
 *
 * `entries` 也接受 `[["apple", "n. 蘋果"]]` 或 `{ "apple": "n. 蘋果" }`。
 * 2. **分隔文字**（TSV／CSV／`::`／`=`）：一行一條， 第一個分隔符左邊是詞頭、右邊是釋義。`# name:` 與 `# kind:` 可選。 有 TAB 就用 TAB，其次
 *    `::`、`=`、逗號——逗號只切第一個， 所以「apple, n. 蘋果, 蘋果樹」不會被切成三段。
 *
 * 解析器只回資料，不碰檔案系統；檔案大小與編碼由 [DictionaryStore] 顧。
 */
object DictionaryParser {

    /**
     * 單一辭書的條目上限。
     *
     * 內建漢英（CC-CEDICT，含繁體別名）約 20.3 萬條，所以上限放在 25 萬； 再高的量，列表、備份與行動裝置上的記憶體都會變得不合理。
     */
    const val MAX_ENTRIES = 250_000

    /** 讀進記憶體的字元上限。JSON 需要整份載入，這個上限同時保護低記憶體裝置。 */
    const val MAX_CHARS = 16 * 1024 * 1024

    data class Parsed(
        val name: String?,
        val kind: DictionaryKind?,
        val entries: List<DictionaryEntry>,
    )

    /**
     * @param fileName 只放進錯誤細節（語言中立），不參與解析。
     * @param limit 條目上限。預設就是 [MAX_ENTRIES]；只有開發機上編內建詞庫
     *   （`DictionaryAssetBuilderTest`）才會放大——使用者的匯入永遠走預設值， 手機上的記憶體護欄不受影響。
     * @param maxChars 字元上限，理由同上：WordNet 的 TSV 有 22MB， 而 16MB 這道牆是給手機上的使用者匯入用的。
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
        // 第三方詞庫的原檔多半不是「詞頭 + 釋義」兩欄，先認兩種最常見的格式：
        // CEDICT 家族（CC-CEDICT／CFDICT／HanDeDict）與 ECDICT 的 CSV。
        // 認不出來才退回我們自己的 TSV／CSV／`::`／`=`。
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
     * CEDICT 家族：`傳統 简体 [pin1 yin1] /gloss1/gloss2/`。
     *
     * CC-CEDICT（漢英）、CFDICT（漢法）、HanDeDict（漢德）都是這個格式； 認得它，使用者就能從上游下載原檔直接匯入，不必先自己轉成 TSV。
     * 簡繁各收一條（相同時只收一條），`CL:` 這種量詞標註先略過。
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
        // 至少三條、且過半的行都符合，才當成 CEDICT；否則可能只是長得像的 TSV。
        if (matched < 2 || matched * 2 < total) return null
        return Parsed(null, null, entries)
    }

    /**
     * ECDICT（`skywind3000/ECDICT`，MIT）：第一行是 `word,phonetic,definition,translation,…` 的 CSV。
     *
     * 取 `word` 當詞頭、`translation`（中文）當釋義；沒有中文才退回英文 `definition`。定義裡的 `\n` 是字面上的兩個字元，匯入時換成真正的換行。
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

    private fun parseJson(body: String, fileName: String?, limit: Int): Parsed {
        val root =
            BoundedJson.parse(body) ?: throw DictionaryException(DictionaryError.BAD_JSON, fileName)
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

    /** 釋義裡的 `\n` 是使用者在單行裡打出來的換行；真的換行則由多行欄位提供。 */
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
