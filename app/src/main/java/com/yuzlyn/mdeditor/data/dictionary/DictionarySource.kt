package com.yuzlyn.mdeditor.data.dictionary

/**
 * 推薦的第三方辭書下載來源。
 *
 * **為什麼不讓 App 自己下載**：專案的硬規則是「資料不出裝置、只有使用者按『檢查更新』
 * 時才聯網」（`AGENTS.md` 第 5 條）。用系統瀏覽器開啟是使用者自己的動作，下載、
 * 解壓、匯入都在 App 之外完成；回到 App 時只是一份本機檔案，`INTERNET` 權限
 * 仍然只服務那一次版本查詢。要在 App 內直接抓檔，得先改產品承諾，不能順手加。
 *
 * **為什麼網址指向目錄而不是直連檔案**：FreeDict 的檔名帶日期
 * （`freedict-eng-zho-2024.10.10.stardict.tar.xz`），直連會在下次改版時 404，
 * 而按鈕一旦變成死連結，使用者只會覺得「這個 App 壞了」。目錄頁永遠有最新版，
 * 代價是多點一下。
 *
 * [format] 與 [entries] 刻意只放語言中立的事實（格式名、數量級），
 * 標題與說明句由 `ui/i18n` 依 [id] 換算——資料層不寫任何使用者看得見的句子。
 */
enum class DictionarySource(
    val id: String,
    val url: String,
    /** 檔案形態，例如 `StarDict`、`CEDICT`；匯入器兩種都認得。 */
    val format: String,
    /** 大約條目數，只拿來讓使用者判斷值不值得下載。 */
    val entries: Int
) {
    /** FreeDict 英漢：Wiktionary 轉出的英語→中文，用來補充 ECDICT 未收錄的詞條。 */
    FREEDICT_EN_ZH(
        id = "freedict-eng-zho",
        url = "https://download.freedict.org/dictionaries/eng-zho/",
        format = "StarDict",
        entries = 24_242
    ),

    /** FreeDict 法漢：內建法漢的來源。 */
    FREEDICT_FR_ZH(
        id = "freedict-fra-zho",
        url = "https://download.freedict.org/dictionaries/fra-zho/",
        format = "StarDict",
        entries = 10_047
    ),

    /** HanDeDict：漢德雙向，CEDICT 家族格式，App 的匯入器直接認得。 */
    HANDEDICT(
        id = "handedict",
        url = "https://handedict.zydeo.net/download",
        format = "CEDICT",
        entries = 100_000
    ),

    /** FreeDict 其他語對（瑞典語、俄語、印地語…）：一個入口看全部。 */
    FREEDICT_MORE(
        id = "freedict-more",
        url = "https://download.freedict.org/dictionaries/",
        format = "StarDict",
        entries = 0
    );

    companion object {
        fun fromId(id: String): DictionarySource? = entries.firstOrNull { it.id == id }
    }
}
