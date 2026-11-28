package com.yuzlyn.mdeditor.data.dictionary

import com.yuzlyn.mdeditor.data.update.MiniJson

/**
 * 把使用者匯入的辭書檔案讀成詞條。
 *
 * 為什麼要自己定格式：詞典格式（StarDict、MDX、Kindle 詞庫）每一種都要一整套
 * 二進位解析，而使用者真正想做的通常只是「把手上的一份對照表放進來」。
 * 所以這裡只認兩種最常見、用文字編輯器就能做的格式：
 *
 * 1. **JSON**（推薦，能帶書名與類型）：
 * ```json
 * { "name": "我的英漢詞典", "kind": "en-zh",
 *   "entries": [ { "headword": "apple", "definition": "n. 蘋果" } ] }
 * ```
 * `entries` 也接受 `[["apple", "n. 蘋果"]]` 或 `{ "apple": "n. 蘋果" }`。
 *
 * 2. **分隔文字**（TSV／CSV／`::`／`=`）：一行一條，
 * 第一個分隔符左邊是詞頭、右邊是釋義。`# name:` 與 `# kind:` 可選。
 * 有 TAB 就用 TAB，其次 `::`、`=`、逗號——逗號只切第一個，
 * 所以「apple, n. 蘋果, 蘋果樹」不會被切成三段。
 *
 * 解析器只回資料，不碰檔案系統；檔案大小與編碼由 [DictionaryStore] 顧。
 */
object DictionaryParser {

    /** 單一辭書的條目上限。超過這個量，二分查找以外的操作（列表、備份）都會變得不合理。 */
    const val MAX_ENTRIES = 200_000

    /** 讀進記憶體的字元上限。JSON 需要整份載入，這個上限同時保護低記憶體裝置。 */
    const val MAX_CHARS = 16 * 1024 * 1024

    data class Parsed(
        val name: String?,
        val kind: DictionaryKind?,
        val entries: List<DictionaryEntry>
    )

    /**
     * @param fileName 只放進錯誤細節（語言中立），不參與解析。
     */
    fun parse(text: String, fileName: String? = null): Parsed {
        val body = text.removePrefix("\uFEFF").trim()
        if (body.isEmpty()) throw DictionaryException(DictionaryError.EMPTY, fileName)
        if (body.length > MAX_CHARS) throw DictionaryException(DictionaryError.TOO_LARGE, fileName)
        return if (body.startsWith("{") || body.startsWith("[")) {
            parseJson(body, fileName)
        } else {
            parseDelimited(body, fileName)
        }
    }

    // ── JSON ────────────────────────────────────────────────────────────

    private fun parseJson(body: String, fileName: String?): Parsed {
        // 與「檢查更新」共用同一個有界讀取器：它不吃 org.json，JVM 單測才跑得起來。
        val root = MiniJson.parse(body)
            ?: throw DictionaryException(DictionaryError.BAD_JSON, fileName)
        val map = root as? Map<*, *>
        val name = (map?.get("name") ?: map?.get("title")) as? String
        val kind = DictionaryKind.fromId(
            (map?.get("kind") ?: map?.get("type")) as? String
        )
        val rawEntries = if (map == null) {
            root
        } else {
            map["entries"] ?: map["words"] ?: map["data"]
        } ?: throw DictionaryException(DictionaryError.NO_ENTRIES, fileName)

        val entries = ArrayList<DictionaryEntry>()
        when (rawEntries) {
            is List<*> -> rawEntries.forEach { item ->
                entryOf(item)?.let { addEntry(entries, it, fileName) }
            }

            is Map<*, *> -> rawEntries.forEach { (key, value) ->
                val head = key as? String ?: return@forEach
                val definition = definitionOf(value) ?: return@forEach
                addEntry(entries, DictionaryEntry(head.trim(), definition), fileName)
            }

            else -> throw DictionaryException(DictionaryError.NO_ENTRIES, fileName)
        }
        return Parsed(name?.trim()?.takeIf { it.isNotEmpty() }, kind, entries)
    }

    private fun entryOf(item: Any?): DictionaryEntry? = when (item) {
        is Map<*, *> -> {
            val head = firstString(item, "headword", "word", "w", "term", "key")
            val definition = definitionOf(
                item["definition"] ?: item["def"] ?: item["d"] ?:
                    item["meaning"] ?: item["translation"] ?: item["value"]
            )
            if (head.isNullOrBlank() || definition.isNullOrBlank()) {
                null
            } else {
                DictionaryEntry(head.trim(), definition)
            }
        }

        is List<*> -> {
            val head = item.firstOrNull() as? String
            val definition = item.drop(1)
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

    private fun definitionOf(value: Any?): String? = when (value) {
        is String -> value.takeIf { it.isNotBlank() }
        is List<*> -> value.filterIsInstance<String>()
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .takeIf { it.isNotBlank() }

        else -> null
    }

    // ── 分隔文字 ────────────────────────────────────────────────────────

    private fun parseDelimited(body: String, fileName: String?): Parsed {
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
                delimiter = detectDelimiter(line)
                    ?: throw DictionaryException(DictionaryError.UNSUPPORTED, fileName)
            }
            val at = line.indexOf(delimiter!!)
            if (at <= 0) return@forEach
            val head = line.substring(0, at).trim()
            val definition = line.substring(at + delimiter!!.length).trim()
            if (head.isEmpty() || definition.isEmpty()) return@forEach
            addEntry(
                entries,
                DictionaryEntry(head, unescape(definition)),
                fileName
            )
        }

        return Parsed(name, kind, entries)
    }

    private fun detectDelimiter(line: String): String? = when {
        line.contains('\t') -> "\t"
        line.contains("::") -> "::"
        line.contains('=') -> "="
        line.contains(',') -> ","
        else -> null
    }

    /** 釋義裡的 `\n` 是使用者在單行裡打出來的換行；真的換行則由多行欄位提供。 */
    private fun unescape(text: String): String =
        text.replace("\\n", "\n").replace("\\t", "\t")

    private fun addEntry(
        target: MutableList<DictionaryEntry>,
        entry: DictionaryEntry,
        fileName: String?
    ) {
        if (target.size >= MAX_ENTRIES) {
            throw DictionaryException(DictionaryError.TOO_LARGE, fileName)
        }
        target += entry
    }
}
