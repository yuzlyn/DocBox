package com.yuzlyn.mdeditor.data.dictionary

import java.util.Locale

/**
 * 詞典的語言方向。
 *
 * 刻意只留四檔：這四檔對應介面上四個固定分頁（英漢／英英／法漢／漢語），
 * 查詞時靠它決定「這個字該去哪一本」。多語言互查（例如日漢）不是不能做，
 * 但那要一併決定斷詞與字形正規化，屬於另一個題目，不在這裡先開一個枚舉值。
 *
 * [id] 是存檔與辭書檔案裡用的穩定字串；資料層不帶任何使用者可見的句子，
 * 介面上的名字由 `ui/i18n` 依 [id] 換算。
 */
enum class DictionaryKind(val id: String) {
    /** 英漢：英文詞條，中文釋義。 */
    EN_ZH("en-zh"),

    /** 英英：英文詞條，英文釋義。 */
    EN_EN("en-en"),

    /** 法漢：法文詞條，中文釋義。 */
    FR_ZH("fr-zh"),

    /** 漢語：漢字／中文詞條，中文釋義。 */
    ZH_ZH("zh-zh");

    companion object {
        /**
         * 認得幾種常見寫法。
         *
         * 辭書是使用者自己做的檔案，`kind` 欄位不可能只有一種拼法：有人寫 `en-zh`、
         * 有人寫 `EN_ZH`，也有人直接寫 `英漢`。這裡一次收斂，匯入時就不必為了
         * 一個底線或大小寫而退件。
         */
        fun fromId(id: String?): DictionaryKind? {
            val key = id?.trim()?.lowercase(Locale.ROOT) ?: return null
            if (key.isEmpty()) return null
            return when (key) {
                "en-zh", "en_zh", "enzh", "english-chinese", "英漢", "英汉" -> EN_ZH
                "en-en", "en_en", "enen", "english-english", "英英" -> EN_EN
                "fr-zh", "fr_zh", "frzh", "french-chinese", "法漢", "法汉" -> FR_ZH
                "zh-zh", "zh_zh", "zhzh", "chinese-chinese", "漢語", "汉语", "中文" -> ZH_ZH
                else -> entries.firstOrNull { it.id == key }
            }
        }
    }
}
