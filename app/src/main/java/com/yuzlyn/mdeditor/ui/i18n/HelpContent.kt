package com.yuzlyn.mdeditor.ui.i18n

import com.yuzlyn.mdeditor.data.settings.AppLanguage

/** 說明頁使用倉庫原文，預設跟隨應用程式的顯示語言。 */
internal enum class Readme(val fileName: String, val language: AppLanguage) {
    ZH_TW("README.zh-TW.md", AppLanguage.ZH_TW),
    ZH_CN("README.zh-CN.md", AppLanguage.ZH_CN),
    EN_US("README.md", AppLanguage.EN_US),
    FR_FR("README.fr-FR.md", AppLanguage.FR_FR);

    companion object {
        fun forLanguage(language: AppLanguage): Readme {
            val resolved = language.resolved()
            return entries.firstOrNull { it.language == resolved } ?: EN_US
        }
    }
}

data class HelpDoc(
    val credit: String,
    val updateNotice: String,
    val dictionaryNotice: String,
    val licenseNotice: String,
    val linksTitle: String,
    val repoLabel: String,
    val githubLabel: String,
) {
    fun renderReadme(source: String, appVersion: String): String = buildString {
        // 遠端徽章需要連線。正文、表格、程式碼及本機截圖保留原有 Markdown。
        source
            .lineSequence()
            .filterNot { it.startsWith("[![") && "img.shields.io/" in it }
            .forEach { appendLine(it) }
        appendLine()
        appendLine("## $linksTitle")
        appendLine()
        appendLine("[$repoLabel]($PROJECT_REPO_URL) · [$githubLabel]($AUTHOR_GITHUB_URL)")
        for (notice in listOf(credit, updateNotice, dictionaryNotice, licenseNotice, appVersion)) {
            appendLine()
            appendLine(notice)
        }
    }
}

/**
 * 專案與作者的公開資訊。
 *
 * 說明頁的頁尾與作者頁都從這裡拿。要更新個人資料只改這一處—— 分散在各個畫面裡的話，下次改信箱就會漏掉一頁。
 */
const val PROJECT_REPO_URL = "https://github.com/yuzlyn/DocBox"

/** 版本頁：檢查更新失敗時的備援入口，也是下載 APK 的說明頁。 */
const val PROJECT_RELEASES_URL = "$PROJECT_REPO_URL/releases/latest"

const val AUTHOR_GITHUB_URL = "https://github.com/yuzlyn"
const val AUTHOR_GITHUB_USER = "yuzlyn"
const val AUTHOR_EMAIL = "cebrayu@qq.com"

fun AppLanguage.helpDoc(): HelpDoc =
    when (this.resolved()) {
        AppLanguage.SYSTEM -> ZhTwHelp
        AppLanguage.ZH_TW -> ZhTwHelp
        AppLanguage.ZH_CN -> ZhCnHelp
        AppLanguage.EN_US -> EnUsHelp
        AppLanguage.FR_FR -> FrFrHelp
    }

private val ZhTwHelp =
    HelpDoc(
        credit =
            "桌面圖示的字形取自 hanzi-glyphs-svg（漢典摹本 CC0；JGW 甲骨骨架 1,203 條 CC BY 4.0，Li Qing-sheng、Bian Yu-lin，DOI 10.5281/zenodo.22467946）。",
        updateNotice =
            "更新檢查只在你按下按鈕時連上 GitHub 的公開介面，詢問最新版本號；不會上傳筆記、檔名或任何本機資料。選用線上書源時，匯入、搜尋、封面、閱讀與下載會連線。只有主動搜尋書源才會傳送搜尋字詞。",
        dictionaryNotice =
            "詞庫是裝置上的檔案：內建六部辭書——英英取自 WordNet 3.0（18.6 萬條義項）、漢語取自新華字典與現代漢語詞典（33.5 萬條，條目附注音）、漢英取自 CC-CEDICT（20.3 萬條）、漢法取自 CFDICT（8.1 萬條）、英漢以 ECDICT 為主（約 40.5 萬條，部分附中文詞解和用法），法漢取自 FreeDict（2.4 萬條）。繁體字查漢語時會自動換成簡體再查一次。詞庫管理頁的「取得更多辭書」會用瀏覽器開啟下載頁，抓回來的壓縮包（zip／tar.xz）或 StarDict 三件套都能直接匯入。查詞只在這一台裝置上比對，選取的字不會被送去任何地方。",
        licenseNotice = "本程式依 GNU 通用公共許可證第 3 版（或更新版本）授權；完整條文見專案倉庫的 LICENSE。",
        linksTitle = "專案連結",
        repoLabel = "專案倉庫",
        githubLabel = "yuzlyn",
    )

private val ZhCnHelp =
    HelpDoc(
        credit =
            "桌面图标字形取自 hanzi-glyphs-svg（汉典摹本 CC0；JGW 甲骨骨架 1,203 条 CC BY 4.0，Li Qing-sheng、Bian Yu-lin，DOI 10.5281/zenodo.22467946）。",
        updateNotice =
            "更新检查只在你按下按钮时连上 GitHub 的公开接口，询问最新版本号；不会上传笔记、文件名或任何本机数据。选用在线书源时，导入、搜索、封面、阅读与下载会联网。只有主动搜索书源才会发送搜索词。",
        dictionaryNotice =
            "词库是设备上的文件：内置六部辞书——英英取自 WordNet 3.0（18.6 万条义项）、汉语取自新华字典与现代汉语词典（33.5 万条，条目附注音）、汉英取自 CC-CEDICT（20.3 万条）、汉法取自 CFDICT（8.1 万条）、英汉以 ECDICT 为主（约 40.5 万条，部分附中文词解和用法），法汉取自 FreeDict（2.4 万条）。繁体字查汉语时会自动换成简体再查一次。词库管理页的「获取更多辞书」会用浏览器打开下载页，抓回来的压缩包（zip／tar.xz）或 StarDict 三个文件都能直接导入。查词只在这一台设备上比对，选取的字不会被送到任何地方。",
        licenseNotice = "本程序依 GNU 通用公共许可证第 3 版（或更新版本）授权；完整条文见项目仓库的 LICENSE。",
        linksTitle = "项目链接",
        repoLabel = "项目仓库",
        githubLabel = "yuzlyn",
    )

private val EnUsHelp =
    HelpDoc(
        credit =
            "Launcher icon glyphs from hanzi-glyphs-svg (Handian tracings CC0; 1,203 JGW oracle skeletons CC BY 4.0 by Li Qing-sheng and Bian Yu-lin, DOI 10.5281/zenodo.22467946).",
        updateNotice =
            "The update check contacts GitHub's public API only when you press the button, asking for the latest version number. It never uploads notes, file names, or any other local data. Optional book sources use the network for imports, covers, reading and downloads. Only explicit online searches send your query.",
        dictionaryNotice =
            "Dictionaries are local files: six built-ins — EN–EN from WordNet 3.0 (186k senses), ZH–ZH from the Xinhua and Modern Chinese dictionaries (335k entries, with Zhuyin), ZH–EN from CC-CEDICT (203k), ZH–FR from CFDICT (81k), EN–ZH primarily from ECDICT (about 405k entries, some with Chinese explanations and usage notes), and FR–ZH from FreeDict (24k). Traditional Chinese lookups fall back to simplified automatically. “Get more dictionaries” opens the download page in your browser; the archive (zip/tar.xz) or a StarDict trio can then be imported directly. Look-ups are matched on this device only; the selected text is never sent anywhere.",
        licenseNotice =
            "DocBox is free software, licensed under the GNU General Public License v3 or later. The full text is in the repository’s LICENSE file.",
        linksTitle = "Project links",
        repoLabel = "Repository",
        githubLabel = "yuzlyn",
    )

private val FrFrHelp =
    HelpDoc(
        credit =
            "Glyphes des icônes de lancement : hanzi-glyphs-svg (tracés Handian CC0 ; 1 203 squelettes oracle JGW CC BY 4.0, Li Qing-sheng et Bian Yu-lin, DOI 10.5281/zenodo.22467946).",
        updateNotice =
            "La vérification des mises à jour ne contacte l’API publique de GitHub que lorsque vous appuyez sur le bouton, pour demander le dernier numéro de version. Elle ne transmet ni vos notes, ni vos noms de fichiers, ni aucune autre donnée locale. Les sources utilisent le réseau pour les imports, les couvertures, la lecture et les téléchargements. Seule la recherche en ligne envoie votre requête.",
        dictionaryNotice =
            "Les dictionnaires sont des fichiers locaux : six intégrés — ANG–ANG issu de WordNet 3.0 (186 000 sens), CHI–CHI des dictionnaires Xinhua et de chinois moderne (335 000 entrées, avec zhuyin), CHI–ANG de CC-CEDICT (203 000), CHI–FRA de CFDICT (81 000), ANG–CHI principalement issu d’ECDICT (environ 405 000 entrées, certaines avec des explications en chinois et des exemples), FRA–CHI de FreeDict (24 000). Les recherches en chinois traditionnel basculent automatiquement vers le simplifié. « Obtenir d’autres dictionnaires » ouvre la page de téléchargement ; l’archive (zip/tar.xz) ou les trois fichiers StarDict s’importent ensuite directement. La recherche s’effectue uniquement sur cet appareil ; le texte sélectionné n’est jamais envoyé.",
        licenseNotice =
            "DocBox est un logiciel libre, sous licence GNU GPL v3 ou ultérieure. Le texte complet se trouve dans le fichier LICENSE du dépôt.",
        linksTitle = "Liens du projet",
        repoLabel = "Dépôt",
        githubLabel = "yuzlyn",
    )
