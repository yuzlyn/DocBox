package com.yuzlyn.mdeditor.data.source

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import com.yuzlyn.mdeditor.data.book.*
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.nodes.Entities

private fun File.publish(write: (File) -> Unit) {
    parentFile?.mkdirs()
    val temp = File.createTempFile("part-", ".tmp", parentFile)
    try {
        write(temp)
        if (temp.length() == 0L) fail(Problem.EMPTY)
        Files.move(
            temp.toPath(),
            toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
    } finally {
        temp.delete()
    }
}

/**
 * Only generated IDs reach disk. An index contains no script, headers, subscription or raw HTML.
 */
internal object OnlineBooks {
    private val valid = Regex("[0-9a-f]{32}")

    fun isValidId(id: String) = valid.matches(id)

    fun dir(context: Context, id: String, saved: Boolean = true): File {
        require(isValidId(id))
        return File(if (saved) context.filesDir else context.cacheDir, "source-books/$id")
    }

    fun uri(id: String) = "docbox-source://book/$id".toUri()

    fun remove(context: Context, id: String) {
        dir(context, id).deleteRecursively()
        dir(context, id, false).deleteRecursively()
    }

    suspend fun prepare(context: Context, listing: Listing, save: Boolean): ShelfBook =
        withContext(Dispatchers.IO) {
            val hit = listing.hit
            val library = BookLibrary(context)
            if (hit.fileFormat.isNotBlank()) {
                val name = "${hit.title.take(55)}-${hit.id.take(10)}.${hit.fileFormat}"
                val temp =
                    File.createTempFile("acquisition-", ".${hit.fileFormat}", context.cacheDir)
                try {
                    val query =
                        Query(
                            hit.url,
                            agent = JSONObject(hit.source.config).str("agent"),
                            source = hit.source,
                        )
                    SourceNetwork.read(query, file = true) { _, stream, _ ->
                        temp.outputStream().use { stream.copyBounded(it, 256 * MB) }
                    }
                    currentCoroutineContext().ensureActive()
                    try {
                        BookOpener.open(context, Uri.fromFile(temp), name).close()
                    } catch (_: BookException) {
                        fail(Problem.NOT_BOOK)
                    }
                    return@withContext library.import(Uri.fromFile(temp), name)
                } finally {
                    temp.delete()
                }
            }
            val dir = dir(context, hit.id, save || dir(context, hit.id).resolve("index").isFile)
            val json =
                JSONObject()
                    .put("source", hit.source.id)
                    .put("name", hit.source.name)
                    .put("title", hit.title)
                    .put("author", hit.author)
                    .put("url", hit.url)
                    .put("cover", hit.cover)
                    .put("summary", hit.summary)
                    .put(
                        "chapters",
                        JSONArray().apply {
                            listing.chapters.forEach {
                                put(JSONObject().put("name", it.title).put("url", it.url))
                            }
                        },
                    )
            dir.resolve("index").publish { it.writeText(json.toString()) }
            val entry =
                ShelfBook(
                    "web-${hit.id}",
                    hit.id,
                    hit.title + ".web",
                    System.currentTimeMillis(),
                    sourceName = hit.source.name,
                )
            if (save) library.addOnline(entry) else entry
        }

    suspend fun open(context: Context, id: String): OnlineBook {
        val saved = dir(context, id)
        val cache = dir(context, id, false)
        val index = saved.resolve("index").takeIf { it.isFile } ?: cache.resolve("index")
        val json = JSONObject(index.readText())
        val sourceId = json.getString("source")
        val source =
            SourceStore.get(context).list(sourceId).firstOrNull()
                ?: Source(sourceId, json.str("name"), json.str("url"), "{}", enabled = false)
        val hit =
            Hit(
                source,
                json.getString("title"),
                json.getString("url"),
                json.str("author"),
                json.str("cover"),
                json.str("summary"),
            )
        val listing =
            Listing(
                hit,
                json.getJSONArray("chapters").objects().map {
                    Chapter(it.getString("name"), it.getString("url"))
                },
            )
        return OnlineBook(listing, saved, cache, SourceStore.get(context).engine)
    }
}

/**
 * Chapter lists are available offline. Only explicit downloads are pinned outside Android's cache.
 */
internal class OnlineBook(
    val listing: Listing,
    private val saved: File,
    private val cache: File,
    private val engine: SourceAdapter,
) : Book {
    private val hit = listing.hit
    private val source = hit.source
    private val pictures = ConcurrentHashMap<String, String>()
    override val metadata =
        BookMetadata(hit.title, hit.author, description = hit.summary, format = BookFormat.ONLINE)
    override val chapterCount
        get() = listing.chapters.size

    override val toc =
        listing.chapters.mapIndexed { index, chapter -> TocEntry(chapter.title, index) }
    override val readingDirection = "ltr"

    override fun close() = Unit

    override fun resolveHref(basePath: String, href: String) =
        href.takeIf { pictures.containsKey(it) }

    override fun chapterOfResource(key: String): Int? = null

    private suspend fun stored(key: String, pin: Boolean, create: suspend (File) -> Unit): File {
        val persistent = saved.resolve(key)
        if (persistent.isFile) return persistent
        val temporary = cache.resolve(key)
        if (!temporary.isFile) {
            if (!source.enabled) fail(Problem.DISABLED)
            create(temporary)
        }
        if (!pin) return temporary
        persistent.publish { temporary.copyTo(it, overwrite = true) }
        temporary.delete()
        return persistent
    }

    private suspend fun body(index: Int, pin: Boolean): Body {
        val chapter = listing.chapters[index]
        val file =
            stored("chapter-${hashKey(chapter.url)}", pin) { target ->
                val body = engine.chapter(source, chapter)
                target.publish {
                    it.writeText(
                        JSONObject()
                            .put("text", body.text)
                            .put("images", JSONArray(body.pictures))
                            .toString()
                    )
                }
            }
        val raw = JSONObject(file.readText())
        val images = raw.getJSONArray("images")
        return Body(raw.getString("text"), (0 until images.length()).map { images.getString(it) })
    }

    private suspend fun image(url: String, pin: Boolean): File =
        stored("image-${hashKey(url)}", pin) { file ->
            SourceNetwork.read(
                Query(url, agent = JSONObject(source.config).str("agent"), source = source)
            ) { _, input, _ ->
                file.publish { part ->
                    part.outputStream().use { input.copyBounded(it, 16 * MB) }
                    val head =
                        part.inputStream().use { stream -> ByteArray(16).also { stream.read(it) } }
                    if (
                        sniffMime(head) !in
                            listOf("image/jpeg", "image/png", "image/gif", "image/webp")
                    )
                        fail(Problem.FORMAT)
                }
            }
        }

    override suspend fun readChapter(index: Int): ChapterContent {
        val body = body(index, false)
        val html = buildString {
            body.text
                .lineSequence()
                .filter { it.isNotBlank() }
                .forEach { append("<p>${Entities.escape(it)}</p>") }
            body.pictures.forEachIndexed { n, url ->
                val key = "pic-${hashKey(url)}"
                pictures[key] = url
                append("<img loading=\"lazy\" src=\"$key\" alt=\"${n + 1}\"/>")
            }
        }
        return ChapterContent(html, "")
    }

    override suspend fun readResource(key: String): BookResource? {
        val url = pictures[key] ?: return null
        val bytes = image(url, false).readBytes()
        return BookResource(bytes, sniffMime(bytes) ?: return null)
    }

    override suspend fun cover(): ByteArray? {
        if (hit.cover.isNotBlank()) return image(hit.cover, false).readBytes()
        // Use an already downloaded first panel. Never fetch a chapter just to render a card.
        val first = listing.chapters.firstOrNull() ?: return null
        val index = saved.resolve("chapter-${hashKey(first.url)}")
        if (!index.isFile) return null
        val url = JSONObject(index.readText()).getJSONArray("images").optString(0)
        if (url.isBlank()) return null
        return saved.resolve("image-${hashKey(url)}").takeIf { it.isFile }?.readBytes()
    }

    suspend fun download(indices: IntRange, progress: suspend (Int) -> Unit) =
        withContext(Dispatchers.IO) {
            if (hit.cover.isNotBlank()) {
                try {
                    image(hit.cover, true)
                } catch (e: Exception) {
                    currentCoroutineContext().ensureActive()
                } // A missing cover must not block a book.
            }
            for (index in indices) {
                currentCoroutineContext().ensureActive()
                val chapter = body(index, true)
                for (url in chapter.pictures) {
                    currentCoroutineContext().ensureActive()
                    image(url, true)
                }
                progress(index - indices.first + 1)
            }
        }
}
