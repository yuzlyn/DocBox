package com.yuzlyn.mdeditor.data.dictionary

import java.util.Locale

/**
 * 词典的语言方向。
 *
 * 六档对应界面上的六个分页：英汉／英英／法汉／汉语／汉英／汉法。 前四档是小型内建辞书，后两档由 CC-CEDICT（汉英）与 CFDICT（汉法）预先
 * 编成词库包，第一次查词只做解压、不在手机上重扫十几 MB 文字。
 *
 * [id] 是存档与辞书文件里用的稳定字符串；资料层不带任何用户可见的句子， 界面上的名字由 `ui/i18n` 依 [id] 换算。
 */
enum class DictionaryKind(val id: String) {
    /** 英汉：英文词条，中文释义。 */
    EN_ZH("en-zh"),

    /** 英英：英文词条，英文释义。 */
    EN_EN("en-en"),

    /** 法汉：法文词条，中文释义。 */
    FR_ZH("fr-zh"),

    /** 汉语：汉字／中文词条，中文释义。 */
    ZH_ZH("zh-zh"),

    /** 汉英：中文词条，英文释义（CC-CEDICT）。 */
    ZH_EN("zh-en"),

    /** 汉法：中文词条，法文释义（CFDICT）。 */
    ZH_FR("zh-fr");

    companion object {
        /**
         * 认得几种常见写法。
         *
         * 辞书是用户自己做的文件，`kind` 字段不可能只有一种拼法：有人写 `en-zh`、 有人写 `EN_ZH`，也有人直接写 `英汉`。这里一次收敛，导入时就不必为了
         * 一个底线或大小写而退件。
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
