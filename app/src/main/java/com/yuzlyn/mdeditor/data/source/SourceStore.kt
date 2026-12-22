package com.yuzlyn.mdeditor.data.source

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import androidx.core.database.sqlite.transaction
import com.yuzlyn.mdeditor.data.ChineseVariants
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONException

internal data class SearchOutcome(
    val source: Source,
    val books: List<Hit>,
    val failure: SourceError? = null,
)

internal fun Exception.asSourceError(): SourceError =
    when (this) {
        is CancellationException -> throw this
        is SourceError -> this
        is JSONException -> SourceError(Problem.FORMAT)
        is java.net.UnknownHostException -> SourceError(Problem.DNS)
        is javax.net.ssl.SSLException -> SourceError(Problem.TLS)
        is java.io.InterruptedIOException -> SourceError(Problem.TIMEOUT)
        is IOException -> SourceError(Problem.NETWORK)
        else -> SourceError(Problem.RULE)
    }

internal fun SourceAdapter.searchAll(sources: List<Source>, keyword: String, page: Int = 1) =
    channelFlow {
        val permits = Semaphore(4)
        for (source in sources.filter { it.enabled }) launch(Dispatchers.IO) {
            permits.withPermit {
                currentCoroutineContext().ensureActive()
                val result =
                    try {
                        SearchOutcome(source, search(source, keyword, page))
                    } catch (e: Exception) {
                        SearchOutcome(source, emptyList(), e.asSourceError())
                    }
                send(result)
            }
        }
    }

/** Kept separate from the notes database. Each validated batch is saved in one transaction. */
internal class SourceStore private constructor(private val app: Context) :
    SQLiteOpenHelper(app, "book-sources.db", null, 2) {
    val engine =
        RuleSource(SourceNetwork, SourceScripts(app), ChineseVariants(app.assets)::simplify)

    override fun onCreate(db: SQLiteDatabase) =
        db.execSQL(
            """
        CREATE TABLE sources(id TEXT PRIMARY KEY, name TEXT, base TEXT, config TEXT, subscription TEXT, enabled INTEGER,
            priority INTEGER NOT NULL DEFAULT 0)
    """
        )

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2)
            db.execSQL("ALTER TABLE sources ADD COLUMN priority INTEGER NOT NULL DEFAULT 0")
    }

    // Priority is a local preference. Editing it must not replace rules or end a login.
    suspend fun togglePriority(source: Source): Boolean =
        withContext(Dispatchers.IO) {
            writableDatabase.transaction {
                if (
                    !source.priority &&
                        android.database.DatabaseUtils.queryNumEntries(
                            this,
                            "sources",
                            "priority=1",
                        ) >= 32
                )
                    return@transaction false
                update(
                    "sources",
                    ContentValues().apply { put("priority", !source.priority) },
                    "id=?",
                    arrayOf(source.id),
                ) == 1
            }
        }

    suspend fun preview(address: String): ImportBatch {
        val input = address.trim()
        if (input.startsWith('{') || input.startsWith('['))
            return withContext(Dispatchers.IO) { SourceImport.read(input.reader()) }
        val url = resolve("", input)
        return SourceNetwork.read(Query(url)) { _, stream, _ ->
            SourceImport.read(stream.reader(), url)
        }
    }

    suspend fun preview(uri: Uri) =
        withContext(Dispatchers.IO) {
            app.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                SourceImport.read(it)
            } ?: fail(Problem.STORAGE)
        }

    // Older URL imports may predate defaultOrigin. Only consult their own subscription
    // when the user opens sign-in, without replacing other rules or a saved address.
    suspend fun loginSite(source: Source): Source {
        if (!source.needsOrigin) return source
        val origin =
            source.defaultOrigin
                ?: if (source.subscription.isNotBlank()) {
                    try {
                        preview(source.subscription)
                            .entries
                            .singleOrNull { it.id == source.id }
                            ?.defaultOrigin
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                } else null
        return origin?.let(source::withOrigin) ?: source
    }

    suspend fun list(id: String? = null) =
        withContext(Dispatchers.IO) {
            readableDatabase
                .query(
                    "sources",
                    arrayOf("id", "name", "base", "config", "subscription", "enabled", "priority"),
                    id?.let { "id=?" },
                    id?.let { arrayOf(it) },
                    null,
                    null,
                    "enabled DESC, priority DESC, rowid",
                )
                .use { c ->
                    buildList {
                        while (c.moveToNext()) add(
                            Source(
                                c.getString(0),
                                c.getString(1),
                                c.getString(2),
                                c.getString(3),
                                c.getString(4),
                                c.getInt(5) == 1,
                                c.getInt(6) == 1,
                            )
                        )
                    }
                }
        }

    suspend fun save(entries: List<Source>) =
        withContext(Dispatchers.IO) {
            writableDatabase.transaction {
                for (source in entries) {
                    SourceNetwork.signOut(source)
                    val data =
                        ContentValues().apply {
                            put("id", source.id)
                            put("name", source.name)
                            // Keep the locally confirmed address when updating a template.
                            if (!source.needsOrigin) put("base", source.base)
                            put("config", source.config)
                            put("subscription", source.subscription)
                        }
                    // A subscription refresh must never silently re-enable a disabled endpoint.
                    if (update("sources", data, "id=?", arrayOf(source.id)) == 0) {
                        data.put("base", source.base)
                        data.put("enabled", source.enabled)
                        insertOrThrow("sources", null, data)
                    }
                }
            }
        }

    suspend fun toggle(source: Source) =
        withContext(Dispatchers.IO) {
            SourceNetwork.signOut(source)
            writableDatabase.update(
                "sources",
                ContentValues().apply { put("enabled", !source.enabled) },
                "id=?",
                arrayOf(source.id),
            )
        }

    suspend fun delete(source: Source) =
        withContext(Dispatchers.IO) {
            SourceNetwork.signOut(source)
            writableDatabase.delete("sources", "id=?", arrayOf(source.id))
        }

    companion object {
        // SQLiteOpenHelper only owns the process-wide application context supplied by get().
        @android.annotation.SuppressLint("StaticFieldLeak")
        private var instance: SourceStore? = null

        @Synchronized
        fun get(context: Context) =
            instance ?: SourceStore(context.applicationContext).also { instance = it }
    }
}
