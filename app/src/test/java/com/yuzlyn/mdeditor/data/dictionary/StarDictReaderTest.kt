package com.yuzlyn.mdeditor.data.dictionary

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * StarDict 三件套的解析。
 *
 * 這裡的樣本是自己造的（`.ifo` + `.idx` + `.dict`），不是抓真的辭書： 真實詞庫幾十 MB，放進版控不現實，而真正容易寫錯的是「索引位移怎麼算」、
 * 「sametypesequence 的欄位怎麼切」、「標籤怎麼去」這三件事——用最小的樣本 就能把它們釘住。
 */
class StarDictReaderTest {

    private lateinit var dir: File

    @Before
    fun setUp() {
        dir =
            File.createTempFile("stardict", "dir").let { file ->
                file.delete()
                file.mkdirs()
                file
            }
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `純文字辭書的詞頭與釋義`() {
        val dict = dir.resolve("sample.dict")
        val blocks =
            listOf(
                "a fruit".toByteArray(StandardCharsets.UTF_8),
                "無線滑鼠".toByteArray(StandardCharsets.UTF_8),
            )
        val offsets = writeDict(dict, blocks)
        val idx =
            writeIndex(
                dir.resolve("sample.idx"),
                listOf("apple" to offsets[0], "mouse" to offsets[1]),
                blocks,
            )
        val ifo = writeIfo(dir.resolve("sample.ifo"), "Sample", 2, "m")

        val parsed = StarDictReader.parse(ifo, idx, dict, dir)

        assertEquals("Sample", parsed.name)
        assertEquals(2, parsed.entries.size)
        assertEquals("apple", parsed.entries[0].headword)
        assertEquals("a fruit", parsed.entries[0].definition)
        assertEquals("mouse", parsed.entries[1].headword)
        assertEquals("無線滑鼠", parsed.entries[1].definition)
    }

    @Test
    fun `HTML 標籤被去掉、實體被還原`() {
        val body = "<b>mouse</b><br/>n. 老鼠 &amp; 滑鼠&lt;2&gt;"
        val dict = dir.resolve("html.dict")
        val blocks = listOf(body.toByteArray(StandardCharsets.UTF_8))
        val offsets = writeDict(dict, blocks)
        val idx = writeIndex(dir.resolve("html.idx"), listOf("mouse" to offsets[0]), blocks)
        val ifo = writeIfo(dir.resolve("html.ifo"), null, 1, "h")

        val parsed = StarDictReader.parse(ifo, idx, dict, dir)

        assertEquals(1, parsed.entries.size)
        // <br/> 變換行、<b> 直接丟掉、&amp; 與 &lt; 還原成字元。
        assertEquals("mouse\nn. 老鼠 & 滑鼠<2>", parsed.entries[0].definition)
    }

    @Test
    fun `多欄位用 NUL 分隔，音標放進方括號`() {
        val dict = dir.resolve("multi.dict")
        val block =
            "n. 老鼠".toByteArray(StandardCharsets.UTF_8) +
                byteArrayOf(0) +
                "maʊs".toByteArray(StandardCharsets.UTF_8)
        val blocks = listOf(block)
        val offsets = writeDict(dict, blocks)
        val idx = writeIndex(dir.resolve("multi.idx"), listOf("mouse" to offsets[0]), blocks)
        val ifo = writeIfo(dir.resolve("multi.ifo"), null, 1, "mt")

        val parsed = StarDictReader.parse(ifo, idx, dict, dir)

        // 詞條本身不含音標，音標是第二個欄位；兩者都要留下來。
        assertEquals("mouse", parsed.entries[0].headword)
        assertEquals("n. 老鼠\n[maʊs]", parsed.entries[0].definition)
    }

    @Test
    fun `dictzip 會被解開再讀`() {
        val raw = dir.resolve("zipped.dict")
        val blocks = listOf("壓縮過的釋義".toByteArray(StandardCharsets.UTF_8))
        val offsets = writeDict(raw, blocks)
        val idx = writeIndex(dir.resolve("zipped.idx"), listOf("壓縮" to offsets[0]), blocks)
        val ifo = writeIfo(dir.resolve("zipped.ifo"), null, 1, "m")

        val dz = dir.resolve("zipped.dict.dz")
        GZIPOutputStream(dz.outputStream()).use { out -> out.write(raw.readBytes()) }
        raw.delete()

        val parsed = StarDictReader.parse(ifo, idx, dz, dir)

        assertEquals("壓縮", parsed.entries[0].headword)
        assertEquals("壓縮過的釋義", parsed.entries[0].definition)
        assertTrue("解壓後的暫存檔應該留在 workDir", dir.listFiles()!!.any { it.name.endsWith(".unpacked") })
    }

    @Test
    fun `64 位元位移的索引也讀得出來`() {
        val dict = dir.resolve("bits.dict")
        val blocks = listOf("second".toByteArray(StandardCharsets.UTF_8))
        val offsets = writeDict(dict, blocks)
        val idx = dir.resolve("bits.idx")
        val out = ByteArrayOutputStream()
        out.write("far".toByteArray(StandardCharsets.UTF_8))
        out.write(0)
        for (shift in 56 downTo 0 step 8) {
            out.write(((offsets[0] shr shift) and 0xFF).toInt())
        }
        val size = blocks[0].size
        for (shift in 24 downTo 0 step 8) {
            out.write((size shr shift) and 0xFF)
        }
        idx.writeBytes(out.toByteArray())
        val ifo = dir.resolve("bits.ifo")
        ifo.writeText(
            "StarDict's dict ifo file\nversion=2.4.2\nwordcount=1\n" +
                "idxoffsetbits=64\nsametypesequence=m\n",
            StandardCharsets.UTF_8,
        )

        val parsed = StarDictReader.parse(ifo, idx, dict, dir)

        assertEquals("far", parsed.entries[0].headword)
        assertEquals("second", parsed.entries[0].definition)
    }

    @Test
    fun `壞掉的索引不會讓整本讀成空`() {
        val dict = dir.resolve("broken.dict")
        val blocks = listOf("ok".toByteArray(StandardCharsets.UTF_8))
        val offsets = writeDict(dict, blocks)
        val idx = writeIndex(dir.resolve("broken.idx"), listOf("ok" to offsets[0]), blocks)
        val ifo = writeIfo(dir.resolve("broken.ifo"), null, 1, "m")
        // 索引指向檔案尾端之外：這一條要跳過，不能拋例外、也不能回空字典。
        idx.writeBytes(
            "ghost".toByteArray(StandardCharsets.UTF_8) +
                byteArrayOf(0) +
                byteArrayOf(0x7F, 0, 0, 0) +
                byteArrayOf(0, 0, 0, 4) +
                idx.readBytes()
        )

        val parsed = StarDictReader.parse(ifo, idx, dict, dir)

        assertEquals(listOf("ok"), parsed.entries.map { it.headword })
    }

    @Test
    fun `解析結果可以直接寫成詞庫包並查回來`() {
        val dict = dir.resolve("round.dict")
        val blocks =
            listOf(
                "n. 無線滑鼠".toByteArray(StandardCharsets.UTF_8),
                "n. 鍵盤".toByteArray(StandardCharsets.UTF_8),
            )
        val offsets = writeDict(dict, blocks)
        val idx =
            writeIndex(
                dir.resolve("round.idx"),
                listOf("mouse" to offsets[0], "keyboard" to offsets[1]),
                blocks,
            )
        val ifo = writeIfo(dir.resolve("round.ifo"), "Round Trip", 2, "m")

        val parsed = StarDictReader.parse(ifo, idx, dict, dir)
        val pack = dir.resolve("round.bin")
        DictionaryPack.write(pack, DictionaryKind.EN_ZH, parsed.name, parsed.entries)

        val info = DictionaryPack.readInfo(pack, "round", false)!!
        assertEquals(2, info.entryCount)
        DictionaryPack.open(pack, info).use { index ->
            // 走查詞面板真正用的那條路：先正規化，再二分查找。
            val hit = index.exact(DictionaryQuery.normalize("Mouse"))
            assertEquals(1, hit.size)
            assertEquals("mouse", hit[0].headword)
            assertEquals("n. 無線滑鼠", hit[0].definition)
        }
    }

    /**
     * 用真實辭書驗一次（可選）。
     *
     * 自己造的樣本只能證明「格式照我理解的方式運作」；真實檔案會夾著 `.idx.gz`、`.dict.dz`、`sametypesequence=h` 這種組合，還有帶
     * `<ol>`／`<font>` 的長 HTML。這條測試不進版控的資料，改成由環境變數指定資料夾：
     *
     * ```
     * SD_SAMPLE=/path/to/eng-zho ./gradlew testDebugUnitTest \
     *   --tests "com.yuzlyn.mdeditor.data.dictionary.StarDictReaderTest"
     * ```
     *
     * 沒給變數就直接略過，平常的 `./gradlew test` 不受影響。
     */
    @Test
    fun `真實 StarDict 詞庫`() {
        val path = System.getenv("SD_SAMPLE")?.takeIf { it.isNotBlank() } ?: return
        val source = File(path)
        val ifo = source.listFiles()!!.firstOrNull { it.name.endsWith(".ifo") }!!
        val base = ifo.name.removeSuffix(".ifo")
        fun find(vararg suffixes: String) =
            source.listFiles()!!.first { file ->
                suffixes.any { file.name.equals(base + it, ignoreCase = true) }
            }

        val parsed =
            StarDictReader.parse(
                ifo = ifo,
                idx = find(".idx", ".idx.gz"),
                dictFile = find(".dict", ".dict.dz"),
                workDir = dir,
            )

        assertTrue("詞條數應該接近 wordcount", parsed.entries.size > 20_000)
        val first = parsed.entries.first()
        assertTrue("詞頭不該是空的", first.headword.isNotBlank())
        // 這本的 sametypesequence 是 h：讀完必須是純文字，不能殘留角括號。
        assertTrue(
            "釋義裡不該還有 HTML 標籤：${first.definition.take(120)}",
            !first.definition.contains("<font") && !first.definition.contains("<div"),
        )
        assertEquals("'s", first.headword)
    }

    // ── 樣本產生 ────────────────────────────────────────────────────

    /** 依序把資料塊寫進 `.dict`，回傳每一塊的起始位移。 */
    private fun writeDict(target: File, blocks: List<ByteArray>): List<Long> {
        val offsets = ArrayList<Long>(blocks.size)
        var at = 0L
        target.outputStream().use { out ->
            blocks.forEach { block ->
                offsets += at
                out.write(block)
                at += block.size
            }
        }
        return offsets
    }

    /** `.idx`：詞 + NUL + 4 byte 位移 + 4 byte 長度，全部大端。 */
    private fun writeIndex(
        target: File,
        entries: List<Pair<String, Long>>,
        blocks: List<ByteArray>,
    ): File {
        val out = ByteArrayOutputStream()
        entries.forEachIndexed { index, (word, offset) ->
            out.write(word.toByteArray(StandardCharsets.UTF_8))
            out.write(0)
            for (shift in 24 downTo 0 step 8) {
                out.write(((offset shr shift) and 0xFF).toInt())
            }
            val size = blocks[index].size
            for (shift in 24 downTo 0 step 8) {
                out.write((size shr shift) and 0xFF)
            }
        }
        target.writeBytes(out.toByteArray())
        return target
    }

    private fun writeIfo(target: File, name: String?, count: Int, same: String): File {
        val text = buildString {
            append("StarDict's dict ifo file\n")
            append("version=2.4.2\n")
            if (name != null) append("bookname=").append(name).append('\n')
            append("wordcount=").append(count).append('\n')
            append("idxfilesize=0\n")
            append("sametypesequence=").append(same).append('\n')
        }
        target.writeText(text, StandardCharsets.UTF_8)
        return target
    }
}
