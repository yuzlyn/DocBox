package com.yuzlyn.mdeditor.data.book

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.yuzlyn.mdeditor.data.source.OnlineBooks
import java.io.File
import java.security.MessageDigest

/** PDF 與 MOBI 共用。一般文件直接跳讀，提供者只給管線時才暫存，關閉後回收。 */
internal fun ParcelFileDescriptor.seekable(cacheDir: File): ParcelFileDescriptor {
    if (statSize >= 0) return this
    return ParcelFileDescriptor.AutoCloseInputStream(this).use { stream ->
        val file = File.createTempFile("reader-", ".part", cacheDir)
        try {
            file.outputStream().use { stream.copyTo(it) }
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } finally {
            file.delete()
        }
    }
}

/** 路徑限定的解析器才需要先把 content Uri 複製到快取。 */
object BookOpener {

    private const val CACHE_DIR = "books"

    /** 快取上限；超過就從最舊的開始清，避免使用者手機被書塞滿。 */
    private const val CACHE_LIMIT_BYTES = 512L * 1024 * 1024

    suspend fun open(context: Context, uri: Uri, displayName: String? = null): Book {
        if (uri.scheme == "docbox-source" && uri.host == "book") {
            return OnlineBooks.open(
                context,
                uri.lastPathSegment ?: throw BookException(BookError.INVALID_PATH),
            )
        }
        val name = displayName ?: queryDisplayName(context, uri)
        val known = BookFormat.fromFileName(name)
        if (uri.scheme == "content" && known.isMobi) {
            val source =
                context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw BookException(BookError.FILE_UNREADABLE)
            val input = ParcelFileDescriptor.AutoCloseInputStream(source.seekable(context.cacheDir))
            return MobiBook.open(input, name.orEmpty().substringBeforeLast('.'))
        }
        val file = materialize(context, uri, name)
        val format = known ?: BookFormat.sniff(file)
        return when (format) {
            BookFormat.ONLINE -> throw BookException(BookError.INVALID_PATH)
            BookFormat.EPUB -> EpubBook.open(file)
            BookFormat.MOBI,
            BookFormat.AZW3 -> MobiBook.open(file)
            BookFormat.FB2 -> Fb2Book.open(file)
            BookFormat.TXT -> TxtBook.open(file, name ?: file.name)
            null -> {
                // 檔名不可信時看檔頭；ZIP 也可能不是 EPUB。
                when {
                    EpubBook.isZip(file) -> EpubBook.open(file)
                    else -> throw BookException(BookError.UNKNOWN_FORMAT)
                }
            }
        }
    }

    fun queryDisplayName(context: Context, uri: Uri): String? =
        runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                }
            }
            .getOrNull()

    /**
     * 看檔頭判斷是不是書。
     *
     * 只用來回答「要不要開閱讀器」，所以只讀前 80 個位元組、不落地。 使用者手上的書常常沒有副檔名（雲端硬碟轉存、聊天軟體下載）， 只看檔名會整批漏掉，然後被當成純文字匯入成一篇亂碼筆記。
     */
    fun sniff(context: Context, uri: Uri): BookFormat? {
        if (uri.scheme == "file") {
            val path = uri.path ?: return null
            return BookFormat.sniff(File(path))
        }
        return runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val head = ByteArray(80)
                    var read = 0
                    while (read < head.size) {
                        val count = stream.read(head, read, head.size - read)
                        if (count <= 0) break
                        read += count
                    }
                    BookFormat.sniffHead(head.copyOf(read))
                }
            }
            .getOrNull()
    }

    /** 取得可隨機讀取的本地檔案；已經在檔案系統上就原樣回傳。 */
    private fun materialize(context: Context, uri: Uri, name: String?): File {
        if (uri.scheme == "file") {
            val path = uri.path ?: throw BookException(BookError.INVALID_PATH)
            val file = File(path)
            if (file.isFile) return file
            throw BookException(BookError.FILE_NOT_FOUND)
        }
        val dir = File(context.cacheDir, CACHE_DIR).apply { mkdirs() }
        val extension =
            name?.substringAfterLast('.', "")?.lowercase(java.util.Locale.ROOT)?.takeIf {
                it.isNotEmpty() && it.length <= 5
            } ?: "bin"
        val target = File(dir, "${digest(uri.toString())}.$extension")
        if (target.isFile && target.length() > 0) {
            target.setLastModified(System.currentTimeMillis())
            return target
        }

        val temporary = File(dir, target.name + ".part")
        val source =
            context.contentResolver.openInputStream(uri)
                ?: throw BookException(BookError.FILE_UNREADABLE)
        source.use { input ->
            temporary.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                }
            }
        }
        if (temporary.length() == 0L) {
            temporary.delete()
            throw BookException(BookError.FILE_EMPTY)
        }
        if (target.isFile) target.delete()
        if (!temporary.renameTo(target)) {
            temporary.copyTo(target, overwrite = true)
            temporary.delete()
        }
        prune(dir)
        return target
    }

    private fun prune(dir: File) {
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= CACHE_LIMIT_BYTES) return
        files
            .sortedBy { it.lastModified() }
            .forEach { file ->
                if (total <= CACHE_LIMIT_BYTES) return@forEach
                val length = file.length()
                if (file.delete()) total -= length
            }
    }

    private fun digest(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-1").digest(value.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(24)
    }
}
