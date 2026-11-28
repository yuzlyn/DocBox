package com.yuzlyn.mdeditor.data.dictionary

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.InputStreamReader
import java.io.Reader
import java.nio.charset.StandardCharsets
import kotlin.random.Random

/**
 * 詞庫的檔案層：內建辭書的第一次展開、匯入、列出、刪除與查詢。
 *
 * 全部唯讀或寫在 `filesDir/dictionaries` 底下，不碰外部儲存、也不連網：
 * 匯入的辭書與筆記一樣留在這台裝置。這個類別會做 IO，呼叫端必須在
 * `Dispatchers.IO` 上用（見 `DictionarySettingsScreen` 與查詞面板）。
 */
class DictionaryStore(context: Context) {

    private val appContext = context.applicationContext
    private val root = File(appContext.filesDir, "dictionaries")

    /**
     * 內建辭書的版本號。
     *
     * 檔案是「第一次開啟時從 assets 展開」的；改了 assets 內容卻沒改版本，
     * 已經開過 App 的人會繼續用舊的那一份，看起來就是「更新沒生效」。
     * 內容有變就 +1，檔名跟著換，舊檔自然被忽略。
     */
    private companion object {
        const val BUILTIN_VERSION = 2
        const val USER_PREFIX = "user-"
        val BUILTIN_ASSETS = listOf(
            DictionaryKind.EN_ZH to "dictionaries/en-zh.tsv",
            DictionaryKind.EN_EN to "dictionaries/en-en.tsv",
            DictionaryKind.FR_ZH to "dictionaries/fr-zh.tsv",
            DictionaryKind.ZH_ZH to "dictionaries/zh-zh.tsv"
        )
    }

    private fun builtinId(kind: DictionaryKind): String = "builtin-${kind.id}"

    private fun builtinFile(kind: DictionaryKind): File =
        File(root, "builtin-${kind.id}-v$BUILTIN_VERSION.bin")

    private fun fileOf(info: DictionaryInfo): File =
        if (info.builtin) builtinFile(info.kind) else File(root, "${info.id}.bin")

    /**
     * 列出目前可用的辭書：四部內建在前，匯入的依匯入時間反序在後。
     *
     * 內建辭書第一次使用時才展開成二進位檔：安裝 APK 時不必先解四份文字，
     * 而不看書的人也不會為它付出任何空間。
     */
    fun installed(): List<DictionaryInfo> {
        ensureBuiltins()
        val result = ArrayList<DictionaryInfo>(DictionaryKind.entries.size + 4)
        DictionaryKind.entries.forEach { kind ->
            DictionaryPack.readInfo(builtinFile(kind), builtinId(kind), true)?.let(result::add)
        }
        val users = root.listFiles { file ->
            file.isFile && file.name.startsWith(USER_PREFIX) && file.name.endsWith(".bin")
        } ?: emptyArray()
        users.sortedByDescending { it.lastModified() }.forEach { file ->
            val id = file.name.removeSuffix(".bin")
            DictionaryPack.readInfo(file, id, false)?.let(result::add)
        }
        return result
    }

    /**
     * 查一個詞。
     *
     * 同一類底下的每一本都會查（使用者自己匯入的優先），全部命中一起回傳；
     * 都沒有命中時才收集以這個字開頭的候選詞。
     */
    fun lookup(raw: String, kind: DictionaryKind): DictionaryLookup {
        val term = DictionaryQuery.primaryTerm(raw)
        val key = DictionaryQuery.normalize(term)
        if (key.isEmpty()) {
            return DictionaryLookup(term, kind, emptyList(), emptyList())
        }
        val packs = installed()
            .filter { it.kind == kind }
            // 匯入的排前面：使用者特地放進來的辭書，通常比內建的精簡版更符合期待。
            .sortedBy { it.builtin }
        val hits = ArrayList<DictionaryHit>()
        val suggestions = LinkedHashSet<String>()
        packs.forEach { info ->
            val found = runCatching {
                DictionaryPack.open(fileOf(info), info).use { index ->
                    val matched = index.lookup(key, 4)
                    if (matched.isEmpty()) {
                        // 漢字長句沒有空白可斷詞，建議改用前幾個字去掃；
                        // 英文照原字查，才不會把 appl 這種半個詞當成候選。
                        val prefix = if (key.any { it.code in 0x3400..0x9FFF }) key.take(4) else key
                        index.suggest(prefix, 4).forEach { suggestions += it }
                    }
                    matched
                }
            }.getOrElse { emptyList() }
            if (found.isNotEmpty()) hits += DictionaryHit(info, found)
        }
        return DictionaryLookup(term, kind, hits, suggestions.take(8))
    }

    /**
     * 匯入一本辭書。
     *
     * [displayName] 由呼叫端從 SAF 問來（`OpenableColumns.DISPLAY_NAME`）：
     * 檔案裡沒寫書名時就拿它當名字，總比顯示一串亂碼 id 好。
     * 檔案裡若宣告了 `kind`，以檔案為準——使用者選的只是「檔案沒說時」的預設。
     */
    fun import(
        uri: Uri,
        displayName: String?,
        declaredKind: DictionaryKind
    ): DictionaryInfo {
        root.mkdirs()
        val detail = displayName ?: uri.lastPathSegment
        val text = try {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                InputStreamReader(stream, StandardCharsets.UTF_8).use { reader -> readCapped(reader) }
            } ?: throw DictionaryException(DictionaryError.UNREADABLE, detail)
        } catch (failure: DictionaryException) {
            throw failure
        } catch (failure: Exception) {
            throw DictionaryException(DictionaryError.UNREADABLE, detail)
        }

        val parsed = DictionaryParser.parse(text, detail)
        val kind = parsed.kind ?: declaredKind
        if (parsed.entries.isEmpty()) {
            throw DictionaryException(DictionaryError.NO_ENTRIES, detail)
        }
        val name = parsed.name
            ?: displayName?.substringBeforeLast('.')?.trim()?.takeIf { it.isNotEmpty() }
            ?: kind.id

        val id = USER_PREFIX + System.currentTimeMillis().toString(36) + "-" +
            Random.nextInt(0x10000).toString(16)
        val temp = File(root, "$id.tmp")
        try {
            DictionaryPack.write(temp, kind, name, parsed.entries)
            val dest = File(root, "$id.bin")
            if (!temp.renameTo(dest)) {
                temp.copyTo(dest, overwrite = true)
                temp.delete()
            }
            return DictionaryPack.readInfo(dest, id, false)
                ?: throw DictionaryException(DictionaryError.STORE_FAILED, id)
        } catch (failure: DictionaryException) {
            temp.delete()
            throw failure
        } catch (failure: Exception) {
            temp.delete()
            throw DictionaryException(DictionaryError.STORE_FAILED, id)
        }
    }

    /** 刪除一本匯入的辭書；內建辭書不給刪（它只是 assets 的展開副本）。 */
    fun delete(info: DictionaryInfo): Boolean {
        if (info.builtin) return false
        return runCatching { fileOf(info).delete() }.getOrDefault(false)
    }

    private fun ensureBuiltins() {
        root.mkdirs()
        BUILTIN_ASSETS.forEach { (kind, asset) ->
            val dest = builtinFile(kind)
            if (dest.isFile && dest.length() > 0) return@forEach
            // 內建辭書壞掉不該讓整個詞庫頁空白：跳過它，其他三本照常可用。
            runCatching {
                val text = appContext.assets.open(asset)
                    .bufferedReader(StandardCharsets.UTF_8)
                    .use { reader -> readCapped(reader) }
                val parsed = DictionaryParser.parse(text, asset)
                // 暫存檔名帶奈秒：詞庫頁與查詞面板可能同時第一次開啟，
                // 共用同一個 .tmp 會一邊寫、一邊被另一邊改名，留下半本辭書。
                val temp = File(root, builtinId(kind) + "-" + System.nanoTime() + ".tmp")
                try {
                    DictionaryPack.write(temp, kind, null, parsed.entries)
                    if (!temp.renameTo(dest)) {
                        temp.copyTo(dest, overwrite = true)
                    }
                } finally {
                    temp.delete()
                }
            }
        }
    }

    /** 有上限的讀取：先擋在字元數，再交給解析器；避免一個 500MB 的檔把記憶體吃光。 */
    private fun readCapped(reader: Reader): String {
        val builder = StringBuilder()
        val buffer = CharArray(16 * 1024)
        while (true) {
            val read = reader.read(buffer)
            if (read < 0) break
            builder.append(buffer, 0, read)
            if (builder.length > DictionaryParser.MAX_CHARS) {
                throw DictionaryException(DictionaryError.TOO_LARGE)
            }
        }
        return builder.toString()
    }
}
