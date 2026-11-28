package com.yuzlyn.mdeditor.data.dictionary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * 詞庫的純資料層測試：解析、正規化、排序與二分查找。
 *
 * 這一層刻意不碰 Android（檔案用暫存目錄），所以 `./gradlew test` 就能驗證；
 * 真機只剩「SAF 匯入」與「檔案寫入」兩段。
 */
class DictionaryTest {

    @Test
    fun `tsv headers and escaped newlines are parsed`() {
        val text = """
            # name: 我的英漢
            # kind: en-zh
            apple	n. 蘋果
            book	n. 書；書籍\n第二行
        """.trimIndent()

        val parsed = DictionaryParser.parse(text, "sample.tsv")

        assertEquals("我的英漢", parsed.name)
        assertEquals(DictionaryKind.EN_ZH, parsed.kind)
        assertEquals(2, parsed.entries.size)
        assertEquals("apple", parsed.entries[0].headword)
        assertEquals("n. 書；書籍\n第二行", parsed.entries[1].definition)
    }

    @Test
    fun `json accepts objects arrays and maps`() {
        val text = """
            {
              "name": "Mes mots",
              "kind": "fr-zh",
              "entries": [
                { "headword": "bonjour", "definition": "你好" },
                ["mer", "海"],
                ["nuit", "夜晚", "夜色"]
              ]
            }
        """.trimIndent()

        val parsed = DictionaryParser.parse(text, "fr.json")

        assertEquals(DictionaryKind.FR_ZH, parsed.kind)
        assertEquals("Mes mots", parsed.name)
        assertEquals(3, parsed.entries.size)
        assertEquals("夜晚\n夜色", parsed.entries[2].definition)
    }

    @Test
    fun `broken json reports a code instead of throwing a parser exception`() {
        try {
            DictionaryParser.parse("{ \"entries\": [ }", "bad.json")
            fail("應該要拋出 DictionaryException")
        } catch (failure: DictionaryException) {
            assertEquals(DictionaryError.BAD_JSON, failure.error)
        }
    }

    @Test
    fun `query normalisation strips punctuation and case but keeps accents`() {
        assertEquals("apple", DictionaryQuery.normalize("  「Apple」, "))
        assertEquals("café", DictionaryQuery.normalize("Café."))
        // primaryTerm 只負責取出詞，大小寫留給 normalize；畫面上才看得到原本的寫法。
        assertEquals("Apple", DictionaryQuery.primaryTerm("  Apple, 蘋果 "))
        assertEquals("明月幾時有", DictionaryQuery.primaryTerm("明月幾時有，把酒問青天"))
        assertEquals("", DictionaryQuery.normalize(" … "))
    }

    @Test
    fun `kind is guessed from the selected script and the book language`() {
        assertEquals(DictionaryKind.ZH_ZH, DictionaryQuery.guessKind("明月", "en"))
        assertEquals(DictionaryKind.FR_ZH, DictionaryQuery.guessKind("bonjour", "fr-FR"))
        assertEquals(DictionaryKind.EN_ZH, DictionaryQuery.guessKind("hello", "en"))
        assertEquals(DictionaryKind.EN_ZH, DictionaryQuery.guessKind("hello", null))
    }

    @Test
    fun `binary pack supports exact lookup and prefix suggestions`() {
        val dir = Files.createTempDirectory("dict").toFile()
        val file = File(dir, "sample.bin")
        try {
            DictionaryPack.write(
                dest = file,
                kind = DictionaryKind.EN_ZH,
                name = "Sample",
                entries = listOf(
                    DictionaryEntry("Apple", "n. 蘋果"),
                    DictionaryEntry("apple", "n. 蘋果公司"),
                    DictionaryEntry("application", "n. 應用"),
                    DictionaryEntry("book", "n. 書"),
                    DictionaryEntry("", "空詞頭要忽略"),
                    DictionaryEntry("empty", "   ")
                )
            )

            val info = DictionaryPack.readInfo(file, "sample", false)
            assertNotNull(info)
            assertEquals(4, info!!.entryCount)
            assertEquals(DictionaryKind.EN_ZH, info.kind)
            assertEquals("Sample", info.name)

            DictionaryPack.open(file, info).use { index ->
                val hits = index.exact("apple", 4)
                assertEquals(2, hits.size)
                assertTrue(hits.any { it.definition.contains("蘋果公司") })

                val suggestions = index.suggest("app", 6)
                assertTrue(suggestions.contains("application"))
                assertTrue(suggestions.any { it.equals("apple", ignoreCase = true) })

                assertTrue(index.exact("missing", 4).isEmpty())
                assertTrue(index.suggest("zzz", 4).isEmpty())
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `cjk phrase falls back to the longest known window`() {
        val dir = Files.createTempDirectory("dict-cjk").toFile()
        val file = File(dir, "zh.bin")
        try {
            DictionaryPack.write(
                dest = file,
                kind = DictionaryKind.ZH_ZH,
                name = null,
                entries = listOf(
                    DictionaryEntry("明月", "明亮的月亮"),
                    DictionaryEntry("青天", "藍色的天空"),
                    DictionaryEntry("明月幾時有", "蘇軾詞句")
                )
            )
            val info = DictionaryPack.readInfo(file, "zh", true)!!
            DictionaryPack.open(file, info).use { index ->
                // 整串剛好是詞條時走精確查。
                assertEquals("蘇軾詞句", index.lookup("明月幾時有").first().definition)
                // 長句裡含已知詞時，取最長的窗口。
                assertEquals("明亮的月亮", index.lookup("一輪明月照人").first().definition)
                assertTrue(index.lookup("完全查不到的字").isEmpty())
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `builtin assets parse and answer the demo words`() {
        // 測試工作目錄是 app/；從 repo 根跑時多試一個候選，路徑寫死會讓 CI 直接爆。
        fun asset(name: String): File {
            val candidates = listOf(
                File("src/main/assets/dictionaries/$name"),
                File("app/src/main/assets/dictionaries/$name")
            )
            return candidates.firstOrNull { it.isFile }
                ?: error("找不到內建辭書 $name（工作目錄 ${File(".").absolutePath}）")
        }

        val enZh = DictionaryParser.parse(asset("en-zh.tsv").readText(), "en-zh.tsv")
        assertTrue("英漢辭書條目太少：${enZh.entries.size}", enZh.entries.size > 200)
        assertEquals(DictionaryKind.EN_ZH, DictionaryQuery.guessKind("apple", "en"))

        val enEn = DictionaryParser.parse(asset("en-en.tsv").readText(), "en-en.tsv")
        assertTrue(enEn.entries.any { it.headword == "apple" })

        val frZh = DictionaryParser.parse(asset("fr-zh.tsv").readText(), "fr-zh.tsv")
        assertTrue(frZh.entries.any { it.headword == "bonjour" })

        val zhZh = DictionaryParser.parse(asset("zh-zh.tsv").readText(), "zh-zh.tsv")
        assertTrue(zhZh.entries.any { it.headword == "明月" })
    }

    @Test
    fun `delimiter detection supports double colon and equals`() {
        val colon = DictionaryParser.parse("mer::海\nnuit::夜晚")
        assertEquals(2, colon.entries.size)

        val equals = DictionaryParser.parse("run=跑\nwalk=走")
        assertEquals(2, equals.entries.size)
        assertEquals("跑", equals.entries[0].definition)
    }
}
