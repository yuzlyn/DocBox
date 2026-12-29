package com.yuzlyn.mdeditor.data.book

import com.yuzlyn.docbox.desktop.config.AppConfig
import com.yuzlyn.docbox.desktop.db.LibraryStore
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.rendering.PDFRenderer

/**
 * 书库里的一本书。
 *
 * 資料夾掃描的 MOBI、AZW3 直接讀取來源。既有副本及單本匯入仍由書庫管理。
 */
data class ShelfBook(
    val id: String,
    /** 本機副本為單一檔名，外部連結為完整路徑。 */
    val fileName: String,
    /** 导入当下的原始档名，用来显示书名、判断格式。 */
    val displayName: String,
    val addedAt: Long,
    val lastOpenedAt: Long = 0L,
    /** 这本书是从哪个文件夹收进来的；直接导入的单本书为 null。 */
    val folderId: String? = null,
) {
    internal val linked: Boolean
        get() = Path.of(fileName).isAbsolute

    /** 去掉副档名的书名。 */
    val title: String
        get() = displayName.substringBeforeLast('.', displayName)

    /** `EPUB` / `FB2` 之类，给列表上的小标签用。 */
    val extension: String
        get() = displayName.substringAfterLast('.', "").uppercase(Locale.ROOT)
}

/**
 * 书库追踪的一个文件夹。
 *
 * 桌面版直接记本机路径（手机版记的是 SAF 树 Uri）；行为不变： 用户往文件夹里丢新书，下次扫描就自动收进来。
 */
data class ShelfFolder(
    val id: String,
    /** 本机文件夹路径。 */
    val path: String,
    /** 文件夹显示名称。 */
    val name: String,
    val addedAt: Long,
    val lastScanAt: Long = 0L,
) {
    val directory: Path
        get() = Path.of(path)
}

/**
 * 书库：把导入的电子书留在装置上，重开程序也还在。
 *
 * 与手机版的差别只有两处：资料来源从 SAF 树 Uri 换成本机路径， 书架元资料从 SharedPreferences 换成 MySQL（见 [LibraryStore]）。
 */
class BookLibrary(private val config: AppConfig, private val store: LibraryStore) {

    fun directory(): Path = config.booksDir

    fun fileOf(book: ShelfBook): Path = config.booksDir.resolve(book.fileName)

    fun find(id: String): ShelfBook? =
        store.books(id).singleOrNull()?.takeIf { fileOf(it).isRegularFile() }

    fun books(): List<ShelfBook> =
        store
            .books()
            // 文件被用户在系统里删掉了就别再列出来，否则点下去只会报错。
            .filter { Files.isRegularFile(fileOf(it)) }
            .sortedByDescending { maxOf(it.lastOpenedAt, it.addedAt) }

    // PDF 保留原始版面，由桌面端的 PDF 檢視器開啟，不交給章節解析器。
    private fun isPdf(name: String) = name.endsWith(".pdf", ignoreCase = true)

    fun pdfCover(book: ShelfBook): ByteArray =
        PDDocument.load(fileOf(book).toFile()).use { document ->
            val box = document.getPage(0).cropBox
            val renderer = PDFRenderer(document).apply { isSubsamplingAllowed = true }
            val image = renderer.renderImage(0, 360f / maxOf(box.width, box.height))
            ByteArrayOutputStream().use { out ->
                ImageIO.write(image, "jpeg", out)
                out.toByteArray()
            }
        }

    // ── 文件夹 ────────────────────────────────────────────────────────────

    fun folders(): List<ShelfFolder> = store.folders().sortedBy { it.addedAt }

    fun folderOf(id: String?): ShelfFolder? =
        id?.let { key -> folders().firstOrNull { it.id == key } }

    fun booksIn(folderId: String): List<ShelfBook> = books().filter { it.folderId == folderId }

    /** 文件夹还读得到吗？失效时界面可以标成“需要重新指定”，而不是静静漏掉书。 */
    fun canRead(folder: ShelfFolder): Boolean =
        folder.directory.isDirectory() && Files.isReadable(folder.directory)

    /**
     * 登记一个文件夹并立刻扫一遍。
     *
     * 手机版在此要 `takePersistableUriPermission`；桌面版路径本身就是长期有效的， 因此只检查目录存在。
     */
    fun addFolder(path: Path, fallbackName: String = ""): ShelfFolder {
        require(path.isDirectory()) { "資料夾不存在：$path" }
        val normalized = path.toAbsolutePath().normalize()
        val existing = folders().firstOrNull { Path.of(it.path) == normalized }
        if (existing != null) {
            scanFolder(existing)
            return existing
        }
        val folder =
            ShelfFolder(
                id = digest(normalized.toString()),
                path = normalized.toString(),
                name = normalized.fileName?.toString()?.takeIf { it.isNotBlank() } ?: fallbackName,
                addedAt = System.currentTimeMillis(),
            )
        store.upsertFolder(folder)
        scanFolder(folder)
        return folder
    }

    fun removeFolder(folder: ShelfFolder, removeBooks: Boolean = false) {
        store
            .books()
            .filter { it.folderId == folder.id }
            .forEach { book ->
                if (removeBooks || book.linked) remove(book, ignore = false)
                else store.setBookFolder(book.id, null)
            }
        store.deleteFolder(folder.id)
    }

    /** 扫描文件夹，登記新書；回传新增本数。 */
    fun scanFolder(folder: ShelfFolder): Int {
        val root = folder.directory
        if (!canRead(folder)) return 0
        var added = 0
        var seenFiles = 0
        val existing = booksIn(folder.id)
        val known = existing.filterNot { it.linked }.mapTo(mutableSetOf()) { it.displayName }
        val linked = existing.filter { it.linked }.mapTo(mutableSetOf()) { it.fileName }
        val ignored = store.ignored()
        Files.walk(root, MAX_DEPTH).use { stream ->
            val iterator = stream.iterator()
            while (iterator.hasNext()) {
                if (seenFiles >= MAX_FILES) break
                val path = iterator.next()
                if (!path.isRegularFile()) continue
                seenFiles++
                val name = path.name
                val format = BookFormat.fromFileName(name)
                if (!isPdf(name) && format == null) continue
                if (name in known || ignoreKey(folder.id, name) in ignored) continue
                if (format == BookFormat.MOBI || format == BookFormat.AZW3) {
                    val source = path.toAbsolutePath().normalize().toString()
                    if (source in linked || ignoreKey(folder.id, source) in ignored) continue
                    if (Files.size(path) == 0L) continue
                    store.upsertBook(
                        ShelfBook(
                            id = digest("${folder.id}\u0000$source"),
                            fileName = source,
                            displayName = name,
                            addedAt = System.currentTimeMillis(),
                            folderId = folder.id,
                        )
                    )
                    linked.add(source)
                } else {
                    runCatching {
                            import(
                                path,
                                displayName = name,
                                folderId = folder.id,
                                fallbackName = name,
                            )
                        }
                        .getOrNull() ?: continue
                    known.add(name)
                }
                added++
            }
        }
        store.touchFolder(folder.id, System.currentTimeMillis())
        return added
    }

    /** 手动重扫所有文件夹。 */
    fun rescan(): Int {
        refreshLocal()
        return folders().sumOf { scanFolder(it) }
    }

    /** 只清掉“记录在、文件已经不见”的条目；不碰文件夹。 */
    fun refreshLocal(): Int {
        var removed = 0
        store.books().forEach { book ->
            if (!Files.isRegularFile(fileOf(book))) {
                store.deleteBook(book.id)
                removed++
            }
        }
        return removed
    }

    /**
     * 导入一本书：复制进书库目录并登记。
     *
     * 同名文件会加 ` (2)`、` (3)` 后缀，不覆盖既有书。
     */
    fun import(
        path: Path,
        displayName: String? = null,
        folderId: String? = null,
        fallbackName: String = "untitled.epub",
    ): ShelfBook {
        require(Files.isRegularFile(path)) { "檔案不存在：$path" }
        val originalName =
            displayName ?: path.fileName?.toString()?.takeIf { it.isNotBlank() } ?: fallbackName
        if (isPdf(originalName)) {
            val header = Files.newInputStream(path).use { it.readNBytes(1024) }
            if (header.isEmpty()) throw BookException(BookError.FILE_EMPTY)
            if (!header.toString(Charsets.ISO_8859_1).contains("%PDF-"))
                throw BookException(BookError.UNKNOWN_FORMAT)
        } else if (
            BookFormat.fromFileName(originalName) == null && BookFormat.sniff(path.toFile()) == null
        ) {
            throw BookException(BookError.UNKNOWN_FORMAT)
        }

        Files.createDirectories(config.booksDir)
        val fileName = uniqueFile(sanitize(originalName))
        val target = config.booksDir.resolve(fileName)
        Files.copy(path, target, StandardCopyOption.COPY_ATTRIBUTES)
        if (Files.size(target) == 0L) {
            Files.deleteIfExists(target)
            throw BookException(BookError.FILE_EMPTY)
        }

        val now = System.currentTimeMillis()
        val book =
            ShelfBook(
                id = digest(fileName).take(20),
                fileName = fileName,
                displayName = originalName,
                addedAt = now,
                folderId = folderId,
            )
        store.upsertBook(book)
        // 用户主动导入同名文件时，代表他要这本书回来。
        store.removeIgnored(ignoreKey(folderId, originalName))
        return book
    }

    /** 导入整个文件夹（登记为来源后扫描）。 */
    fun importFolder(path: Path): Int {
        val folder = addFolder(path)
        return scanFolder(folder)
    }

    fun touch(book: ShelfBook) {
        store.touchBook(book.id, System.currentTimeMillis())
    }

    /**
     * 从书架移除一本书。
     *
     * 从文件夹来源来的书会记进 ignored，避免下次扫描又把它收回来； 用户主动删除的书不该“自己长回来”。
     */
    fun remove(book: ShelfBook, ignore: Boolean = true) {
        if (!book.linked) runCatching { Files.deleteIfExists(fileOf(book)) }
        store.deleteBook(book.id)
        if (ignore && book.folderId != null) {
            store.addIgnored(
                ignoreKey(book.folderId, if (book.linked) book.fileName else book.displayName)
            )
        }
    }

    // ── 工具 ──────────────────────────────────────────────────────────────

    private fun ignoreKey(folderId: String?, name: String) =
        when {
            folderId == null -> name
            isPdf(name) -> "pdf:" + digest("$folderId\u0000$name")
            Path.of(name).isAbsolute -> "link:" + digest("$folderId\u0000$name")
            else -> name
        }

    private fun sanitize(name: String): String {
        val cleaned =
            name.map { ch -> if (ch.code < 0x20 || ch in FORBIDDEN) '_' else ch }.joinToString("")
        if (cleaned.length > 96 && isPdf(cleaned)) return cleaned.take(92) + ".pdf"
        return cleaned.take(96).ifBlank { "untitled" }
    }

    private fun uniqueFile(name: String): String {
        var candidate = name
        var index = 2
        while (Files.exists(config.booksDir.resolve(candidate))) {
            val base = name.substringBeforeLast('.', name)
            val extension = name.substringAfterLast('.', "")
            candidate = if (extension.isEmpty()) "$base ($index)" else "$base ($index).$extension"
            index++
        }
        return candidate
    }

    private fun digest(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-1").digest(value.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val MAX_DEPTH = 4
        const val MAX_FILES = 3_000
        val FORBIDDEN = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
    }
}
