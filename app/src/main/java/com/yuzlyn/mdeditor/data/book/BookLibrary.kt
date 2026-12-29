package com.yuzlyn.mdeditor.data.book

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import com.yuzlyn.mdeditor.data.importer.ImportFormat
import com.yuzlyn.mdeditor.data.source.OnlineBooks
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** 單本匯入與舊書保留本機副本。已取得長期授權的資料夾 PDF、MOBI 和 AZW3 直接讀取原檔。 */
data class ShelfBook(
    val id: String,
    /** 本機副本的檔名，連結的文件沿用顯示名稱。 */
    val fileName: String,
    /** 匯入當下的原始檔名，用來顯示書名、判斷格式。 */
    val displayName: String,
    val addedAt: Long,
    val lastOpenedAt: Long = 0L,
    /** 這本書是從哪個資料夾收進來的；直接匯入的單本書為 null。 */
    val folderId: String? = null,
    val sourceName: String? = null,
    /** 資料夾及來源文件的識別碼，避免不同系列的同名卷互相覆蓋。 */
    val sourceId: String? = null,
    val documentUri: String? = null,
    val documentSize: Long = -1L,
) {
    val isPdf
        get() = !online && ImportFormat.fromFileName(displayName) == ImportFormat.PDF

    val online
        get() = sourceName != null

    /** 去掉副檔名的書名。 */
    val title: String
        get() = displayName.substringBeforeLast('.', displayName)

    /** `EPUB` / `FB2` 之類，給列表上的小標籤用。 */
    val extension: String
        get() = displayName.substringAfterLast('.', "").uppercase(Locale.ROOT)
}

/**
 * 書庫追蹤的一個資料夾（SAF 樹）。
 *
 * 記的是 **樹 Uri** 而不是裡面的書：使用者往資料夾裡丟新書，重新掃描時 就自動收進來，不必再一本本匯入。授權用 `takePersistableUriPermission` 長期保存，
 * 重開 App 也還讀得到。
 */
data class ShelfFolder(
    val id: String,
    /** SAF 樹 Uri 字串，重開 App 後靠它重新讀取整個資料夾。 */
    val treeUri: String,
    /** 資料夾顯示名稱（取 SAF 給的名字，取不到就退回 Uri 末段）。 */
    val name: String,
    val addedAt: Long,
    /**
     * 最近一次掃描的時間。
     *
     * 掃描改成手動之後它不再是節流依據，留著是因為「這本書是什麼時候被收進來的」 對照起來有用，也方便日後在界面上寫「上次掃描於 …」。
     */
    val lastScanAt: Long = 0L,
) {
    val uri: Uri
        get() = treeUri.toUri()
}

/**
 * 書庫：把匯入的電子書留在裝置上，重開 App 也還在。
 *
 * 除了「匯入一本書」，還管一批**外部資料夾**：資料夾只登記樹 Uri， 手動掃描時，把裡面新出現的書收進來——這才是「一次設定、 之後自動讀取」的用法。
 *
 * 進度由 [ReadingProgressStore] 另外管，兩者用「書名＋作者＋章數」的雜湊對上， 所以書被重新匯入也不會掉進度。
 */
class BookLibrary(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val dir by lazy { File(appContext.filesDir, DIR_NAME).apply { mkdirs() } }

    /** 書庫目錄，給「檔案在哪」這類提示用。 */
    fun directory(): File = dir

    fun fileOf(book: ShelfBook): File {
        require(book.documentUri == null) { "Use uriOf for a linked document" }
        return if (book.online) OnlineBooks.dir(appContext, book.fileName)
        else File(dir, book.fileName)
    }

    fun uriOf(book: ShelfBook): Uri =
        when {
            book.online -> OnlineBooks.uri(book.fileName)
            book.documentUri != null -> book.documentUri.toUri()
            else -> Uri.fromFile(fileOf(book))
        }

    internal fun openDescriptor(book: ShelfBook) =
        requireNotNull(appContext.contentResolver.openFileDescriptor(uriOf(book), "r"))

    internal suspend fun coverOf(book: ShelfBook): ByteArray? =
        if (book.isPdf || BookFormat.fromFileName(book.displayName) == BookFormat.TXT) null
        else BookOpener.open(appContext, uriOf(book), book.displayName).use { it.cover() }

    fun books(): List<ShelfBook> {
        val raw = prefs.getString(KEY_BOOKS, null) ?: return emptyList()
        return runCatching {
                val array = JSONArray(raw)
                buildList {
                    for (index in 0 until array.length()) {
                        val item = array.optJSONObject(index) ?: continue
                        val fileName = item.optString("fileName")
                        if (fileName.isBlank()) continue
                        // 檔案被使用者在系統裡刪掉了就別再列出來，否則點下去只會報錯。
                        val source = item.optString("sourceName").takeIf { it.isNotBlank() }
                        val document = item.optString("documentUri").takeIf { it.isNotBlank() }
                        if (source != null) {
                            if (
                                !OnlineBooks.isValidId(fileName) ||
                                    !OnlineBooks.dir(appContext, fileName).resolve("index").isFile
                            )
                                continue
                        } else if (document == null && !File(dir, fileName).isFile) continue
                        add(
                            ShelfBook(
                                id = item.optString("id", fileName),
                                fileName = fileName,
                                displayName = item.optString("displayName", fileName),
                                addedAt = item.optLong("addedAt", 0L),
                                lastOpenedAt = item.optLong("lastOpenedAt", 0L),
                                sourceName = source,
                                documentUri = document,
                                documentSize = item.optLong("documentSize", -1L),
                                sourceId = item.optString("sourceId").takeIf { it.isNotBlank() },
                                folderId = item.optString("folderId").takeIf { it.isNotBlank() },
                            )
                        )
                    }
                }
            }
            .getOrDefault(emptyList())
            .sortedByDescending { maxOf(it.lastOpenedAt, it.addedAt) }
    }

    // ── 資料夾 ────────────────────────────────────────────────────────────

    fun folders(): List<ShelfFolder> {
        val raw = prefs.getString(KEY_FOLDERS, null) ?: return emptyList()
        return runCatching {
                val array = JSONArray(raw)
                buildList {
                    for (index in 0 until array.length()) {
                        val item = array.optJSONObject(index) ?: continue
                        val treeUri = item.optString("treeUri")
                        if (treeUri.isBlank()) continue
                        add(
                            ShelfFolder(
                                id = item.optString("id", treeUri),
                                treeUri = treeUri,
                                // 名稱可能真的空白（舊資料）；怎麼顯示由介面決定，資料層不寫死語言。
                                name = item.optString("name", ""),
                                addedAt = item.optLong("addedAt", 0L),
                                lastScanAt = item.optLong("lastScanAt", 0L),
                            )
                        )
                    }
                }
            }
            .getOrDefault(emptyList())
            .sortedBy { it.addedAt }
    }

    fun folderOf(id: String?): ShelfFolder? =
        id?.let { key -> folders().firstOrNull { it.id == key } }

    fun booksIn(folderId: String): List<ShelfBook> = books().filter { it.folderId == folderId }

    /** 授權還有效嗎？失效時卡片會標成「需要重新授權」，而不是靜靜地漏掉書。 */
    fun canRead(folder: ShelfFolder): Boolean =
        runCatching {
                appContext.contentResolver.persistedUriPermissions.any {
                    it.uri == folder.uri && it.isReadPermission
                }
            }
            .getOrDefault(false)

    /**
     * 登記一個資料夾並立刻掃一遍。
     *
     * 授權一定要在這裡取：`OpenDocumentTree` 給的是臨時授權，不 `take` 的話 程序一重啟就讀不到了——那正是「資料夾存不住」的原因。
     */
    suspend fun addFolder(
        treeUri: Uri,
        /** 拿不到資料夾名稱時用的名字；由介面按語言傳進來。 */
        fallbackName: String = "",
        onRegistered: suspend () -> Unit = {},
        onLinksReady: suspend () -> Unit = {},
    ): ShelfFolder {
        val (folder, canLink) =
            withContext(Dispatchers.IO) {
                persistPermission(treeUri)
                val document = DocumentFile.fromTreeUri(appContext, treeUri)
                val name =
                    document?.name?.takeIf { it.isNotBlank() }
                        ?: treeUri.lastPathSegment?.substringAfterLast(':')?.takeIf {
                            it.isNotBlank()
                        }
                        ?: fallbackName
                val folder =
                    ShelfFolder(
                        id = digest(treeUri.toString()),
                        treeUri = treeUri.toString(),
                        name = name,
                        addedAt = System.currentTimeMillis(),
                    )
                writeFolders(folders().filterNot { it.id == folder.id } + folder)
                folder to canRead(folder)
            }
        onRegistered()
        scanFolder(folder, linkDocuments = canLink, onLinksReady = onLinksReady)
        return folder
    }

    fun removeFolder(
        folder: ShelfFolder,
        removeBooks: Boolean = false,
        keepPermission: Boolean = false,
    ) {
        if (removeBooks) {
            books().filter { it.folderId == folder.id }.forEach { remove(it) }
        } else {
            // 解除授權後連結就不能再讀。保留已有的本機副本，不動來源資料夾。
            write(
                books().mapNotNull {
                    when {
                        it.folderId != folder.id -> it
                        it.documentUri != null -> null
                        else -> it.copy(folderId = null)
                    }
                }
            )
        }
        if (!keepPermission)
            runCatching {
                appContext.contentResolver.releasePersistableUriPermission(
                    folder.uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        writeFolders(folders().filterNot { it.id == folder.id })
    }

    /** 掃一個資料夾（遞迴、限深度與數量），回傳新收進來的本數。 */
    suspend fun scanFolder(
        folder: ShelfFolder,
        linkDocuments: Boolean = true,
        onLinksReady: suspend () -> Unit = {},
    ): Int =
        withContext(Dispatchers.IO) {
            val documents = appContext.contentResolver.shelfDocuments(folder.uri)
            val found = documents.associateBy { sourceId(folder.id, it.uri) }
            val copies = mutableListOf<ShelfDocument>()
            var added = 0
            // 目錄讀完再合併，避免用查詢前的舊資料覆蓋剛開啟或刪除的書。
            synchronized(prefs) {
                if (folderOf(folder.id) == null) return@withContext 0
                val ignored = ignoredNames()
                val current = books()
                val bySource = current.filter { it.sourceId != null }.associateBy { it.sourceId }
                val legacy =
                    current
                        .filter { it.folderId == folder.id && it.sourceId == null }
                        .associateBy { it.displayName }
                        .toMutableMap()
                val next = current.associateByTo(linkedMapOf()) { it.id }
                val now = System.currentTimeMillis()
                for ((sourceId, file) in found) {
                    ensureActive()
                    val name = sanitize(file.name)
                    if (sourceId in ignored || name in ignored) continue
                    val previous = bySource[sourceId] ?: legacy.remove(name)
                    val pdf = ImportFormat.fromFileName(name) == ImportFormat.PDF
                    if (previous != null && previous.documentUri == null) {
                        next[previous.id] = previous.copy(folderId = folder.id, sourceId = sourceId)
                    } else if (linkDocuments && (pdf || BookFormat.fromFileName(name).isMobi)) {
                        val id = previous?.id ?: if (pdf) "pdf-$sourceId" else "mobi-$sourceId"
                        next[id] =
                            ShelfBook(
                                id,
                                name,
                                name,
                                previous?.addedAt ?: now,
                                lastOpenedAt = previous?.lastOpenedAt ?: 0L,
                                folderId = folder.id,
                                sourceId = sourceId,
                                documentUri = file.uri.toString(),
                                documentSize = file.size,
                            )
                        if (previous == null) added++
                    } else if (previous == null) copies += file
                }
                // 只有完整掃描才移除已搬走的連結。舊版已複製的書永遠保留。
                if (documents.size < MAX_FILES)
                    next.values.removeAll {
                        it.folderId == folder.id && it.documentUri != null && it.sourceId !in found
                    }
                val updated = next.values.toList()
                if (updated != current) write(updated)
            }
            if (added > 0 && copies.isNotEmpty()) onLinksReady()
            var failure: Exception? = null
            for (file in copies) {
                ensureActive()
                try {
                    import(file.uri, file.name, folder.id)
                    added++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failure = e
                }
            }
            failure?.let { throw it }
            writeFolders(
                folders().map {
                    if (it.id == folder.id) it.copy(lastScanAt = System.currentTimeMillis()) else it
                }
            )
            added
        }

    /**
     * 完整重新讀取：本機書庫目錄 + 所有登記過的資料夾。
     *
     * 這是**手動**動作，入口在設定頁。以前它掛在書庫頁的進場路徑上，每次進去都要 向每個 SAF 資料夾（可能是雲端硬碟）列一遍目錄，慢的時候整頁卡著等；
     * 而書目本來就存在裝置上，掃與不掃看到的幾乎一樣。
     */
    suspend fun rescan(): Int =
        withContext(Dispatchers.IO) {
            var added = rescanLocal()
            var failure: Exception? = null
            folders().forEach { folder ->
                try {
                    added += scanFolder(folder)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failure = e
                }
            }
            failure?.let { throw it }
            added
        }

    /**
     * 只重讀本機書庫目錄，不碰外部資料夾。
     *
     * 進書庫時走這一個：`filesDir/books` 列一次目錄是毫秒級的事，使用者自己用 檔案管理器丟進來的書照樣會出現；而連結的 SAF 資料夾（尤其雲端硬碟）
     * 列一次要幾百毫秒、還可能卡在網路上，那件事改成設定頁裡的手動動作，見 [rescan]。
     */
    suspend fun refreshLocal(): Int = withContext(Dispatchers.IO) { rescanLocal() }

    /** 目錄裡有、但還沒登記的檔案（使用者自己用檔案管理器丟進來的）。 */
    private fun rescanLocal(): Int {
        val known = books().filter { it.documentUri == null }.map { it.fileName }.toSet()
        var added = 0
        dir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            if (file.name in known) return@forEach
            if (!isShelfFile(file.name)) return@forEach
            runCatching { register(file, file.name, null) }.onSuccess { added++ }
        }
        return added
    }

    // ── 匯入 ──────────────────────────────────────────────────────────────

    /**
     * 把一本書複製進書庫。
     *
     * 單本匯入按檔名去重，掃描則用資料夾與文件 Uri 辨識同一卷。
     */
    suspend fun import(
        uri: Uri,
        displayName: String? = null,
        folderId: String? = null,
        /** 檔案連顯示名稱都問不到時用的名字；由介面按語言傳進來。 */
        fallbackName: String = "untitled.epub",
    ): ShelfBook =
        withContext(Dispatchers.IO) {
            val raw =
                displayName?.takeIf { it.isNotBlank() } ?: queryDisplayName(uri) ?: fallbackName
            val name = sanitize(raw)
            if (folderId == null) {
                // 使用者主動匯入，代表他要這本書：把之前「已刪除」的記號清掉。
                val ignored = ignoredNames()
                if (name in ignored) writeIgnored(ignored - name)
            }

            val sourceId = folderId?.let { sourceId(it, uri) }
            val current = books()
            val existing =
                current.firstOrNull {
                    if (sourceId != null && it.sourceId != null) it.sourceId == sourceId
                    else !it.online && it.folderId == folderId && it.displayName == name
                }
            if (existing != null) {
                // 舊版登記沒有來源 ID。重新加入曾移除的資料夾時也沿用原有副本。
                if (
                    sourceId == null ||
                        (existing.sourceId == sourceId && existing.folderId == folderId)
                )
                    return@withContext existing
                val merged = existing.copy(folderId = folderId, sourceId = sourceId)
                write(current.map { if (it.id == existing.id) merged else it })
                return@withContext merged
            }
            val local = File(dir, name)
            if (
                folderId == null &&
                    local.isFile &&
                    local.length() > 0 &&
                    current.none { it.documentUri == null && it.fileName == name }
            ) {
                return@withContext register(local, name, null)
            }

            val target = uniqueFile(name)
            val temp = File.createTempFile("import-", ".part", dir)
            try {
                val input =
                    appContext.contentResolver.openInputStream(uri)
                        ?: throw BookException(BookError.FILE_UNREADABLE)
                input.use { source ->
                    temp.outputStream().use { sink -> source.copyTo(sink, 64 * 1024) }
                }
                if (temp.length() <= 0L) throw BookException(BookError.FILE_EMPTY)
                if (!temp.renameTo(target)) throw BookException(BookError.FILE_UNREADABLE)
            } finally {
                temp.delete()
            }
            register(target, name, folderId, sourceId)
        }

    /** 相容舊呼叫：從一個資料夾（SAF 樹）把書全部收進來並登記資料夾。 */
    suspend fun importFolder(treeUri: Uri): Int =
        withContext(Dispatchers.IO) {
            val folder = addFolder(treeUri)
            booksIn(folder.id).size
        }

    // ── 書目維護 ──────────────────────────────────────────────────────────

    /**
     * 被刪掉的來源文件 ID，舊版只記書名。
     *
     * 沒有這份名單，刪掉的書下次掃描資料夾又會被收進來——看起來就像「刪不掉」。 使用者主動重新匯入同名檔案時會把這條記錄清掉。
     */
    private fun ignoredNames(): MutableSet<String> {
        val raw = prefs.getString(KEY_IGNORED, null) ?: return mutableSetOf()
        return runCatching {
                val array = JSONArray(raw)
                val names = mutableSetOf<String>()
                for (index in 0 until array.length()) {
                    val name = array.optString(index)
                    if (name.isNotBlank()) names += name
                }
                names
            }
            .getOrDefault(mutableSetOf())
    }

    private fun writeIgnored(names: Set<String>) {
        val array = JSONArray()
        names.forEach { array.put(it) }
        prefs.edit { putString(KEY_IGNORED, array.toString()) }
    }

    /** 記一次「剛剛打開過」。 */
    fun touch(book: ShelfBook) =
        synchronized(prefs) {
            val current = books()
            val existing = current.firstOrNull { it.id == book.id } ?: return@synchronized
            write(
                current.filterNot { it.id == book.id } +
                    existing.copy(lastOpenedAt = System.currentTimeMillis())
            )
        }

    internal fun addOnline(book: ShelfBook): ShelfBook =
        synchronized(prefs) {
            require(book.online)
            val current = books()
            current
                .firstOrNull { it.id == book.id }
                ?.let {
                    return it
                }
            write(current + book)
            return book
        }

    fun remove(book: ShelfBook) =
        synchronized(prefs) {
            if (book.online) OnlineBooks.remove(appContext, book.fileName)
            else if (book.documentUri == null) runCatching { fileOf(book).delete() }
            // 資料夾來的書要留個「已刪除」記號，否則下次同步又會收進來。
            if (book.folderId != null)
                writeIgnored(ignoredNames() + (book.sourceId ?: book.displayName))
            write(books().filterNot { it.id == book.id })
        }

    // ── 內部 ──────────────────────────────────────────────────────────────

    private fun register(
        file: File,
        displayName: String,
        folderId: String?,
        sourceId: String? = null,
    ): ShelfBook =
        synchronized(prefs) {
            val id = digest(file.name)
            val entry =
                ShelfBook(
                    id = id,
                    fileName = file.name,
                    displayName = displayName,
                    addedAt = System.currentTimeMillis(),
                    lastOpenedAt = System.currentTimeMillis(),
                    folderId = folderId,
                    sourceId = sourceId,
                )
            val list =
                books().filterNot {
                    it.id == id || (it.documentUri == null && it.fileName == file.name)
                }
            write(list + entry)
            return entry
        }

    private fun write(list: List<ShelfBook>) {
        val array = JSONArray()
        list.forEach { book ->
            array.put(
                JSONObject()
                    .put("id", book.id)
                    .put("fileName", book.fileName)
                    .put("displayName", book.displayName)
                    .put("addedAt", book.addedAt)
                    .put("lastOpenedAt", book.lastOpenedAt)
                    .put("sourceName", book.sourceName.orEmpty())
                    .put("sourceId", book.sourceId.orEmpty())
                    .put("folderId", book.folderId ?: "")
                    .putOpt("documentUri", book.documentUri)
                    .putOpt("documentSize", book.documentSize.takeIf { it >= 0 })
            )
        }
        prefs.edit { putString(KEY_BOOKS, array.toString()) }
    }

    private fun writeFolders(list: List<ShelfFolder>) {
        val array = JSONArray()
        list.forEach { folder ->
            array.put(
                JSONObject()
                    .put("id", folder.id)
                    .put("treeUri", folder.treeUri)
                    .put("name", folder.name)
                    .put("addedAt", folder.addedAt)
                    .put("lastScanAt", folder.lastScanAt)
            )
        }
        prefs.edit { putString(KEY_FOLDERS, array.toString()) }
    }

    private fun persistPermission(uri: Uri) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    private fun isShelfFile(name: String) =
        BookFormat.fromFileName(name) != null || ImportFormat.fromFileName(name) == ImportFormat.PDF

    private fun sourceId(folderId: String, uri: Uri) = digest("$folderId:$uri")

    private fun uniqueFile(name: String): File {
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "")
        var candidate = File(dir, name)
        var index = 2
        while (candidate.exists()) {
            val next = if (ext.isEmpty()) "$base ($index)" else "$base ($index).$ext"
            candidate = File(dir, next)
            index++
        }
        return candidate
    }

    /** 檔名要塞進檔案系統，路徑分隔字元與控制字元一律換掉。 */
    private fun sanitize(name: String): String {
        val cleaned =
            name
                .map { ch -> if (ch in "/\\:*?\"<>|" || ch.code < 32) '_' else ch }
                .joinToString("")
                .trim()
                .trim('.')
        val safe = cleaned.ifBlank { "未命名" }
        val suffix = "." + safe.substringAfterLast('.', "").take(10)
        var base = safe.substringBeforeLast('.').take(96 - suffix.length)
        while (base.toByteArray().size > 210) base = base.dropLast(1)
        return if (safe.length <= 96 && safe.toByteArray().size <= 255) safe
        else base.trimEnd { it.isHighSurrogate() } + suffix
    }

    private fun queryDisplayName(uri: Uri): String? =
        runCatching {
                appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                }
            }
            .getOrNull()

    private fun digest(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-1").digest(value.toByteArray(Charsets.UTF_8))
        return bytes.toHexString(0, 10)
    }

    private companion object {
        const val PREFS = "book_library"
        const val KEY_BOOKS = "books"
        const val KEY_FOLDERS = "folders"
        const val KEY_IGNORED = "ignored"
        const val DIR_NAME = "books"
    }
}
