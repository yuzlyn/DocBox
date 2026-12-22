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
 * 词库压缩包的展开。
 *
 * 为什么需要它：免费辞书几乎都是“一整包”发布的——FreeDict 只给 `.tar.xz`， GitHub 上的 StarDict 多半是 `.zip`，老一点的站台用
 * `.tar.bz2`。手机内建的 文件管理员不一定解得开 tar.xz，先叫人去找电脑才能导入，等于把这件事做死。
 *
 * 为什么独立成一个对象：`DictionaryStore` 绑着 Android 的 `Context`， 在 JVM 上跑不起来；展开逻辑本身只碰文件，抽出来就能用真实样本单测。
 */
internal object DictionaryArchive {

    /** 展开后的字节上限：挡掉“误选了一个影片”的情况，不是拿来限制正常词库。 */
    const val MAX_BYTES = 512L * 1024 * 1024

    /** 一个压缩包最多留几个文件；StarDict 三件套只需要 3 个，其余（图片、发音）丢掉。 */
    const val MAX_FILES = 16

    /** 压缩容器本身的副档名（里面还装着别的文件）。 */
    private val CONTAINERS =
        listOf(".zip", ".tar", ".tar.xz", ".txz", ".tar.bz2", ".tbz2", ".tar.gz", ".tgz")

    /** 值得从容器里捞出来的内容档。`.dz`／`.gz` 是索引与资料本体的压缩版。 */
    private val CONTENT = listOf(".ifo", ".idx", ".dict", ".dz", ".gz")

    /**
     * 这是不是一个“里面还装着文件”的压缩包。
     *
     * zip 另外用 magic（`PK`）认：用户从浏览器下载的文件常常被改成 `.bin` 或根本没有副档名。tar 系列只能靠副档名，它的内容没有固定开头。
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
     * 把压缩包里的内容档解到 [dir]，每个文件放在自己的子目录里。
     *
     * 为什么要分子目录：StarDict 靠 `.ifo`／`.idx`／`.dict` **同名**配成一组， 档名不能加序号前缀；同名冲突改用“一个文件一个子目录”解决。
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
     * 把容器收敛成同一个“一笔一笔读”的界面。
     *
     * 刻意不用 commons-compress 的 `CompressorStreamFactory`：它为了“认得所有格式” 会连 zstd、brotli
     * 这些可选依赖一起引用进来，Release 版 R8 因此报缺类而失败， 顺便也把用不到的格式全打包进 APK。这里只宣告我们支持的三种压缩， 其余一律当“不认得的格式”处理。
     *
     * 纯 `.tar` 不进压缩侦测：侦测失败时底层串流已经被读掉几个字节， 再回头当 tar 读就会从错的位置开始，宁可先用副档名分开两条路。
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

    /** 压缩包里的最小读取界面：只要“下一笔的名字”与“读内容”。 */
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
