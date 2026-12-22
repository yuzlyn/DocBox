package com.yuzlyn.mdeditor.data.dictionary

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 词库的纯资料层测试：解析、正规化、排序与二分查找。
 *
 * 这一层刻意不碰 Android（文件用暂存目录），所以 `./gradlew test` 就能验证； 真机只剩“SAF 导入”与“文件写入”两段。
 */
class DictionaryTest {

    @Test
    fun `tsv headers and escaped newlines are parsed`() {
        val text =
            """
                # name: 我的英漢
                # kind: en-zh
                apple	n. 蘋果
                book	n. 書；書籍\n第二行
            """
                .trimIndent()

        val parsed = DictionaryParser.parse(text, "sample.tsv")

        assertEquals("我的英漢", parsed.name)
        assertEquals(DictionaryKind.EN_ZH, parsed.kind)
        assertEquals(2, parsed.entries.size)
        assertEquals("apple", parsed.entries[0].headword)
        assertEquals("n. 書；書籍\n第二行", parsed.entries[1].definition)
    }

    @Test
    fun `json accepts objects arrays and maps`() {
        val text =
            """
                {
                  "name": "Mes mots",
                  "kind": "fr-zh",
                  "entries": [
                    { "headword": "bonjour", "definition": "你好" },
                    ["mer", "海"],
                    ["nuit", "夜晚", "夜色"]
                  ]
                }
            """
                .trimIndent()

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
        // primaryTerm 只负责取出词，大小写留给 normalize；画面上才看得到原本的写法。
        assertEquals("Apple", DictionaryQuery.primaryTerm("  Apple, 蘋果 "))
        assertEquals("明月幾時有", DictionaryQuery.primaryTerm("明月幾時有，把酒問青天"))
        assertEquals("", DictionaryQuery.normalize(" … "))
    }

    @Test
    fun `kind is guessed from the selected script and the book language`() {
        // 汉字：英文书先给汉英、法文书先给汉法、中文书给汉语。
        assertEquals(DictionaryKind.ZH_EN, DictionaryQuery.guessKind("明月", "en"))
        assertEquals(DictionaryKind.ZH_FR, DictionaryQuery.guessKind("明月", "fr-FR"))
        assertEquals(DictionaryKind.ZH_ZH, DictionaryQuery.guessKind("明月", "zh"))
        assertEquals(DictionaryKind.FR_ZH, DictionaryQuery.guessKind("bonjour", "fr-FR"))
        assertEquals(DictionaryKind.EN_ZH, DictionaryQuery.guessKind("hello", "en"))
        assertEquals(DictionaryKind.EN_ZH, DictionaryQuery.guessKind("hello", null))
    }

    @Test
    fun `cedict family files import without conversion`() {
        // CC-CEDICT／CFDICT／HanDeDict 共用的格式：传统 简体 [拼音] /释义/。
        val text =
            """
                中國 中国 [Zhong1 guo2] /China/Middle Kingdom/
                滑鼠 滑鼠 [hua2 shu3] /mouse/
            """
                .trimIndent()

        val parsed = DictionaryParser.parse(text, "cfdict.u8")

        // 简繁不同的收两条，相同的只收一条。
        assertEquals(3, parsed.entries.size)
        assertTrue(parsed.entries.any { it.headword == "中国" && it.definition.contains("China") })
        assertTrue(parsed.entries.any { it.headword == "中國" })
        assertTrue(parsed.entries.any { it.headword == "滑鼠" && it.definition.contains("mouse") })
        // 方向交给导入对话框选，不在这里写死（同一格式可能是汉英也可能是汉法）。
        assertEquals(null, parsed.kind)
    }

    @Test
    fun `ecdict csv imports with quoted commas`() {
        val csv =
            """
                word,phonetic,definition,translation,pos
                apple,ˈæpl,a fruit,"苹果, 苹果树",n
                book,bʊk,,书,n
                cat,kæt,,猫,n
            """
                .trimIndent()

        val parsed = DictionaryParser.parse(csv, "ecdict.mini.csv")

        assertEquals(3, parsed.entries.size)
        val apple = parsed.entries.first { it.headword == "apple" }
        // 引号内的逗号不能被切成两栏，`\n` 也要还原成换行。
        assertTrue(apple.definition.contains("苹果, 苹果树"))
        assertTrue(apple.definition.startsWith("[ˈæpl]"))
        assertEquals(null, parsed.kind)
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
                entries =
                    listOf(
                        DictionaryEntry("Apple", "n. 蘋果"),
                        DictionaryEntry("apple", "n. 蘋果公司"),
                        DictionaryEntry("application", "n. 應用"),
                        DictionaryEntry("book", "n. 書"),
                        DictionaryEntry("", "空詞頭要忽略"),
                        DictionaryEntry("empty", "   "),
                    ),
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
                entries =
                    listOf(
                        DictionaryEntry("明月", "明亮的月亮"),
                        DictionaryEntry("青天", "藍色的天空"),
                        DictionaryEntry("明月幾時有", "蘇軾詞句"),
                    ),
            )
            val info = DictionaryPack.readInfo(file, "zh", true)!!
            DictionaryPack.open(file, info).use { index ->
                // 整串刚好是词条时走精确查。
                assertEquals("蘇軾詞句", index.lookup("明月幾時有").first().definition)
                // 长句里含已知词时，取最长的窗口。
                assertEquals("明亮的月亮", index.lookup("一輪明月照人").first().definition)
                assertTrue(index.lookup("完全查不到的字").isEmpty())
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `delimiter detection supports double colon and equals`() {
        val colon = DictionaryParser.parse("mer::海\nnuit::夜晚")
        assertEquals(2, colon.entries.size)

        val equals = DictionaryParser.parse("run=跑\nwalk=走")
        assertEquals(2, equals.entries.size)
        assertEquals("跑", equals.entries[0].definition)
    }

    @Test
    fun ecdictReadsQuotedNewlinesAndEscapedQuotes() {
        val input =
            "word,translation,definition\r\n" + "a,\"甲\r\n\"\"乙\"\"\",one\r\nb,,two\r\nc,丙,three"
        val entries = DictionaryParser.parse(input).entries
        assertEquals(listOf("甲\r\n\"乙\"", "two", "丙"), entries.map { it.definition })
        val error = runCatching { DictionaryParser.parse(input, limit = 2) }.exceptionOrNull()
        assertEquals(DictionaryError.TOO_LARGE, (error as DictionaryException).error)
    }

    @Test
    fun starDictKeepsBlockBoundariesAndDecodesEntitiesOnce() {
        val html = "<div>one<div>甲 &amp; 乙</div>two</div><p>&amp;lt; &copy;</p>"
        assertEquals("one\n甲 & 乙\ntwo\n&lt; ©", StarDictReader.stripMarkup(html))
    }

    @Test
    fun quotedCsvKeepsTheNameEmbeddedCommasAndLineBreaks() {
        val csv = "# name: Test\r\n\"a,b\",\"one\r\n\"\"two\"\"\"\r\nc,three,four"
        val parsed = DictionaryParser.parse(csv)
        assertEquals("Test", parsed.name)
        assertEquals("a,b", parsed.entries.first().headword)
        assertEquals("one\r\n\"two\"", parsed.entries.first().definition)
        assertEquals("three,four", parsed.entries.last().definition)
    }
}
