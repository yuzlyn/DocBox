package com.yuzlyn.mdeditor.data.dictionary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 內建四本詞庫包（英漢／法漢／漢英／漢法）的驗收：打開後必須真的查得到常見詞。
 *
 * 這四本不是文字檔，而是開發時用 [DictionaryAssetBuilderTest] 編好的
 * 二進位包；格式一旦寫錯，App 只會「查不到」而不會報錯，所以這裡直接
 * 把 assets 打開、走一次真正的二分查找。
 */
class BundledDictionaryTest {

    private fun unpack(name: String): File {
        val pack = File("src/main/assets/dictionaries/$name.bin")
        assertTrue("缺少詞庫包 $pack", pack.isFile)
        return pack
    }

    @Test
    fun `漢英詞庫查得到常用詞`() {
        val file = unpack("zh-en")
        val info = DictionaryPack.readInfo(file, "test-zh-en", true)
        assertEquals(DictionaryKind.ZH_EN, info?.kind)
        DictionaryPack.open(file, info!!).use { index ->
            val mouse = index.lookup("滑鼠")
            assertTrue("滑鼠應有英文釋義：$mouse", mouse.any {
                it.definition.contains("mouse", ignoreCase = true)
            })
            val china = index.lookup("中國")
            assertTrue("中國應有英文釋義：$china", china.any {
                it.definition.contains("China", ignoreCase = true)
            })
        }
    }

    @Test
    fun `英漢詞庫查得到常用詞`() {
        val file = unpack("en-zh")
        val info = DictionaryPack.readInfo(file, "test-en-zh", true)
        assertEquals(DictionaryKind.EN_ZH, info?.kind)
        // 舊的示範資料只有 520 條，這裡釘住「不是那個等級」。
        assertTrue("英漢詞庫條目太少：${info!!.entryCount}", info.entryCount > 20_000)
        DictionaryPack.open(file, info).use { index ->
            listOf("mouse", "keyboard", "algorithm").forEach { word ->
                assertTrue("$word 應該查得到", index.lookup(word).isNotEmpty())
            }
            // 釋義是 HTML 去標籤後的純文字，不該殘留角括號。
            val mouse = index.lookup("mouse").first().definition
            assertTrue("釋義不該有標籤：${mouse.take(80)}", !mouse.contains("<font"))
            // FreeDict 的條目是「英文釋義 + 中文對應」。只有英文的話，
            // 對中文使用者等於沒查——這條釘住中文必須真的存在。
            assertTrue(
                "釋義裡應該有中文：${mouse.take(200)}",
                mouse.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }
            )
        }
    }

    @Test
    fun `法漢詞庫查得到常用詞`() {
        val file = unpack("fr-zh")
        val info = DictionaryPack.readInfo(file, "test-fr-zh", true)
        assertEquals(DictionaryKind.FR_ZH, info?.kind)
        assertTrue("法漢詞庫條目太少：${info!!.entryCount}", info.entryCount > 9_000)
        DictionaryPack.open(file, info).use { index ->
            assertTrue("bonjour 應該查得到", index.lookup("bonjour").isNotEmpty())
        }
    }

    @Test
    fun `英英詞庫查得到常用詞`() {
        val file = unpack("en-en")
        val info = DictionaryPack.readInfo(file, "test-en-en", true)
        assertEquals(DictionaryKind.EN_EN, info?.kind)
        // WordNet 三萬多個 synset 展開之後是十八萬條；舊的示範資料只有 117 條。
        assertTrue("英英詞庫條目太少：${info!!.entryCount}", info.entryCount > 150_000)
        DictionaryPack.open(file, info).use { index ->
            val mouse = index.lookup("mouse")
            assertTrue("mouse 應該查得到", mouse.isNotEmpty())
            assertTrue(
                "mouse 的釋義應該提到 rodent：${mouse.first().definition.take(120)}",
                mouse.any { it.definition.contains("rodent", ignoreCase = true) }
            )
            assertTrue("algorithm 應該查得到", index.lookup("algorithm").isNotEmpty())
        }
    }

    @Test
    fun `漢語詞庫查得到常用詞`() {
        val file = unpack("zh-zh")
        val info = DictionaryPack.readInfo(file, "test-zh-zh", true)
        assertEquals(DictionaryKind.ZH_ZH, info?.kind)
        assertTrue("漢語詞庫條目太少：${info!!.entryCount}", info.entryCount > 300_000)
        DictionaryPack.open(file, info).use { index ->
            val moon = index.lookup("明月")
            assertTrue("明月 應該查得到", moon.isNotEmpty())
            assertTrue(
                "明月 的釋義應該提到月亮：${moon.first().definition.take(80)}",
                moon.any { it.definition.contains("月亮") }
            )
            // 注音（ㄅㄆㄇ）：釋義開頭是 `[ㄇㄧㄥˊ ㄩㄝˋ]` 這種寫法。
            // 使用者要的是「看得到注音」，不是「看得到拼音」，這條釘住它。
            val reading = moon.first().definition.takeWhile { it != ']' }
            assertTrue("明月 應該有注音：${moon.first().definition.take(40)}",
                reading.any { it in '\u3105'..'\u3129' })
            // 現代詞也要有：音乐在舊的新華詞語表裡根本不存在（繁體「音樂」靠
            // DictionaryStore 的繁簡回退，這裡是詞庫層，只能用簡體查）。
            val music = index.lookup("音乐")
            assertTrue("音乐 應該查得到", music.isNotEmpty())
            assertTrue("音乐 應該有注音", music.first().definition.takeWhile { it != ']' }
                .any { it in '\u3105'..'\u3129' })
            // 單字也要有：詞語表只有 299 個單字頭，靠的是另一份字典。
            // 注意這本是簡體（新華字典）；繁體「燈」靠 trad-simp 映射在查詢層回退，
            // 那一層在 `DictionaryStore`，JVM 測試碰不到。
            assertTrue("單字「灯」應該查得到", index.lookup("灯").isNotEmpty())
        }
    }

    @Test
    fun `漢法詞庫查得到常用詞`() {
        val file = unpack("zh-fr")
        val info = DictionaryPack.readInfo(file, "test-zh-fr", true)
        assertEquals(DictionaryKind.ZH_FR, info?.kind)
        DictionaryPack.open(file, info!!).use { index ->
            val china = index.lookup("中國")
            assertTrue("中國應有法文釋義：$china", china.any {
                it.definition.contains("Chine", ignoreCase = true)
            })
        }
    }
}

/**
 * 繁 → 简映射表本身。
 *
 * 汉语词典是简体，而介面是繁體；查「燈」「電腦」时全靠这张表回退。
 * 它只是 assets 里的一个文本档，读起来不需要 Android，正好可以钉住。
 */
class TradSimpMapTest {

    private fun load(): Map<Char, Char> {
        val candidates = listOf(
            File("src/main/assets/dictionaries/trad-simp.tsv"),
            File("app/src/main/assets/dictionaries/trad-simp.tsv")
        )
        val file = candidates.firstOrNull { it.isFile } ?: error("缺少 trad-simp.tsv")
        val map = HashMap<Char, Char>()
        file.forEachLine { line ->
            val tab = line.indexOf('\t')
            if (tab == 1 && line.length >= 3) map[line[0]] = line[tab + 1]
        }
        return map
    }

    private fun convert(text: String): String {
        val map = load()
        return text.map { map[it] ?: it }.joinToString("")
    }

    @Test
    fun `繁體常用字換得到簡體`() {
        assertEquals("灯", convert("燈"))
        assertEquals("电脑", convert("電腦"))
        assertEquals("台湾", convert("臺灣"))
        // 本來就是簡體的字不該被動到。
        assertEquals("山水", convert("山水"))
    }

    @Test
    fun `映射表不是一對一硬套`() {
        val map = load()
        assertTrue("映射表太小，可能只抓到半份資料：${map.size}", map.size > 2_000)
        // 常見異體不該把「著」直接換掉——它在繁體裡本來就常用。
        // （CC-CEDICT 的多數決會決定它留不留下，這裡只要求表的規模合理。）
    }
}
