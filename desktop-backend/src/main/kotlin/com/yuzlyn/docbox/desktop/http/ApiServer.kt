package com.yuzlyn.docbox.desktop.http

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.yuzlyn.docbox.desktop.DocBoxApp
import com.yuzlyn.docbox.desktop.ImportedNoteResult
import com.yuzlyn.docbox.desktop.config.AppConfig
import com.yuzlyn.mdeditor.data.ImageInsertResult
import com.yuzlyn.mdeditor.data.NoteAttachments
import com.yuzlyn.mdeditor.data.book.Book
import com.yuzlyn.mdeditor.data.book.BookException
import com.yuzlyn.mdeditor.data.book.BookOpener
import com.yuzlyn.mdeditor.data.book.ChapterHtml
import com.yuzlyn.mdeditor.data.book.ReadingProgress
import com.yuzlyn.mdeditor.data.book.ShelfBook
import com.yuzlyn.mdeditor.data.dictionary.DictionaryException
import com.yuzlyn.mdeditor.data.dictionary.DictionaryInfo
import com.yuzlyn.mdeditor.data.dictionary.DictionaryKind
import com.yuzlyn.mdeditor.data.export.CardPosition
import com.yuzlyn.mdeditor.data.export.ExportCard
import com.yuzlyn.mdeditor.data.export.NoteExportFormat
import com.yuzlyn.mdeditor.data.fonts.FontStore
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.CardShape
import com.yuzlyn.mdeditor.data.settings.CaretShape
import com.yuzlyn.mdeditor.data.settings.DarkModeOption
import com.yuzlyn.mdeditor.data.settings.HomeTarget
import com.yuzlyn.mdeditor.data.settings.LauncherGlyph
import com.yuzlyn.mdeditor.data.settings.NoteBackground
import com.yuzlyn.mdeditor.data.settings.NoteBackgroundInk
import com.yuzlyn.mdeditor.data.settings.NoteLayout
import com.yuzlyn.mdeditor.data.settings.NoteSort
import com.yuzlyn.mdeditor.data.settings.SeedColor
import com.yuzlyn.mdeditor.data.settings.ThemeMode
import com.yuzlyn.mdeditor.data.settings.WritingGuide
import com.yuzlyn.mdeditor.data.settings.caretDurations
import com.yuzlyn.mdeditor.data.stats.StatKind
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Executors
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory

/**
 * 本地 HTTP 后端（默认 `127.0.0.1:8765`）。
 *
 * 只用 JDK 内建的 `com.sun.net.httpserver`，不额外引入 Web 框架： 桌面端是单用户、同机访问，重点是启动快、依赖少、出错时看得懂。
 *
 * 所有响应都是 `{"ok":true,"data":…}` / `{"ok":false,"error":{…}}`。
 */
class ApiServer(private val app: DocBoxApp, private val config: AppConfig) {

    private val log = LoggerFactory.getLogger(ApiServer::class.java)
    private val executor = Executors.newFixedThreadPool(4)
    private val server: HttpServer =
        HttpServer.create(InetSocketAddress(config.host, config.port), 0)
    private val desktopToken = System.getenv("DOCBOX_DESKTOP_TOKEN")
    val port
        get() = server.address.port

    fun start() {
        server.createContext("/") { exchange -> handle(exchange) }
        server.executor = executor
        server.start()
        log.info("DocBox desktop backend listening on http://{}:{}", config.host, port)
    }

    fun stop() {
        server.stop(0)
        executor.shutdownNow()
    }

    // ---- 分发 -------------------------------------------------------------

    private fun handle(exchange: HttpExchange) {
        exchange.responseHeaders.add("Access-Control-Allow-Origin", "*")
        exchange.responseHeaders.add("Access-Control-Allow-Headers", "Content-Type, X-DocBox-Token")
        exchange.responseHeaders.add(
            "Access-Control-Allow-Methods",
            "GET,POST,PUT,PATCH,DELETE,OPTIONS",
        )
        try {
            val method = exchange.requestMethod.uppercase()
            if (method == "OPTIONS") {
                exchange.sendResponseHeaders(204, -1)
                return
            }
            if (
                desktopToken != null &&
                    exchange.requestHeaders.getFirst("X-DocBox-Token") != desktopToken
            ) {
                exchange.sendResponseHeaders(403, -1)
                return
            }
            val path = exchange.requestURI.path.removePrefix("/api").trim('/')
            val query = parseQuery(exchange.requestURI.rawQuery)
            val body =
                if (method == "POST" || method == "PUT" || method == "PATCH") {
                    exchange.requestBody.readAllBytes().toString(Charsets.UTF_8)
                } else {
                    ""
                }
            route(exchange, method, path, query, Json.readMap(body))
        } catch (e: ApiException) {
            respondJson(exchange, e.status, errorPayload(e.code, e.message))
        } catch (e: BookException) {
            respondJson(exchange, 400, errorPayload(e.error.name, e.message))
        } catch (e: DictionaryException) {
            respondJson(exchange, 400, errorPayload(e.error.name, e.message))
        } catch (e: IllegalArgumentException) {
            respondJson(exchange, 400, errorPayload("BAD_REQUEST", e.message))
        } catch (e: Throwable) {
            log.error("请求处理失败：{} {}", exchange.requestMethod, exchange.requestURI, e)
            respondJson(exchange, 500, errorPayload("INTERNAL", e.message))
        } finally {
            exchange.close()
        }
    }

    private fun route(
        exchange: HttpExchange,
        method: String,
        path: String,
        query: Map<String, String>,
        body: Map<String, Any?>,
    ) {
        when {
            method == "GET" && path == "health" ->
                ok(
                    exchange,
                    mapOf(
                        "status" to "ok",
                        "database" to if (config.database.embedded) "H2" else "MySQL",
                        "version" to "0.1.0",
                        "notesDir" to config.activeNotesDir.toString(),
                        "preferredNotesDir" to config.preferredNotesDir().toString(),
                        "dataDir" to config.dataDir.toString(),
                    ),
                )

            // ---- 设置 / 名片 ------------------------------------------------

            method == "GET" && path == "settings" -> ok(exchange, app.settingsStore.load())
            method == "PATCH" && path == "settings" -> {
                val updated = app.settingsStore.update { current -> patchSettings(current, body) }
                ok(exchange, updated)
            }

            method == "GET" && path == "profile" -> ok(exchange, app.profileStore.load())
            method == "PATCH" && path == "profile" -> {
                val updated =
                    app.profileStore.update { current ->
                        current.copy(
                            nickname = (body["nickname"] as? String)?.trim() ?: current.nickname,
                            email = (body["email"] as? String)?.trim() ?: current.email,
                            github = (body["github"] as? String)?.trim() ?: current.github,
                            avatarPath = body["avatarPath"] as? String ?: current.avatarPath,
                        )
                    }
                ok(exchange, updated)
            }

            // ---- 笔记 --------------------------------------------------------

            method == "GET" && path == "notes" -> {
                val all = runBlocking { app.noteRepository.refresh() }
                val tag = query["tag"]
                val sort = query["sort"]
                val filtered = all.filter { tag.isNullOrBlank() || it.notebookTag == tag }
                val sorted =
                    when (sort) {
                        "created" -> filtered.sortedByDescending { it.createdAt }
                        "modified",
                        "custom",
                        null -> filtered.sortedByDescending { it.lastModified }
                        else -> filtered.sortedByDescending { it.lastModified }
                    }
                ok(exchange, sorted)
            }

            method == "POST" && path == "notes/folder" -> {
                val pathValue =
                    body.str("path") ?: throw ApiException(400, "MISSING_PATH", "缺少目录路径")
                val target = config.selectNotesDir(Path.of(pathValue))
                ok(exchange, mapOf("path" to target.toString()))
            }

            method == "POST" && path == "notes/scan" -> ok(exchange, app.scanNotes())

            method == "POST" && path == "notes/create" -> {
                val title =
                    body.str("title") ?: throw ApiException(400, "MISSING_TITLE", "缺少 title")
                val tag =
                    body.str("notebookTag") ?: com.yuzlyn.mdeditor.data.FsNoteDataSource.DEFAULT_TAG
                val created =
                    runBlocking { app.files.createNote(title, tag) }
                        ?: throw ApiException(500, "CREATE_FAILED", "无法创建笔记文件")
                runBlocking { app.noteRepository.insert(created) }
                ok(exchange, created)
            }

            method == "GET" && path == "notes/item" -> ok(exchange, requireNote(query["id"]))

            method == "PATCH" && path == "notes/layout" -> {
                val id = requireNote(query["id"]).id
                runBlocking {
                    with(app.noteRepository) {
                        if ("verticalLayout" in body)
                            setVerticalLayout(id, body["verticalLayout"] as? Boolean)
                        if ("writingGuide" in body)
                            setWritingGuide(
                                id,
                                body.str("writingGuide")?.let { WritingGuide.fromId(it).id },
                            )
                        if ("backgroundPreset" in body)
                            setBackgroundPreset(
                                id,
                                body.str("backgroundPreset")?.let { NoteBackground.fromId(it).id },
                            )
                        if ("backgroundInk" in body)
                            setBackgroundInk(
                                id,
                                body.str("backgroundInk")?.let { NoteBackgroundInk.fromId(it).id },
                            )
                        if ("noteFont" in body) setNoteFont(id, body.str("noteFont"))
                    }
                }
                ok(exchange, requireNote(id))
            }

            method == "PUT" && path == "notes/item" -> {
                val note = requireNote(query["id"])
                val title = body.str("title") ?: note.title
                val content = body["content"] as? String ?: note.content
                app.autoSaver.markLoaded(note.id, note.title, note.content)
                app.autoSaver.onEdit(note.id, title, content)
                runBlocking { app.autoSaver.flushAndWait(note.id) }
                val state = app.autoSaver.states.value[note.id]?.name ?: "IDLE"
                val saved = runBlocking { app.noteRepository.getNote(note.id) }
                ok(exchange, mapOf("state" to state, "note" to saved))
            }

            method == "DELETE" && path == "notes/item" -> {
                val note = requireNote(query["id"])
                app.autoSaver.discard(note.id)
                runBlocking {
                    app.files.deleteDocument(note.id)
                    app.noteRepository.delete(note.id)
                }
                ok(exchange, mapOf("deleted" to note.id))
            }

            method == "GET" && path == "notes/draft" -> {
                val id = query["id"] ?: throw ApiException(400, "MISSING_ID", "缺少 id")
                ok(exchange, runBlocking { app.noteRepository.getDraft(id) })
            }

            method == "PUT" && path == "notes/draft" -> {
                val id = query["id"] ?: throw ApiException(400, "MISSING_ID", "缺少 id")
                runBlocking {
                    app.noteRepository.writeDraft(
                        id,
                        body.str("title") ?: "",
                        body["content"] as? String ?: "",
                    )
                }
                ok(exchange, mapOf("saved" to true))
            }

            method == "DELETE" && path == "notes/draft" -> {
                val id = query["id"] ?: throw ApiException(400, "MISSING_ID", "缺少 id")
                runBlocking { app.noteRepository.deleteDraft(id) }
                ok(exchange, mapOf("deleted" to id))
            }

            method == "POST" && path == "notes/image" -> {
                val note = requireNote(query["id"])
                val source = body.str("path") ?: throw ApiException(400, "MISSING_PATH", "缺少图片路径")
                val result = runBlocking {
                    NoteAttachments.insertImage(app.files.fileOf(note.id), Path.of(source))
                }
                when (result) {
                    is ImageInsertResult.Success ->
                        ok(
                            exchange,
                            mapOf("markdownPath" to result.markdownPath, "alt" to result.alt),
                        )

                    is ImageInsertResult.Failure ->
                        throw ApiException(400, result.error.name, result.detail)
                }
            }

            // ---- 导入 / 导出 --------------------------------------------------

            method == "POST" && path == "import" -> {
                val source = body.str("path") ?: throw ApiException(400, "MISSING_PATH", "缺少文件路径")
                when (val result = app.importDocument(Path.of(source))) {
                    is ImportedNoteResult.Success ->
                        ok(exchange, mapOf("note" to result.note, "format" to result.format?.id))

                    is ImportedNoteResult.Failure ->
                        throw ApiException(400, result.code, result.detail)
                }
            }

            method == "POST" && path == "export" -> {
                val note = requireNote(body.str("id") ?: query["id"])
                val format = resolveExportFormat(body.str("format") ?: "markdown")
                val card =
                    body.str("card")?.let {
                        ExportCard(it.lines(), null, CardPosition.fromId(body.str("cardPosition")))
                    }
                val settings = app.settingsStore.load()
                val result =
                    app.exporter.build(
                        note.title,
                        note.content,
                        format,
                        card,
                        WritingGuide.fromId(note.writingGuide ?: settings.writingGuide),
                        note.verticalLayout ?: settings.verticalLayout,
                    )
                val target = app.exporter.save(note.title, result, format, config.exportsDir)
                ok(
                    exchange,
                    mapOf(
                        "path" to target.toString(),
                        "fileName" to target.fileName.toString(),
                        "bytes" to result.bytes.size,
                    ),
                )
            }

            // ---- 书库 --------------------------------------------------------

            method == "GET" && path == "books" ->
                ok(
                    exchange,
                    mapOf(
                        "books" to app.bookLibrary.books(),
                        "folders" to app.bookLibrary.folders(),
                    ),
                )

            method == "POST" && path == "books/import" -> {
                val source = body.str("path") ?: throw ApiException(400, "MISSING_PATH", "缺少文件路径")
                ok(exchange, app.bookLibrary.import(Path.of(source)))
            }

            method == "POST" && path == "books/export" -> {
                val ids =
                    (body["ids"] as? List<*>)?.filterIsInstance<String>()?.distinct().orEmpty()
                if (ids.isEmpty()) throw ApiException(400, "MISSING_ID", "缺少书籍 id")
                val shelf = app.bookLibrary.books().associateBy { it.id }
                val selected =
                    ids.map { shelf[it] ?: throw ApiException(404, "BOOK_NOT_FOUND", "书籍不存在：$it") }
                val directory = Files.createDirectories(config.exportsDir)
                selected.forEach { book ->
                    val source = app.bookLibrary.fileOf(book)
                    val fileName = source.fileName.toString()
                    var number = 1
                    while (true) {
                        val target = if (number == 1) fileName else "($number) $fileName"
                        try {
                            Files.copy(source, directory.resolve(target))
                            break
                        } catch (_: FileAlreadyExistsException) {
                            number++
                        }
                    }
                }
                ok(exchange, mapOf("path" to directory.toString()))
            }

            method == "DELETE" && path == "books/item" -> {
                val id = query["id"] ?: throw ApiException(400, "MISSING_ID", "缺少书籍 id")
                val book =
                    app.bookLibrary.books().firstOrNull { it.id == id }
                        ?: throw ApiException(404, "BOOK_NOT_FOUND", "书籍不存在：$id")
                app.bookLibrary.remove(book)
                ok(exchange, mapOf("deleted" to id))
            }

            method == "POST" && path == "books/folder" -> {
                val source = body.str("path") ?: throw ApiException(400, "MISSING_PATH", "缺少目录路径")
                ok(exchange, app.bookLibrary.addFolder(Path.of(source)))
            }

            method == "DELETE" && path == "books/folder" -> {
                val id = query["id"] ?: throw ApiException(400, "MISSING_ID", "缺少目录 id")
                val folder =
                    app.bookLibrary.folderOf(id)
                        ?: throw ApiException(404, "FOLDER_NOT_FOUND", "目录不存在：$id")
                app.bookLibrary.removeFolder(folder, removeBooks = query["removeBooks"] == "true")
                ok(exchange, mapOf("deleted" to id))
            }

            method == "GET" && path == "books/meta" -> {
                val (shelf, book) = openBook(query["id"])
                book.use {
                    ok(
                        exchange,
                        mapOf(
                            "book" to shelf,
                            "metadata" to it.metadata,
                            "chapterCount" to it.chapterCount,
                            "readingDirection" to it.readingDirection,
                            "toc" to it.toc,
                        ),
                    )
                }
            }

            method == "GET" && path == "books/chapter" -> {
                val index = query["index"]?.toIntOrNull() ?: 0
                val cornerQuotes = query["cornerQuotes"]?.toBooleanStrictOrNull() ?: true
                val (_, book) = openBook(query["id"])
                book.use {
                    val content = runBlocking { it.readChapter(index) }
                    val html = ChapterHtml.fragment(it, content, index, cornerQuotes)
                    ok(
                        exchange,
                        mapOf(
                            "index" to index,
                            "html" to html,
                            "title" to it.toc.firstOrNull { entry -> entry.chapter == index }?.title,
                        ),
                    )
                }
            }

            method == "GET" && path == "books/resource" -> {
                val key = query["key"] ?: throw ApiException(400, "MISSING_KEY", "缺少资源 key")
                val (_, book) = openBook(query["id"])
                book.use {
                    val resource =
                        runBlocking { it.readResource(key) }
                            ?: throw ApiException(404, "RESOURCE_NOT_FOUND", "资源不存在：$key")
                    respondBytes(exchange, 200, resource.bytes, resource.mime)
                }
            }

            method == "GET" && path == "books/pdf" -> {
                val shelf = shelfBook(query["id"])
                if (shelf.extension != "PDF") throw ApiException(400, "BAD_FORMAT", "非 PDF 文件")
                val file = app.bookLibrary.fileOf(shelf)
                app.bookLibrary.touch(shelf)
                exchange.responseHeaders.set("Content-Type", "application/pdf")
                exchange.responseHeaders.set("X-Content-Type-Options", "nosniff")
                exchange.responseHeaders.set("Cache-Control", "no-store")
                exchange.sendResponseHeaders(200, Files.size(file))
                exchange.responseBody.use { Files.copy(file, it) }
            }

            method == "GET" && path == "books/cover" -> {
                val shelf = shelfBook(query["id"])
                val cover =
                    if (shelf.extension == "PDF") {
                        app.bookLibrary.pdfCover(shelf)
                    } else {
                        BookOpener.open(app.bookLibrary.fileOf(shelf), shelf.displayName).use { book
                            ->
                            runBlocking { book.cover() }
                                ?: throw ApiException(404, "COVER_NOT_FOUND", "这本书没有封面")
                        }
                    }
                respondBytes(exchange, 200, cover, "image/jpeg")
            }

            method == "GET" && path == "books/progress" -> {
                val (shelf, book) = openBook(query["id"])
                book.use {
                    val key = app.readingProgress.keyOf(it)
                    ok(
                        exchange,
                        mapOf(
                            "key" to key,
                            "progress" to app.readingProgress.load(key),
                            "book" to shelf,
                        ),
                    )
                }
            }

            method == "PUT" && path == "books/progress" -> {
                val (shelf, book) = openBook(query["id"])
                book.use {
                    val key = app.readingProgress.keyOf(it)
                    val progress =
                        ReadingProgress(
                            chapter = body.int("chapter"),
                            anchor = body.str("anchor"),
                            fraction = body.double("fraction").toFloat(),
                            updatedAt = System.currentTimeMillis(),
                        )
                    app.readingProgress.save(key, progress)
                    ok(exchange, mapOf("key" to key, "progress" to progress, "book" to shelf))
                }
            }

            // ---- 词典 --------------------------------------------------------

            method == "GET" && path == "dictionaries" -> ok(exchange, app.dictionary.installed())

            method == "POST" && path == "dictionaries/import" -> {
                val kind =
                    DictionaryKind.fromId(body.str("kind"))
                        ?: throw ApiException(400, "BAD_KIND", "需要指定词典语言方向")
                val paths =
                    body.list("paths").mapNotNull { it?.toString()?.takeIf(String::isNotBlank) }
                if (paths.isEmpty()) throw ApiException(400, "MISSING_PATH", "缺少词典文件路径")
                ok(exchange, app.dictionary.import(paths.map { Path.of(it) }, kind))
            }

            method == "POST" && path == "dictionaries/bundled" -> {
                val source = body.str("path") ?: throw ApiException(400, "MISSING_PATH", "缺少内置词典目录")
                ok(exchange, mapOf("installed" to app.dictionary.installBundled(Path.of(source))))
            }

            method == "DELETE" && path == "dictionaries/item" -> {
                val id = query["id"] ?: throw ApiException(400, "MISSING_ID", "缺少词典 id")
                val info: DictionaryInfo =
                    app.dictionary.installed().firstOrNull { it.id == id }
                        ?: throw ApiException(404, "DICTIONARY_NOT_FOUND", "词典不存在：$id")
                ok(exchange, mapOf("deleted" to app.dictionary.delete(info)))
            }

            method == "POST" && path == "dictionaries/lookup" -> {
                val term = body.str("term") ?: throw ApiException(400, "MISSING_TERM", "缺少查询词")
                val kind =
                    DictionaryKind.fromId(body.str("kind"))
                        ?: throw ApiException(400, "BAD_KIND", "需要指定词典语言方向")
                ok(exchange, app.dictionary.lookup(term, kind))
            }

            // ---- 统计 --------------------------------------------------------

            method == "GET" && path == "stats" -> {
                val from = query["from"] ?: com.yuzlyn.mdeditor.data.stats.StatsDates.daysAgo(365)
                val to = query["to"] ?: com.yuzlyn.mdeditor.data.stats.StatsDates.today()
                val snapshot = app.statsRepository.snapshot(from, to)
                ok(
                    exchange,
                    mapOf(
                        "from" to from,
                        "to" to to,
                        "totals" to snapshot.totals(from, to),
                        "rankingRead" to snapshot.ranking(from, to, StatKind.READ),
                        "rankingEdit" to snapshot.ranking(from, to, StatKind.EDIT),
                        "activity" to snapshot.activity(from, to).values,
                        "rows" to snapshot.between(from, to),
                    ),
                )
            }

            method == "POST" && path == "stats/record" -> {
                val kind =
                    StatKind.fromId(body.str("kind") ?: "")
                        ?: throw ApiException(400, "BAD_KIND", "kind 只能是 r/o/e")
                app.statsStore.record(
                    kind = kind,
                    key = body.str("key") ?: throw ApiException(400, "MISSING_KEY", "缺少 key"),
                    name = body.str("name") ?: "",
                    value = body.long("value", 1L),
                )
                ok(exchange, mapOf("recorded" to true))
            }

            method == "DELETE" && path == "stats" -> {
                app.statsStore.clear()
                ok(exchange, mapOf("cleared" to true))
            }

            // ---- 字体 / 背景图 ------------------------------------------------

            method == "GET" && path == "fonts" ->
                ok(
                    exchange,
                    mapOf(
                        "fonts" to FontStore.list(config),
                        "meta" to app.fontRepository.list(),
                        "system" to FontStore.SYSTEM,
                    ),
                )

            method == "POST" && path == "fonts/import" -> {
                val source = body.str("path") ?: throw ApiException(400, "MISSING_PATH", "缺少字体文件")
                val fileName =
                    FontStore.import(config, Path.of(source))
                        ?: throw ApiException(400, "FONT_IMPORT_FAILED", "字体导入失败")
                val file = FontStore.fileOf(config, fileName)
                app.fontRepository.upsert(
                    fileName,
                    fileName.substringBeforeLast('.'),
                    file?.let { runCatching { java.nio.file.Files.size(it) }.getOrDefault(0L) }
                        ?: 0L,
                )
                ok(exchange, mapOf("fileName" to fileName))
            }

            method == "DELETE" && path == "fonts/item" -> {
                val fileName = query["file"] ?: throw ApiException(400, "MISSING_FILE", "缺少字体文件名")
                ok(exchange, mapOf("deleted" to FontStore.delete(config, fileName)))
            }

            method == "GET" && path == "backgrounds" ->
                ok(
                    exchange,
                    mapOf(
                        "files" to
                            com.yuzlyn.mdeditor.data.backgrounds.BackgroundStore.list(config),
                        "meta" to app.backgroundRepository.list(),
                    ),
                )

            method == "POST" && path == "backgrounds/import" -> {
                val source = body.str("path") ?: throw ApiException(400, "MISSING_PATH", "缺少图片路径")
                val target =
                    com.yuzlyn.mdeditor.data.backgrounds.BackgroundStore.import(
                        config,
                        Path.of(source),
                    ) ?: throw ApiException(400, "BACKGROUND_IMPORT_FAILED", "背景图导入失败")
                val file = Path.of(target)
                app.backgroundRepository.upsert(
                    file.fileName.toString(),
                    target,
                    runCatching { java.nio.file.Files.size(file) }.getOrDefault(0L),
                )
                ok(exchange, mapOf("path" to target))
            }

            method == "DELETE" && path == "backgrounds/item" -> {
                val target = query["path"] ?: throw ApiException(400, "MISSING_PATH", "缺少图片路径")
                val deleted = com.yuzlyn.mdeditor.data.backgrounds.BackgroundStore.delete(target)
                runCatching { app.backgroundRepository.delete(Path.of(target).fileName.toString()) }
                ok(exchange, mapOf("deleted" to deleted))
            }

            else -> throw ApiException(404, "NOT_FOUND", "未知端点：$method /api/$path")
        }
    }

    // ---- 辅助 -------------------------------------------------------------

    private fun resolveExportFormat(raw: String): NoteExportFormat {
        return when (raw.trim().lowercase()) {
            "md",
            "markdown" -> NoteExportFormat.MARKDOWN
            "txt",
            "text",
            "plain" -> NoteExportFormat.TEXT
            "docx",
            "word" -> NoteExportFormat.WORD
            "pdf",
            "png",
            "image",
            "img" -> throw ApiException(400, "BAD_FORMAT", "PDF/PNG 由桌面端前端渲染，后端不支持：$raw")
            else ->
                runCatching { NoteExportFormat.valueOf(raw.trim().uppercase()) }
                    .getOrElse { throw ApiException(400, "BAD_FORMAT", "不支持的导出格式：$raw") }
        }
    }

    private fun requireNote(id: String?): com.yuzlyn.mdeditor.data.NoteModel {
        val noteId = id ?: throw ApiException(400, "MISSING_ID", "缺少笔记 id")
        return runBlocking { app.noteRepository.getNote(noteId) }
            ?: throw ApiException(404, "NOTE_NOT_FOUND", "笔记不存在：$noteId")
    }

    private fun shelfBook(id: String?): ShelfBook {
        val bookId = id ?: throw ApiException(400, "MISSING_ID", "缺少书籍 id")
        return app.bookLibrary.books().firstOrNull { it.id == bookId }
            ?: throw ApiException(404, "BOOK_NOT_FOUND", "书籍不存在：$bookId")
    }

    private fun openBook(id: String?): Pair<ShelfBook, Book> {
        val shelf = shelfBook(id)
        val book = BookOpener.open(app.bookLibrary.fileOf(shelf), shelf.displayName)
        return shelf to book
    }

    private fun patchSettings(current: AppSettings, body: Map<String, Any?>): AppSettings {
        var next = current
        body.str("language")?.let { next = next.copy(language = AppLanguage.fromTag(it)) }
        body.str("themeMode")?.let { value ->
            runCatching { ThemeMode.valueOf(value) }
                .getOrNull()
                ?.let { next = next.copy(themeMode = it) }
        }
        body.str("seedColor")?.let { value ->
            runCatching { SeedColor.valueOf(value) }
                .getOrNull()
                ?.let { next = next.copy(seedColor = it) }
        }
        body.str("launcherGlyph")?.let {
            next = next.copy(launcherGlyph = LauncherGlyph.fromId(it))
        }
        body.str("darkMode")?.let { value ->
            runCatching { DarkModeOption.valueOf(value) }
                .getOrNull()
                ?.let { next = next.copy(darkMode = it) }
        }
        body.str("noteLayout")?.let { value ->
            runCatching { NoteLayout.valueOf(value) }
                .getOrNull()
                ?.let { next = next.copy(noteLayout = it) }
        }
        body.str("noteSort")?.let { value ->
            runCatching { NoteSort.valueOf(value) }
                .getOrNull()
                ?.let { next = next.copy(noteSort = it) }
        }
        body.str("cardShape")?.let { value ->
            runCatching { CardShape.valueOf(value) }
                .getOrNull()
                ?.let { next = next.copy(cardShape = it) }
        }
        body.str("noteFont")?.let { next = next.copy(noteFont = it) }
        body.str("readerFont")?.let { next = next.copy(readerFont = it) }
        body.str("noteBackground")?.let { next = next.copy(noteBackground = it) }
        body.str("noteBackgroundPreset")?.let {
            next = next.copy(noteBackgroundPreset = NoteBackground.fromId(it).id)
        }
        body.str("noteBackgroundInk")?.let {
            next = next.copy(noteBackgroundInk = NoteBackgroundInk.fromId(it).id)
        }
        body["verticalLayout"]?.let {
            next = next.copy(verticalLayout = body.bool("verticalLayout"))
        }
        body["showLineNumbers"]?.let {
            next = next.copy(showLineNumbers = body.bool("showLineNumbers"))
        }
        body.str("caretShape")?.let { name ->
            CaretShape.entries.find { it.name == name }?.let { next = next.copy(caretShape = it) }
        }
        body["caretBlink"]?.let { next = next.copy(caretBlink = body.bool("caretBlink")) }
        body["caretDuration"]?.let {
            val duration = body.int("caretDuration", -1)
            if (duration in caretDurations) next = next.copy(caretDuration = duration)
        }
        body.str("writingGuide")?.let {
            next = next.copy(writingGuide = WritingGuide.fromId(it).id)
        }
        body.str("readerTheme")?.let { next = next.copy(readerTheme = it) }
        body["readerVertical"]?.let {
            next = next.copy(readerVertical = body.bool("readerVertical"))
        }
        body["readerTextScale"]?.let {
            next = next.copy(readerTextScale = body.int("readerTextScale", 100))
        }
        body
            .str("pdfMode")
            ?.takeIf { it in setOf("paged", "scroll-h", "scroll-v") }
            ?.let { next = next.copy(pdfMode = it) }
        body["pdfMargin"]?.let {
            next = next.copy(pdfMargin = body.int("pdfMargin", 20).coerceIn(0, 40))
        }
        body["pdfRightToLeft"]?.let {
            next = next.copy(pdfRightToLeft = body.bool("pdfRightToLeft"))
        }
        body
            .str("coverStyle")
            ?.takeIf { it in setOf("fit", "large", "trim", "caption", "hidden") }
            ?.let { next = next.copy(coverStyle = it) }
        body.str("readerMode")?.let { next = next.copy(readerMode = it) }
        body["readerLineHeightTenths"]?.let {
            next = next.copy(readerLineHeightTenths = body.int("readerLineHeightTenths", 17))
        }
        body["readerMargin"]?.let { next = next.copy(readerMargin = body.int("readerMargin", 20)) }
        body["readerCornerQuotes"]?.let {
            next = next.copy(readerCornerQuotes = body.bool("readerCornerQuotes"))
        }
        body.str("homeTarget")?.let { next = next.copy(homeTarget = HomeTarget.fromId(it)) }
        body["statsEnabled"]?.let { next = next.copy(statsEnabled = body.bool("statsEnabled")) }
        body["statsTrackReading"]?.let {
            next = next.copy(statsTrackReading = body.bool("statsTrackReading"))
        }
        body["statsTrackDocuments"]?.let {
            next = next.copy(statsTrackDocuments = body.bool("statsTrackDocuments"))
        }
        body["statsShowHeatmap"]?.let {
            next = next.copy(statsShowHeatmap = body.bool("statsShowHeatmap"))
        }
        body["statsShowRanking"]?.let {
            next = next.copy(statsShowRanking = body.bool("statsShowRanking"))
        }
        body["cardEnabled"]?.let { next = next.copy(cardEnabled = body.bool("cardEnabled")) }
        body.str("cardPosition")?.let {
            next = next.copy(cardPosition = CardPosition.fromId(it).id)
        }
        body["cardShowAvatar"]?.let {
            next = next.copy(cardShowAvatar = body.bool("cardShowAvatar"))
        }
        body["cardShowNickname"]?.let {
            next = next.copy(cardShowNickname = body.bool("cardShowNickname"))
        }
        body["cardShowEmail"]?.let { next = next.copy(cardShowEmail = body.bool("cardShowEmail")) }
        body["cardShowGithub"]?.let {
            next = next.copy(cardShowGithub = body.bool("cardShowGithub"))
        }
        return next
    }

    private fun parseQuery(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split('&')
            .mapNotNull { part ->
                val index = part.indexOf('=')
                if (index <= 0) return@mapNotNull null
                val key = URLDecoder.decode(part.substring(0, index), Charsets.UTF_8)
                val value = URLDecoder.decode(part.substring(index + 1), Charsets.UTF_8)
                key to value
            }
            .toMap()
    }

    private fun ok(exchange: HttpExchange, data: Any?) {
        respondJson(exchange, 200, mapOf("ok" to true, "data" to data))
    }

    private fun errorPayload(code: String, message: String?): Map<String, Any?> =
        mapOf("ok" to false, "error" to mapOf("code" to code, "message" to message.orEmpty()))

    private fun respondJson(exchange: HttpExchange, status: Int, payload: Any) {
        val bytes = Json.write(payload).toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun respondBytes(exchange: HttpExchange, status: Int, bytes: ByteArray, mime: String) {
        exchange.responseHeaders.add("Content-Type", mime)
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private class ApiException(val status: Int, val code: String, message: String?) :
        Exception(message)
}
