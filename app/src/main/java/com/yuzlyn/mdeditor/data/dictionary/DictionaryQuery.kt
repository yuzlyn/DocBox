package com.yuzlyn.mdeditor.data.dictionary

import java.text.Normalizer
import java.util.Locale

/**
 * 查詞時的字面處理。
 *
 * 拆成一個獨立物件，是因為「長按選到什麼」與「辭書裡拿什麼當鍵」必須用**同一套**
 * 正規化；兩邊各寫一份，遲早會出現「畫面上明明有這個字、查不到」。
 *
 * 這裡做的三件事都不改變語意，只把外觀差異收斂掉：
 * 1. NFKC：全角英數、連字、相容漢字都換成標準形。
 * 2. 大小寫與空白：英文／法文的詞條不該因為句首大寫或兩個空格而查不到。
 * 3. 前後標點：選取常把句號、引號一起圈進來，那些不是詞的一部分。
 */
object DictionaryQuery {

    /** 前後要剝掉的標點。只剝兩端，詞中間的連字號與縮寫點一律保留。 */
    private const val EDGE_PUNCTUATION =
        " \t\r\n\u00A0\u3000" +
            "\"'“”‘’「」『』《》〈〉()（）[]［］{}｛｝<>" +
            ",.;:!?、，。；：！？…—–·~～／/\\|"

    /** 中文句子裡「詞到這裡為止」的標點。 */
    private const val CJK_STOP = "，。；：！？、…—～「」『』《》〈〉（）"

    /**
     * 把使用者選取的長句收成一個可查的詞。
     *
     * 長按選取正常只會圈到一個詞；但「全選」之後再按查詞也必須有個合理的行為，
     * 所以取第一行、第一個空白前的片段。中文沒有空白，就在第一個標點處停。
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
        // 選取常常把句號、引號一起圈進來；那些不是詞的一部分，別讓它出現在「未收錄」的引號裡。
        return head.trim(*EDGE_PUNCTUATION.toCharArray()).take(MAX_QUERY_CHARS)
    }

    /** 辭書鍵與查詢字共用的正規化；回傳空字串代表這個字不值得查。 */
    fun normalize(raw: String): String {
        var text = Normalizer.normalize(raw, Normalizer.Form.NFKC)
        text = text.replace('\u00AD', ' ').replace('\uFEFF', ' ')
        text = text.trim()
        text = text.replace(Regex("\\s+"), " ")
        // trim() 的 vararg 版本只剝兩端，不會動到詞中間的符號。
        text = text.trim(*EDGE_PUNCTUATION.toCharArray())
        return text.lowercase(Locale.ROOT)
    }

    /**
     * 依「選到的字」與「書的語言」猜一個預設詞典。
     *
     * 這只是初值，面板上六個分頁隨時可以換；猜錯不會擋住任何操作。
     * 有漢字時：法文書先給漢法、英文書先給漢英，其他（含中文書）給漢語；
     * 沒有漢字時：法文書給法漢，其餘給英漢。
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

    /** 太長的查詢沒有意義，也會讓建議詞掃描變慢。 */
    private const val MAX_QUERY_CHARS = 48
}
