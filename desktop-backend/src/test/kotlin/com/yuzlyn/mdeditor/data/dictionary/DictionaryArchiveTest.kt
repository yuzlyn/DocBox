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
 * 压缩包的展开。
 *
 * 这一段特别值得钉住：FreeDict 这个最大的免费多语辞书站**只**发布 `.tar.xz`， 手机内建工具打不开；如果这里坏了，等于整条导入路在手机上走不通，
 * 而且错误会表现成“格式不认得”，看不出是解压的问题。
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
        // 档名必须原样保留：三件套就是靠同名配对的。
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
     * 用 FreeDict 真实发布的 `.tar.xz` 验一次（可选）。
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
