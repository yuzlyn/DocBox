package com.yuzlyn.mdeditor.data

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory

/**
 * 一次文件夹扫描的结果。
 *
 * [accessible] 为 false 代表根目录当下读不到（磁盘没挂上、权限被改）。 这种情况呼叫端不能把扫描结果当成“文件都被删了”，否则数据库里还好好的内容会被清空。
 */
data class NoteScan(val notes: List<NoteModel>, val accessible: Boolean)

/**
 * 桌面版的笔记文件来源（对应手机版的 [SafNoteDataSource]）。
 *
 * 差异只在 IO：手机版走 SAF 的 `content://`，桌面版直接走 `java.nio.file`。 可靠性契约保持不变：
 * - “读不到”与“文件是空”用 null / "" 区分；
 * - 写入先落临时档、比对长度、再原子替换，写失败不会把旧内容吃掉。
 *
 * 笔记 id 是相对笔记根目录的路径（统一用 `/`），既是主键也是文件位置。
 */
class FsNoteDataSource(private val root: Path) {

    private val writeMutex = Mutex()

    /** 扫描整个笔记目录。 */
    suspend fun scanNotes(): NoteScan =
        withContext(Dispatchers.IO) {
            if (!root.isDirectory()) {
                log.error("筆記根目錄不存在或不可讀：{}", root)
                return@withContext NoteScan(emptyList(), accessible = false)
            }

            val files = mutableListOf<Pair<Path, String>>()
            val traversed =
                try {
                    Files.walk(root, MAX_DEPTH).use { stream ->
                        val iterator = stream.iterator()
                        while (iterator.hasNext()) {
                            if (files.size >= MAX_FILES) break
                            val path = iterator.next()
                            if (
                                path.isRegularFile() && path.name.endsWith(".md", ignoreCase = true)
                            ) {
                                val relative = root.relativize(path)
                                val parent = relative.parent
                                val tag = parent?.name ?: root.name ?: DEFAULT_TAG
                                files.add(path to tag)
                            }
                        }
                    }
                    true
                } catch (e: Exception) {
                    log.error("掃描筆記目錄失敗：{}", e.message, e)
                    false
                }
            if (!traversed) return@withContext NoteScan(emptyList(), accessible = false)

            val notes =
                files.map { (path, tag) ->
                    val fileName = path.name
                    val title =
                        if (fileName.endsWith(".md", ignoreCase = true)) {
                            fileName.dropLast(3)
                        } else {
                            fileName
                        }
                    val text = readText(path)
                    val modified =
                        runCatching { Files.getLastModifiedTime(path).toMillis() }.getOrDefault(0L)
                    val relative = root.relativize(path).joinToString("/")
                    NoteModel(
                        id = relative,
                        title = title,
                        uriString = relative,
                        content = text ?: "",
                        notebookTag = tag,
                        lastModified = modified,
                        createdAt = modified,
                        contentUnavailable = text == null,
                    )
                }
            NoteScan(notes, accessible = true)
        }

    /** 新建一篇笔记；[notebookTag] 不是根目录名时，在对应子目录下建立。 */
    suspend fun createNote(title: String, notebookTag: String): NoteModel? =
        withContext(Dispatchers.IO) {
            runCatching {
                    val rootName = root.name ?: DEFAULT_TAG
                    val dir =
                        if (
                            notebookTag.isNotBlank() &&
                                notebookTag != DEFAULT_TAG &&
                                notebookTag != rootName
                        ) {
                            root.resolve(sanitize(notebookTag)).also { Files.createDirectories(it) }
                        } else {
                            root
                        }
                    Files.createDirectories(dir)

                    val timestamp = System.currentTimeMillis()
                    val stamp =
                        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
                            .format(Date(timestamp))
                    val base = sanitize(title)
                    var target = dir.resolve("${base}_$stamp.md")
                    var index = 2
                    while (Files.exists(target)) {
                        target = dir.resolve("${base}_${stamp}_$index.md")
                        index++
                    }
                    Files.writeString(target, "", StandardCharsets.UTF_8)

                    val relative = root.relativize(target).joinToString("/")
                    NoteModel(
                        id = relative,
                        title = title,
                        uriString = relative,
                        content = "",
                        notebookTag = if (dir == root) rootName else dir.name,
                        lastModified = timestamp,
                        createdAt = timestamp,
                    )
                }
                .onFailure { log.error("建立筆記失敗：{}", it.message, it) }
                .getOrNull()
        }

    /**
     * 把内容写回 `.md` 档。
     *
     * 先写同目录的 `.tmp`、`fsync`、比对长度，再原子替换。 任何一步不对就回 false，由呼叫端保留草稿下次再试。
     */
    suspend fun writeContent(noteId: String, content: String): Boolean =
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val target = resolve(noteId)
                val bytes = content.toByteArray(StandardCharsets.UTF_8)
                try {
                    Files.createDirectories(target.parent)
                    val temp = target.resolveSibling(".${target.name}.tmp")
                    Files.newOutputStream(temp).use { output ->
                        output.write(bytes)
                        output.flush()
                        if (output is java.io.FileOutputStream) {
                            runCatching { output.fd.sync() }
                        }
                    }
                    val actual = Files.size(temp)
                    if (actual != bytes.size.toLong()) {
                        log.error("寫入長度不符：預期 {}，實際 {}", bytes.size, actual)
                        Files.deleteIfExists(temp)
                        return@withLock false
                    }
                    try {
                        Files.move(
                            temp,
                            target,
                            StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING,
                        )
                    } catch (_: Exception) {
                        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
                    }
                    true
                } catch (e: Exception) {
                    log.error("寫回筆記失敗：{}，{}", noteId, e.message, e)
                    false
                }
            }
        }

    suspend fun deleteDocument(noteId: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching { Files.deleteIfExists(resolve(noteId)) }
                .onFailure { log.error("刪除筆記失敗：{}，{}", noteId, it.message, it) }
                .getOrDefault(false)
        }

    /** 笔记对应的实际文件。 */
    fun fileOf(noteId: String): Path = resolve(noteId)

    /** 该笔记所在的文件夹（附件图片放在它下面的 `images/`）。 */
    fun directoryOf(noteId: String): Path = resolve(noteId).parent

    private fun resolve(noteId: String): Path {
        val normalized = noteId.replace('\\', '/')
        require(!normalized.startsWith("/") && !normalized.contains("..")) { "非法的筆記 id：$noteId" }
        return root.resolve(normalized).normalize()
    }

    /** 读不到回传 null；空文件回传空字符串。两者意义不同，不能混用。 */
    private fun readText(path: Path): String? =
        try {
            Files.readString(path, StandardCharsets.UTF_8)
        } catch (e: Exception) {
            log.error("讀取筆記失敗：{}，{}", path, e.message)
            null
        }

    private fun sanitize(name: String): String {
        val cleaned =
            name.map { ch -> if (ch.code < 0x20 || ch in FORBIDDEN) '_' else ch }.joinToString("")
        return cleaned.trim().take(96).ifBlank { "note" }
    }

    companion object {
        const val DEFAULT_TAG = "默認筆記本"

        private const val MAX_DEPTH = 8
        private const val MAX_FILES = 20_000
        private val FORBIDDEN = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
        private val log = LoggerFactory.getLogger(FsNoteDataSource::class.java)
    }
}
