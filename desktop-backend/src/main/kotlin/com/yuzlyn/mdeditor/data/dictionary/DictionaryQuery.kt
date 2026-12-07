package com.yuzlyn.mdeditor.data.dictionary

import java.text.Normalizer
import java.util.Locale

/**
 * 查词时的字面处理。
 *
 * 拆成一个独立对象，是因为“长按选到什么”与“辞书里拿什么当键”必须用**同一套**
 * 正规化；两边各写一份，迟早会出现“画面上明明有这个字、查不到”。
 *
 * 这里做的三件事都不改变语意，只把外观差异收敛掉：
 * 1. NFKC：全角英数、连字、相容汉字都换成标准形。
 * 2. 大小写与空白：英文／法文的词条不该因为句首大写或两个空格而查不到。
 * 3. 前后标点：选取常把句号、引号一起圈进来，那些不是词的一部分。
 */
object DictionaryQuery {

    /** 前后要剥掉的标点。只剥两端，词中间的连字号与缩写点一律保留。 */
    private const val EDGE_PUNCTUATION =
        " \t\r\n\u00A0\u3000" +
            "\"'“”‘’「」『』《》〈〉()（）[]［］{}｛｝<>" +
            ",.;:!?、，。；：！？…—–·~～／/\\|"

    /** 中文句子里“词到这里为止”的标点。 */
    private const val CJK_STOP = "，。；：！？、…—～「」『』《》〈〉（）"

    /**
     * 把用户选取的长句收成一个可查的词。
     *
     * 长按选取正常只会圈到一个词；但“全选”之后再按查词也必须有个合理的行为，
     * 所以取第一行、第一个空白前的片段。中文没有空白，就在第一个标点处停。
     */
    fun primaryTerm(raw: String): String {
        val cleaned = raw
            .replace('\u00AD', ' ')
            .replace('\uFEFF', ' ')
            .trim()
        if (cleaned.isEmpty()) return ""
        val line = cleaned.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        if (line.isEmpty()) return ""
        val spaced = line.replace(Regex("\\s+"), " ")
        val token = spaced.substringBefore(' ')
        if (token.isEmpty()) return ""
        val stop = token.indexOfFirst { it in CJK_STOP }
        val head = if (stop > 0) token.substring(0, stop) else token
        // 选取常常把句号、引号一起圈进来；那些不是词的一部分，别让它出现在“未收录”的引号里。
        return head.trim(*EDGE_PUNCTUATION.toCharArray()).take(MAX_QUERY_CHARS)
    }

    /** 辞书键与查询字共用的正规化；回传空字符串代表这个字不值得查。 */
    fun normalize(raw: String): String {
        var text = Normalizer.normalize(raw, Normalizer.Form.NFKC)
        text = text.replace('\u00AD', ' ').replace('\uFEFF', ' ')
        text = text.trim()
        text = text.replace(Regex("\\s+"), " ")
        // trim() 的 vararg 版本只剥两端，不会动到词中间的符号。
        text = text.trim(*EDGE_PUNCTUATION.toCharArray())
        return text.lowercase(Locale.ROOT)
    }

    /**
     * 依“选到的字”与“书的语言”猜一个默认词典。
     *
     * 这只是初值，面板上六个分页随时可以换；猜错不会挡住任何操作。
     * 有汉字时：法文书先给汉法、英文书先给汉英，其他（含中文书）给汉语；
     * 没有汉字时：法文书给法汉，其余给英汉。
     */
    fun guessKind(text: String, language: String?): DictionaryKind {
        val lang = language?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (text.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }) {
            return when {
                lang.startsWith("fr") -> DictionaryKind.ZH_FR
                lang.startsWith("en") -> DictionaryKind.ZH_EN
                else -> DictionaryKind.ZH_ZH
            }
        }
        return if (lang.startsWith("fr")) DictionaryKind.FR_ZH else DictionaryKind.EN_ZH
    }

    /** 太长的查询没有意义，也会让建议词扫描变慢。 */
    private const val MAX_QUERY_CHARS = 48
}
