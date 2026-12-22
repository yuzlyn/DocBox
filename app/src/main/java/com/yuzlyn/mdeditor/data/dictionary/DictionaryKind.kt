package com.yuzlyn.mdeditor.data.dictionary

import java.util.Locale

/**
 * 詞典的語言方向。
 *
 * 六檔對應介面上的六個分頁：英漢／英英／法漢／漢語／漢英／漢法。 前四檔是小型內建辭書，後兩檔由 CC-CEDICT（漢英）與 CFDICT（漢法）預先
 * 編成詞庫包，第一次查詞只做解壓、不在手機上重掃十幾 MB 文字。
 *
 * [id] 是存檔與辭書檔案裡用的穩定字串；資料層不帶任何使用者可見的句子， 介面上的名字由 `ui/i18n` 依 [id] 換算。
 */
enum class DictionaryKind(val id: String) {
    /** 英漢：英文詞條，中文釋義。 */
    EN_ZH("en-zh"),

    /** 英英：英文詞條，英文釋義。 */
    EN_EN("en-en"),

    /** 法漢：法文詞條，中文釋義。 */
    FR_ZH("fr-zh"),

    /** 漢語：漢字／中文詞條，中文釋義。 */
    ZH_ZH("zh-zh"),

    /** 漢英：中文詞條，英文釋義（CC-CEDICT）。 */
    ZH_EN("zh-en"),

    /** 漢法：中文詞條，法文釋義（CFDICT）。 */
    ZH_FR("zh-fr");

    companion object {
        /**
         * 認得幾種常見寫法。
         *
         * 辭書是使用者自己做的檔案，`kind` 欄位不可能只有一種拼法：有人寫 `en-zh`、 有人寫 `EN_ZH`，也有人直接寫 `英漢`。這裡一次收斂，匯入時就不必為了
         * 一個底線或大小寫而退件。
         */
        fun fromId(id: String?): DictionaryKind? {
            val key = id?.trim()?.lowercase(Locale.ROOT) ?: return null
            if (key.isEmpty()) return null
            return when (key) {
                "en-zh",
                "en_zh",
                "enzh",
                "english-chinese",
                "英漢",
                "英汉" -> EN_ZH
                "en-en",
                "en_en",
                "enen",
                "english-english",
                "英英" -> EN_EN
                "fr-zh",
                "fr_zh",
                "frzh",
                "french-chinese",
                "法漢",
                "法汉" -> FR_ZH
                "zh-zh",
                "zh_zh",
                "zhzh",
                "chinese-chinese",
                "漢語",
                "汉语",
                "中文" -> ZH_ZH
                "zh-en",
                "zh_en",
                "zhen",
                "chinese-english",
                "漢英",
                "汉英" -> ZH_EN
                "zh-fr",
                "zh_fr",
                "zhfr",
                "chinese-french",
                "漢法",
                "汉法" -> ZH_FR
                else -> entries.firstOrNull { it.id == key }
            }
        }
    }
}
