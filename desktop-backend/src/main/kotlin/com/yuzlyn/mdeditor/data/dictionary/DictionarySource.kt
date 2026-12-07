package com.yuzlyn.mdeditor.data.dictionary

/**
 * 推荐的第三方辞书下载来源。
 *
 * **为什么不让 App 自己下载**：项目的硬规则是“资料不出装置、只有用户按‘检查更新’
 * 时才联网”（`AGENTS.md` 第 5 条）。用系统浏览器开启是用户自己的动作，下载、
 * 解压、导入都在 App 之外完成；回到 App 时只是一份本机文件，`INTERNET` 权限
 * 仍然只服务那一次版本查询。要在 App 内直接抓档，得先改产品承诺，不能顺手加。
 *
 * **为什么网址指向目录而不是直连文件**：FreeDict 的档名带日期
 * （`freedict-eng-zho-2024.10.10.stardict.tar.xz`），直连会在下次改版时 404，
 * 而按钮一旦变成死连结，用户只会觉得“这个 App 坏了”。目录页永远有最新版，
 * 代价是多点一下。
 *
 * [format] 与 [entries] 刻意只放语言中立的事实（格式名、数量级），
 * 标题与说明句由 `ui/i18n` 依 [id] 换算——资料层不写任何用户看得见的句子。
 */
enum class DictionarySource(
    val id: String,
    val url: String,
    /** 文件形态，例如 `StarDict`、`CEDICT`；导入器两种都认得。 */
    val format: String,
    /** 大约条目数，只拿来让用户判断值不值得下载。 */
    val entries: Int
) {
    /** FreeDict 英汉：Wiktionary 转出的英语→中文，内建英汉的来源就是它。 */
    FREEDICT_EN_ZH(
        id = "freedict-eng-zho",
        url = "https://download.freedict.org/dictionaries/eng-zho/",
        format = "StarDict",
        entries = 24_242
    ),

    /** FreeDict 法汉：内建法汉的来源。 */
    FREEDICT_FR_ZH(
        id = "freedict-fra-zho",
        url = "https://download.freedict.org/dictionaries/fra-zho/",
        format = "StarDict",
        entries = 10_047
    ),

    /** HanDeDict：汉德双向，CEDICT 家族格式，App 的导入器直接认得。 */
    HANDEDICT(
        id = "handedict",
        url = "https://handedict.zydeo.net/download",
        format = "CEDICT",
        entries = 100_000
    ),

    /** FreeDict 其他语对（瑞典语、俄语、印地语…）：一个入口看全部。 */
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
