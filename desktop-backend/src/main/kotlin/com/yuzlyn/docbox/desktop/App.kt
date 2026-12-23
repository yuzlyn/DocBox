package com.yuzlyn.docbox.desktop

import com.yuzlyn.docbox.desktop.config.AppConfig
import com.yuzlyn.docbox.desktop.db.BackgroundRepository
import com.yuzlyn.docbox.desktop.db.Database
import com.yuzlyn.docbox.desktop.db.DictionaryPackRepository
import com.yuzlyn.docbox.desktop.db.FontRepository
import com.yuzlyn.docbox.desktop.db.LibraryStore
import com.yuzlyn.docbox.desktop.db.NoteStore
import com.yuzlyn.docbox.desktop.db.ProfileStore
import com.yuzlyn.docbox.desktop.db.ProgressStore
import com.yuzlyn.docbox.desktop.db.SettingsStore
import com.yuzlyn.docbox.desktop.db.StatsRepository
import com.yuzlyn.mdeditor.data.FsNoteDataSource
import com.yuzlyn.mdeditor.data.NoteAutoSaver
import com.yuzlyn.mdeditor.data.NoteModel
import com.yuzlyn.mdeditor.data.book.BookLibrary
import com.yuzlyn.mdeditor.data.book.ReadingProgressStore
import com.yuzlyn.mdeditor.data.dictionary.DictionaryStore
import com.yuzlyn.mdeditor.data.export.NoteExportManager
import com.yuzlyn.mdeditor.data.importer.DocumentImporter
import com.yuzlyn.mdeditor.data.importer.ImportFormat
import com.yuzlyn.mdeditor.data.importer.ImportResult
import com.yuzlyn.mdeditor.data.repository.NoteRepository
import com.yuzlyn.mdeditor.data.stats.StatsStore
import java.io.Closeable
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory

/**
 * 桌面后端的依赖装配。
 *
 * 手机版由 `MainActivity` + `ViewModel` 组装这些对象；桌面版没有 Activity， 全部集中在这里，HTTP 层只调用本类暴露的门面。
 */
class DocBoxApp(val config: AppConfig) : Closeable {

    private val log = LoggerFactory.getLogger(DocBoxApp::class.java)

    val database: Database = Database(config.database)
    private val notesDatabase =
        if (config.activeNotesDir == config.notesDir) database else Database(config.notesDatabase())
    val noteStore = NoteStore(notesDatabase)
    val noteRepository = NoteRepository(noteStore)
    val files = FsNoteDataSource(config.activeNotesDir)
    val autoSaver = NoteAutoSaver(noteRepository, files)

    val settingsStore = SettingsStore(database)
    val profileStore = ProfileStore(database)
    val libraryStore = LibraryStore(database)
    val bookLibrary = BookLibrary(config, libraryStore)
    val progressStore = ProgressStore(database)
    val readingProgress = ReadingProgressStore(progressStore)

    val dictionaryPackRepository = DictionaryPackRepository(database)
    val dictionary = DictionaryStore(config, dictionaryPackRepository)

    val statsRepository = StatsRepository(database)
    val statsStore = StatsStore(statsRepository)

    val fontRepository = FontRepository(database)
    val backgroundRepository = BackgroundRepository(database)

    val exporter = NoteExportManager()

    /** 建表、扫描笔记目录、恢复上次没写完的草稿。 */
    fun bootstrap() {
        config.ensureDirectories()
        database.migrate()
        if (notesDatabase !== database) notesDatabase.migrate()
        runBlocking {
            noteRepository.refresh()
            autoSaver.recoverPendingDrafts()
        }
        val bundled = config.dataDir.resolve("bundled-dictionaries")
        val installed =
            dictionary.installBundled(bundled) +
                (System.getenv("DOCBOX_BUNDLED_DICTIONARIES")?.let {
                    dictionary.installBundled(java.nio.file.Path.of(it))
                } ?: 0)
        if (installed > 0) log.info("已展开 {} 本内置词典", installed)
        // 笔记扫描失败时不覆盖数据库（与手机版同一条保护）。
        scanNotes()
        log.info("笔记根目录：{}，数据目录：{}", config.activeNotesDir, config.dataDir)
    }

    /** 重新扫描笔记目录；根目录不可读时只刷新内存快照，不动数据库。 */
    fun scanNotes(): List<NoteModel> = runBlocking {
        val scan = files.scanNotes()
        if (!scan.accessible) {
            log.error("笔记目录不可读，保留数据库现有内容")
            noteRepository.refresh()
        } else {
            noteRepository.applyScan(scan.notes)
        }
    }

    /**
     * 导入一份文档（DOCX/PDF/Markdown/TXT/HTML）为笔记。
     *
     * 与手机版的流程一致：先转 Markdown，再落成 `.md`，最后写库并带上来源格式徽章。
     */
    fun importDocument(path: java.nio.file.Path): ImportedNoteResult {
        return when (val result = DocumentImporter.import(path)) {
            is ImportResult.Failure -> ImportedNoteResult.Failure(result.error.name, result.detail)
            is ImportResult.Success -> {
                val title = titleFor(path.fileName?.toString(), result.text)
                val created =
                    runBlocking { files.createNote(title, FsNoteDataSource.DEFAULT_TAG) }
                        ?: return ImportedNoteResult.Failure("CREATE_FAILED", "无法在笔记目录创建文件")
                val wrote = runBlocking { files.writeContent(created.id, result.text) }
                if (!wrote) {
                    return ImportedNoteResult.Failure("WRITE_FAILED", "写入笔记文件失败")
                }
                val note =
                    created.copy(
                        content = result.text,
                        lastModified = System.currentTimeMillis(),
                        sourceFormat = result.format?.id ?: ImportFormat.TEXT.id,
                        sourceUri = path.toAbsolutePath().normalize().toString(),
                    )
                runBlocking { noteRepository.insert(note) }
                ImportedNoteResult.Success(note, result.format)
            }
        }
    }

    /** 文件名去扩展名 → 首个标题 → 兜底。 */
    private fun titleFor(fileName: String?, content: String): String {
        val fromName = fileName?.substringBeforeLast('.')?.trim()
        if (!fromName.isNullOrBlank()) return fromName
        val heading =
            content
                .lineSequence()
                .map { it.trim() }
                .firstOrNull { it.startsWith("# ") }
                ?.removePrefix("# ")
                ?.trim()
        return heading?.takeIf { it.isNotBlank() } ?: "未命名笔记"
    }

    override fun close() {
        if (notesDatabase !== database) notesDatabase.close()
        database.close()
    }
}

sealed interface ImportedNoteResult {
    data class Success(val note: NoteModel, val format: ImportFormat?) : ImportedNoteResult

    data class Failure(val code: String, val detail: String?) : ImportedNoteResult
}
