package com.yuzlyn.mdeditor.data.dictionary

import java.io.BufferedInputStream
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream

/**
 * 詞庫壓縮包的展開。
 *
 * 為什麼需要它：免費辭書幾乎都是「一整包」發佈的——FreeDict 只給 `.tar.xz`， GitHub 上的 StarDict 多半是 `.zip`，老一點的站台用
 * `.tar.bz2`。手機內建的 檔案管理員不一定解得開 tar.xz，先叫人去找電腦才能匯入，等於把這件事做死。
 *
 * 為什麼獨立成一個物件：`DictionaryStore` 綁著 Android 的 `Context`， 在 JVM 上跑不起來；展開邏輯本身只碰檔案，抽出來就能用真實樣本單測。
 */
internal object DictionaryArchive {

    /** 展開後的位元組上限：擋掉「誤選了一個影片」的情況，不是拿來限制正常詞庫。 */
    const val MAX_BYTES = 512L * 1024 * 1024

    /** 一個壓縮包最多留幾個檔案；StarDict 三件套只需要 3 個，其餘（圖片、發音）丟掉。 */
    const val MAX_FILES = 16

    /** 壓縮容器本身的副檔名（裡面還裝著別的檔案）。 */
    private val CONTAINERS =
        listOf(".zip", ".tar", ".tar.xz", ".txz", ".tar.bz2", ".tbz2", ".tar.gz", ".tgz")

    /** 值得從容器裡撈出來的內容檔。`.dz`／`.gz` 是索引與資料本體的壓縮版。 */
    private val CONTENT = listOf(".ifo", ".idx", ".dict", ".dz", ".gz")

    /**
     * 這是不是一個「裡面還裝著檔案」的壓縮包。
     *
     * zip 另外用 magic（`PK`）認：使用者從瀏覽器下載的檔案常常被改成 `.bin` 或根本沒有副檔名。tar 系列只能靠副檔名，它的內容沒有固定開頭。
     */
    fun isArchive(file: File): Boolean {
        val name = file.name.lowercase()
        if (CONTAINERS.any { name.endsWith(it) }) return true
        return runCatching {
                val header = ByteArray(2)
                file.inputStream().use { input -> if (input.read(header) < 2) return false }
                header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()
            }
            .getOrDefault(false)
    }

    /**
     * 把壓縮包裡的內容檔解到 [dir]，每個檔案放在自己的子目錄裡。
     *
     * 為什麼要分子目錄：StarDict 靠 `.ifo`／`.idx`／`.dict` **同名**配成一組， 檔名不能加序號前綴；同名衝突改用「一個檔案一個子目錄」解決。
     */
    fun expand(archive: File, dir: File, detail: String? = null): List<File> {
        dir.mkdirs()
        val result = ArrayList<File>()
        var total = 0L
        try {
            val reader =
                open(archive) ?: throw DictionaryException(DictionaryError.UNSUPPORTED, detail)
            reader.use { input ->
                while (true) {
                    val name = input.nextEntryName() ?: break
                    if (name.endsWith("/")) continue
                    val short = name.substringAfterLast('/')
                    if (CONTENT.none { short.endsWith(it, ignoreCase = true) }) continue
                    val target = File(dir, "${result.size}/$short")
                    target.parentFile?.mkdirs()
                    target.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > MAX_BYTES) {
                                throw DictionaryException(DictionaryError.TOO_LARGE, detail)
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                    result += target
                    if (result.size >= MAX_FILES) break
                }
            }
        } catch (failure: DictionaryException) {
            throw failure
        } catch (failure: Exception) {
            throw DictionaryException(DictionaryError.UNREADABLE, detail)
        }
        if (result.isEmpty()) throw DictionaryException(DictionaryError.MISSING_FILES, detail)
        return result
    }

    /**
     * 把容器收斂成同一個「一筆一筆讀」的介面。
     *
     * 刻意不用 commons-compress 的 `CompressorStreamFactory`：它為了「認得所有格式」 會連 zstd、brotli
     * 這些可選依賴一起引用進來，Release 版 R8 因此報缺類而失敗， 順便也把用不到的格式全打包進 APK。這裡只宣告我們支援的三種壓縮， 其餘一律當「不認得的格式」處理。
     *
     * 純 `.tar` 不進壓縮偵測：偵測失敗時底層串流已經被讀掉幾個位元組， 再回頭當 tar 讀就會從錯的位置開始，寧可先用副檔名分開兩條路。
     */
    private fun open(archive: File): ArchiveReader? {
        if (isZip(archive)) {
            return ZipReader(ZipInputStream(archive.inputStream().buffered()))
        }
        return runCatching {
                val buffered = BufferedInputStream(archive.inputStream())
                val name = archive.name.lowercase()
                val body: InputStream =
                    when {
                        name.endsWith(".tar") -> buffered
                        name.endsWith(".tar.xz") || name.endsWith(".txz") ->
                            XZCompressorInputStream(buffered)
                        name.endsWith(".tar.bz2") || name.endsWith(".tbz2") ->
                            BZip2CompressorInputStream(buffered)

                        name.endsWith(".tar.gz") || name.endsWith(".tgz") ->
                            GzipCompressorInputStream(buffered)
                        else -> return null
                    }
                TarReader(TarArchiveInputStream(body))
            }
            .getOrNull()
    }

    private fun isZip(file: File): Boolean =
        runCatching {
                val header = ByteArray(2)
                file.inputStream().use { input -> if (input.read(header) < 2) return false }
                header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()
            }
            .getOrDefault(false)

    /** 壓縮包裡的最小讀取介面：只要「下一筆的名字」與「讀內容」。 */
    private interface ArchiveReader : Closeable {
        fun nextEntryName(): String?

        fun read(buffer: ByteArray): Int
    }

    private class ZipReader(private val zip: ZipInputStream) : ArchiveReader {
        override fun nextEntryName(): String? {
            while (true) {
                val entry = zip.nextEntry ?: return null
                if (!entry.isDirectory) return entry.name
            }
        }

        override fun read(buffer: ByteArray): Int = zip.read(buffer)

        override fun close() = zip.close()
    }

    private class TarReader(private val tar: TarArchiveInputStream) : ArchiveReader {
        override fun nextEntryName(): String? {
            while (true) {
                val entry = tar.nextEntry ?: return null
                if (!entry.isDirectory) return entry.name
            }
        }

        override fun read(buffer: ByteArray): Int = tar.read(buffer)

        override fun close() = tar.close()
    }
}
