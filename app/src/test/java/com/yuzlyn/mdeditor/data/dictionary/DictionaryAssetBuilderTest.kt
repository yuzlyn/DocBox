package com.yuzlyn.mdeditor.data.dictionary

import java.io.File
import org.junit.Test

/**
 * 開發用工具：把外部詞庫來源編成 `assets/dictionaries` 的詞庫包。
 *
 * 平常的 `./gradlew test` 不會做任何事；要更新詞庫時才明確指定：
 *
 * ```
 * BUILD_DICTS=1 ./gradlew testDebugUnitTest \
 *   --tests "com.yuzlyn.mdeditor.data.dictionary.DictionaryAssetBuilderTest"
 * ```
 *
 * 為什麼要在 JVM 上先編好：CC-CEDICT 有 20 萬條、十幾 MB 文字。若在手機上 第一次查詞才解析、排序，會同時吃掉大量記憶體並讓面板卡住好幾秒； 這裡用同一份
 * [DictionaryPack] 產生二進位檔，App 第一次只負責複製。
 */
class DictionaryAssetBuilderTest {

    @Test
    fun buildBundledPacks() {
        val target = System.getenv("BUILD_DICTS")
        if (target != "1" && target != "en-zh") return
        buildEnglishChinese()
        if (target == "en-zh") return
        // 漢英／漢法：CC-CEDICT 與 CFDICT 轉出來的 TSV。
        buildFromTsv("zh-en", DictionaryKind.ZH_EN)
        buildFromTsv("zh-fr", DictionaryKind.ZH_FR)
        // 英英：WordNet 3.0（18.6 萬條義項），內建原本只有 117 條。
        buildFromTsv("en-en", DictionaryKind.EN_EN)
        // 漢語：新華字典的單字 + 詞語（28 萬條），原本只有 178 條。
        buildFromTsv("zh-zh", DictionaryKind.ZH_ZH)
        val french = starDictEntries("fra-zho", "fr-zh-extra")
        write("fr-zh", DictionaryKind.FR_ZH, null, french)
    }

    /**
     * 內建詞庫的條目上限。
     *
     * 比 [DictionaryParser.MAX_ENTRIES] 寬：這個數字是「使用者在手機上匯入」 的護欄，而這裡是在開發機上一次跑完就結束，不需要為手機的記憶體留餘裕。 漢語 28
     * 萬條就是靠它才編得進來。
     */
    private val buildLimit = 500_000

    /** WordNet 的 TSV 有 22MB，超過手機匯入用的 16MB 字元上限。 */
    private val buildChars = 48 * 1024 * 1024

    private fun buildFromTsv(name: String, kind: DictionaryKind) {
        write(name, kind, null, tsvEntries(name))
    }

    private fun tsvEntries(name: String): List<DictionaryEntry> {
        val source = File("../build/dict-src/$name.tsv")
        check(source.isFile) { "缺少詞庫來源：${source.absolutePath}" }
        return DictionaryParser.parse(source.readText(), name, buildLimit, buildChars).entries
    }

    private fun buildEnglishChinese() {
        val primary = tsvEntries("en-zh")
        check(primary.size > 390_000) { "英漢主詞庫不完整" }
        // 只用舊詞庫補缺，避免同一個單字又出現一大段英文。
        val known = primary.mapTo(HashSet()) { DictionaryQuery.normalize(it.headword) }
        val extra =
            starDictEntries("eng-zho", "en-zh-extra").filter {
                DictionaryQuery.normalize(it.headword) !in known
            }
        val entries = primary + extra
        check(
            entries.all {
                it.definition.codePoints().anyMatch { cp ->
                    Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN
                }
            }
        ) {
            "英漢詞條缺少中文釋義"
        }
        write("en-zh", DictionaryKind.EN_ZH, null, entries)
    }

    /**
     * 直接吃 FreeDict 的 `.ifo` + `.idx.gz` + `.dict.dz`。
     *
     * 走 [StarDictReader] 而不是自己再寫一份解析：匯入時走哪條路，編詞庫包時就走哪條， 兩邊的釋義格式才會一致（例如 HTML 去標籤、中文獨立成行）。
     *
     * [extra] 是可選的補充 TSV（CEDICT 家族反查）：只補主辭書**沒收錄**的詞頭。 不覆蓋既有詞條——FreeDict 的釋義比「小鼠
     * [xiǎo shǔ]」這種反查結果完整得多。
     */
    private fun starDictEntries(sourceDir: String, extra: String): List<DictionaryEntry> {
        val dir = File("../build/sd-real/$sourceDir")
        val ifo = dir.listFiles()?.firstOrNull { it.name.endsWith(".ifo") }
        check(ifo != null) { "缺少詞庫來源：${dir.absolutePath}" }
        val base = ifo.name.removeSuffix(".ifo")
        fun find(vararg suffixes: String): File =
            dir.listFiles()!!.first { file ->
                suffixes.any { file.name.equals(base + it, ignoreCase = true) }
            }
        val work = File("build/tmp/dict-build").apply { mkdirs() }
        val parsed =
            StarDictReader.parse(
                ifo = ifo,
                idx = find(".idx", ".idx.gz"),
                dictFile = find(".dict", ".dict.dz"),
                workDir = work,
            )
        val entries = ArrayList<DictionaryEntry>(parsed.entries)
        if (File("../build/dict-src/$extra.tsv").isFile) {
            val known = parsed.entries.mapTo(HashSet()) { DictionaryQuery.normalize(it.headword) }
            entries += tsvEntries(extra).filter { DictionaryQuery.normalize(it.headword) !in known }
        }
        return entries
    }

    private fun write(
        name: String,
        kind: DictionaryKind,
        title: String?,
        entries: List<DictionaryEntry>,
    ) {
        val bin = File("build/tmp/$name.bin")
        bin.parentFile?.mkdirs()
        DictionaryPack.write(bin, kind, title, entries)

        val target = File("src/main/assets/dictionaries/$name.bin")
        target.parentFile?.mkdirs()
        bin.copyTo(target, overwrite = true)
        bin.delete()
        println("built $name: ${entries.size} entries -> ${target.length()} bytes")
    }
}
