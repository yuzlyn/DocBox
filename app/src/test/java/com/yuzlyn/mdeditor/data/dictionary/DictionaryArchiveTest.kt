package com.yuzlyn.mdeditor.data.dictionary

import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 壓縮包的展開。
 *
 * 這一段特別值得釘住：FreeDict 這個最大的免費多語辭書站**只**發佈 `.tar.xz`， 手機內建工具打不開；如果這裡壞了，等於整條匯入路在手機上走不通，
 * 而且錯誤會表現成「格式不認得」，看不出是解壓的問題。
 */
class DictionaryArchiveTest {

    private lateinit var dir: File

    @Before
    fun setUp() {
        dir =
            File.createTempFile("dict-archive", "dir").let { file ->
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
    fun `zip 只撈出三件套，圖片與發音丢掉`() {
        val zip = dir.resolve("pack.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            listOf(
                    "pack/sample.ifo" to "StarDict's dict ifo file\n",
                    "pack/sample.idx" to "idx",
                    "pack/sample.dict" to "dict",
                    "pack/res/click.wav" to "wav",
                    "pack/README" to "readme",
                )
                .forEach { (name, body) ->
                    out.putNextEntry(ZipEntry(name))
                    out.write(body.toByteArray(StandardCharsets.UTF_8))
                    out.closeEntry()
                }
        }

        val files = DictionaryArchive.expand(zip, dir.resolve("out"))

        assertEquals(
            listOf("sample.dict", "sample.idx", "sample.ifo"),
            files.map { it.name }.sorted(),
        )
        // 檔名必須原樣保留：三件套就是靠同名配對的。
        assertEquals("idx", files.first { it.name == "sample.idx" }.readText())
    }

    @Test
    fun `tar 加 gzip 也讀得出來`() {
        val tarGz = dir.resolve("pack.tar.gz")
        GZIPOutputStream(tarGz.outputStream()).use { gz ->
            TarArchiveOutputStream(gz).use { tar ->
                listOf("a.ifo" to "ifo", "a.idx" to "idx", "a.dict" to "dict").forEach {
                    (name, body) ->
                    val bytes = body.toByteArray(StandardCharsets.UTF_8)
                    tar.putArchiveEntry(TarArchiveEntry(name).apply { size = bytes.size.toLong() })
                    tar.write(bytes)
                    tar.closeArchiveEntry()
                }
            }
        }

        val files = DictionaryArchive.expand(tarGz, dir.resolve("out"))

        assertEquals(listOf("a.dict", "a.idx", "a.ifo"), files.map { it.name }.sorted())
    }

    @Test
    fun `壓縮包裡一個詞庫檔都沒有時回報缺檔`() {
        val zip = dir.resolve("empty.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("only.txt"))
            out.write("nothing".toByteArray())
            out.closeEntry()
        }

        val failure =
            runCatching { DictionaryArchive.expand(zip, dir.resolve("out")) }.exceptionOrNull()

        assertTrue(failure is DictionaryException)
        assertEquals(DictionaryError.MISSING_FILES, (failure as DictionaryException).error)
    }

    @Test
    fun `副檔名與 zip magic 都認得出來`() {
        val tarXz = dir.resolve("freedict-eng-zho.stardict.tar.xz")
        tarXz.writeText("not really an archive")
        assertTrue(DictionaryArchive.isArchive(tarXz))

        val zip = dir.resolve("no-extension")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("x.ifo"))
            out.closeEntry()
        }
        assertTrue("沒有副檔名的 zip 要靠 magic 認", DictionaryArchive.isArchive(zip))

        val plain = dir.resolve("plain.tsv")
        plain.writeText("apple\tn. 蘋果\n")
        assertFalse(DictionaryArchive.isArchive(plain))
    }

    /**
     * 用 FreeDict 真實發佈的 `.tar.xz` 驗一次（可選）。
     *
     * ```
     * SD_ARCHIVE=/path/to/freedict-xxx.stardict.tar.xz ./gradlew testDebugUnitTest \
     *   --tests "com.yuzlyn.mdeditor.data.dictionary.DictionaryArchiveTest"
     * ```
     */
    @Test
    fun `真實 tar 加 xz`() {
        val path = System.getenv("SD_ARCHIVE")?.takeIf { it.isNotBlank() } ?: return
        val archive = File(path)
        assertTrue(DictionaryArchive.isArchive(archive))

        val files = DictionaryArchive.expand(archive, dir.resolve("out"))

        val names = files.map { it.name }
        assertTrue("應該撈到 .ifo", names.any { it.endsWith(".ifo") })
        assertTrue("應該撈到索引", names.any { it.endsWith(".idx") || it.endsWith(".idx.gz") })
        assertTrue("應該撈到資料本體", names.any { it.endsWith(".dict") || it.endsWith(".dict.dz") })
        assertTrue("解出來的檔案不該是空的", files.all { it.length() > 0 })
    }
}
