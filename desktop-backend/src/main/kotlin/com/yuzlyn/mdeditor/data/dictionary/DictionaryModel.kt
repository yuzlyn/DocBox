package com.yuzlyn.mdeditor.data.dictionary

/**
 * 一条词条。
 *
 * [headword] 保留辞书原本的写法（大小写、变音符号都在），查询时才正规化；
 * [definition] 是纯文字，段落用 '\n' 分隔。存进二进制档时不压缩：
 * 词典是拿来查的，不是拿来看的，解压一次就要多一次 CPU 与内存。
 */
data class DictionaryEntry(
    val headword: String,
    val definition: String
)

/**
 * 已安装的一部辞书。
 *
 * [name] 为 null 表示内建辞书——名字要按当前语言换算，不能把中文写死在资料层。
 * [entryCount] 与 [bytes] 只用来显示；真正的索引在文件里。
 */
data class DictionaryInfo(
    val id: String,
    val kind: DictionaryKind,
    val name: String?,
    val builtin: Boolean,
    val entryCount: Int,
    val bytes: Long
)

/** 某一部辞书查到的结果。 */
data class DictionaryHit(
    val info: DictionaryInfo,
    val entries: List<DictionaryEntry>
)

/**
 * 一次查词的完整结果。
 *
 * [query] 是真正拿去查的字（已从长句里取出主要词），不是用户选取的全部文字：
 * 界面要能说“未收录‘apple’”，而不是把一整段话印回去。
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
 * 词库的错误码。
 *
 * 与 `BookError`／`ImportError` 同一条规矩：资料层只回代码与语言中立的细节，
 * 句子在 `ui/i18n/LocalizedLabels.kt` 组。
 */
enum class DictionaryError {
    /** 文件打不开、读到一半失败。 */
    UNREADABLE,

    /** 不是认得的格式（既不是 JSON，也拆不出词条）。 */
    UNSUPPORTED,

    /** 文件是空的。 */
    EMPTY,

    /** 超过大小或条目上限。 */
    TOO_LARGE,

    /** JSON 语法坏掉。 */
    BAD_JSON,

    /** 解析完却一条词条都没有。 */
    NO_ENTRIES,

    /**
     * 缺了同一组的必要文件。
     *
     * 目前只有 StarDict 会用到：`.ifo` 只是描述档，词条在 `.idx` 与 `.dict` 里，
     * 少一个就整本读不出来。这种错必须跟“格式不认得”分开——用户只是漏选了
     * 其中一个文件，补选就好，不是格式有问题。
     */
    MISSING_FILES,

    /** 写入 App 目录失败（空间不足、权限）。 */
    STORE_FAILED
}

/** 带错误码的例外；`message` 只放语言中立的技术细节（档名、行号）。 */
class DictionaryException(
    val error: DictionaryError,
    detail: String? = null
) : Exception(detail)
