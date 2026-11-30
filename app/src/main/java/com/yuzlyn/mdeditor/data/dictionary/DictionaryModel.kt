package com.yuzlyn.mdeditor.data.dictionary

/**
 * 一條詞條。
 *
 * [headword] 保留辭書原本的寫法（大小寫、變音符號都在），查詢時才正規化；
 * [definition] 是純文字，段落用 '\n' 分隔。存進二進位檔時不壓縮：
 * 詞典是拿來查的，不是拿來看的，解壓一次就要多一次 CPU 與記憶體。
 */
data class DictionaryEntry(
    val headword: String,
    val definition: String
)

/**
 * 已安裝的一部辭書。
 *
 * [name] 為 null 表示內建辭書——名字要按當前語言換算，不能把中文寫死在資料層。
 * [entryCount] 與 [bytes] 只用來顯示；真正的索引在檔案裡。
 */
data class DictionaryInfo(
    val id: String,
    val kind: DictionaryKind,
    val name: String?,
    val builtin: Boolean,
    val entryCount: Int,
    val bytes: Long
)

/** 某一部辭書查到的結果。 */
data class DictionaryHit(
    val info: DictionaryInfo,
    val entries: List<DictionaryEntry>
)

/**
 * 一次查詞的完整結果。
 *
 * [query] 是真正拿去查的字（已從長句裡取出主要詞），不是使用者選取的全部文字：
 * 介面要能說「未收錄『apple』」，而不是把一整段話印回去。
 */
data class DictionaryLookup(
    val query: String,
    val kind: DictionaryKind,
    val hits: List<DictionaryHit>,
    val suggestions: List<String>
) {
    val isEmpty: Boolean get() = hits.isEmpty()
}

/**
 * 詞庫的錯誤碼。
 *
 * 與 `BookError`／`ImportError` 同一條規矩：資料層只回代碼與語言中立的細節，
 * 句子在 `ui/i18n/LocalizedLabels.kt` 組。
 */
enum class DictionaryError {
    /** 檔案打不開、讀到一半失敗。 */
    UNREADABLE,

    /** 不是認得的格式（既不是 JSON，也拆不出詞條）。 */
    UNSUPPORTED,

    /** 檔案是空的。 */
    EMPTY,

    /** 超過大小或條目上限。 */
    TOO_LARGE,

    /** JSON 語法壞掉。 */
    BAD_JSON,

    /** 解析完卻一條詞條都沒有。 */
    NO_ENTRIES,

    /**
     * 缺了同一組的必要檔案。
     *
     * 目前只有 StarDict 會用到：`.ifo` 只是描述檔，詞條在 `.idx` 與 `.dict` 裡，
     * 少一個就整本讀不出來。這種錯必須跟「格式不認得」分開——使用者只是漏選了
     * 其中一個檔案，補選就好，不是格式有問題。
     */
    MISSING_FILES,

    /** 寫入 App 目錄失敗（空間不足、權限）。 */
    STORE_FAILED
}

/** 帶錯誤碼的例外；`message` 只放語言中立的技術細節（檔名、行號）。 */
class DictionaryException(
    val error: DictionaryError,
    detail: String? = null
) : Exception(detail)
