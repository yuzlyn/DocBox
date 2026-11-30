package com.yuzlyn.mdeditor.data.dictionary

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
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
        const val BUILTIN_VERSION = 6
        const val USER_PREFIX = "user-"

        /**
         * 匯入時允許落地的位元組上限。
         *
         * StarDict 的 `.dict` 動輒數十 MB，比純文字詞庫大一個量級，所以上限
         * 放到 512MB；它只是「不要讓一個誤選的影片檔把儲存空間吃光」的護欄，
         * 真正會吃記憶體的是解析後的條目數，那一層由 `MAX_ENTRIES` 管。
         */
        const val MAX_IMPORT_BYTES = 512L * 1024 * 1024

        val BUILTIN_ASSETS = listOf(
            // 六本全部是預先編好的詞庫包。早期有兩本是幾百條的示範資料
            // （英漢 520、法漢 198、英英 117、漢語 178），使用者「查十個字
            // 有九個查不到」不是誇張；現在最小的一本也有一萬條。
            DictionaryKind.EN_ZH to "dictionaries/en-zh.bin",
            DictionaryKind.EN_EN to "dictionaries/en-en.bin",
            DictionaryKind.FR_ZH to "dictionaries/fr-zh.bin",
            DictionaryKind.ZH_ZH to "dictionaries/zh-zh.bin",
            DictionaryKind.ZH_EN to "dictionaries/zh-en.bin",
            DictionaryKind.ZH_FR to "dictionaries/zh-fr.bin"
        )
    }

    private fun builtinId(kind: DictionaryKind): String = "builtin-${kind.id}"

    /**
     * 清掉舊版展開檔。
     *
     * 檔名帶 `BUILTIN_VERSION`，換版就換檔名；舊檔不會被任何程式碼引用，
     * 但會一直佔著 `filesDir`——六本展開後是 80 幾 MB，放著不清比不展開還糟。
     * 每次列詞庫時掃一次目錄，成本只是一次 listFiles。
     */
    private fun pruneBuiltinVersions() {
        val keep = BUILTIN_ASSETS.mapTo(HashSet()) { builtinFile(it.first).name }
        val stale = root.listFiles { file ->
            file.isFile && file.name.startsWith("builtin-") && file.name.endsWith(".bin") &&
                file.name !in keep
        } ?: return
        stale.forEach { runCatching { it.delete() } }
    }

    private fun builtinFile(kind: DictionaryKind): File =
        File(root, "builtin-${kind.id}-v$BUILTIN_VERSION.bin")

    private fun fileOf(info: DictionaryInfo): File =
        if (info.builtin) builtinFile(info.kind) else File(root, "${info.id}.bin")

    /**
     * 列出目前可用的辭書：六部內建在前，匯入的依匯入時間反序在後。
     *
     * 內建辭書**逐本**展開：六本詞庫包合計八十幾 MB，若為了列出清單就全部
     * 複製到 `filesDir`，使用者一打開這一頁就少掉等量儲存空間。還沒展開的
     * 那幾本直接從 assets 讀 header，展開延後到真的查那個語言時（[ensureBuiltin]）。
     */
    fun installed(): List<DictionaryInfo> {
        root.mkdirs()
        pruneBuiltinVersions()
        val result = ArrayList<DictionaryInfo>(DictionaryKind.entries.size + 4)
        DictionaryKind.entries.forEach { kind ->
            val file = builtinFile(kind)
            val info = if (file.isFile && file.length() > 0) {
                DictionaryPack.readInfo(file, builtinId(kind), true)
            } else {
                runCatching {
                    val asset = BUILTIN_ASSETS.firstOrNull { it.first == kind }?.second
                        ?: return@runCatching null
                    appContext.assets.open(asset).use { input ->
                        DictionaryPack.readInfo(input, builtinId(kind), true)
                    }
                }.getOrNull()
            }
            info?.let(result::add)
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
     *
     * 漢語辭書是簡體（新華字典），而這個 App 的介面是繁體：直接拿「燈」「電腦」
     * 去查一定落空。所以漢語查不到時會整串換成簡體再試一次——這是查詢層的
     * 一次性回退，不是把每個詞條都存兩份（28 萬條會翻倍，映射表只有 29KB）。
     */
    fun lookup(raw: String, kind: DictionaryKind): DictionaryLookup {
        val term = DictionaryQuery.primaryTerm(raw)
        val key = DictionaryQuery.normalize(term)
        if (key.isEmpty()) {
            return DictionaryLookup(term, kind, emptyList(), emptyList())
        }
        val direct = collect(key, kind)
        if (direct.hits.isNotEmpty() || kind != DictionaryKind.ZH_ZH) {
            return DictionaryLookup(term, kind, direct.hits, direct.suggestions)
        }
        val simplified = toSimplified(key)
        if (simplified == key) {
            return DictionaryLookup(term, kind, direct.hits, direct.suggestions)
        }
        val retry = collect(simplified, kind)
        return if (retry.hits.isNotEmpty()) {
            // 回報簡體那個寫法：使用者才知道實際命中哪一條。
            DictionaryLookup(simplified, kind, retry.hits, direct.suggestions)
        } else {
            DictionaryLookup(term, kind, direct.hits, direct.suggestions)
        }
    }

    /** 一次查詢的結果；[lookup] 需要它才能在繁簡回退時比較兩次。 */
    private class Collected(
        val hits: List<DictionaryHit>,
        val suggestions: List<String>
    )

    private fun collect(key: String, kind: DictionaryKind): Collected {
        val packs = installed()
            .filter { it.kind == kind }
            // 匯入的排前面：使用者特地放進來的辭書，通常比內建的精簡版更符合期待。
            .sortedBy { it.builtin }
        val hits = ArrayList<DictionaryHit>()
        val suggestions = LinkedHashSet<String>()
        packs.forEach { info ->
            // 內建辭書是「用到才展開」：這一步之前，`fileOf(info)` 可能還不存在。
            if (info.builtin) ensureBuiltin(info.kind)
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
        return Collected(hits, suggestions.take(8))
    }

    /**
     * 繁 → 简。表是從 CC-CEDICT 的簡繁對照統計出來的（3,680 組，29KB）。
     *
     * 用 `@Volatile`＋雙重檢查而不是每次重讀：查詞是「按一下就要有」的動作，
     * 但 `DictionaryStore` 是每次開面板就 new 一個，所以快取掛在物件上就夠。
     */
    @Volatile
    private var tradSimp: Map<Char, Char>? = null

    private fun toSimplified(text: String): String {
        val map = tradSimp ?: loadTradSimp()
        if (map.isEmpty()) return text
        val out = StringBuilder(text.length)
        var changed = false
        text.forEach { char ->
            val simplified = map[char]
            if (simplified != null) {
                out.append(simplified)
                changed = true
            } else {
                out.append(char)
            }
        }
        return if (changed) out.toString() else text
    }

    private fun loadTradSimp(): Map<Char, Char> {
        val existing = tradSimp
        if (existing != null) return existing
        val map = HashMap<Char, Char>(4096)
        runCatching {
            appContext.assets.open("dictionaries/trad-simp.tsv")
                .bufferedReader(StandardCharsets.UTF_8)
                .useLines { lines ->
                    lines.forEach { line ->
                        val tab = line.indexOf('\t')
                        if (tab == 1 && line.length >= 3) map[line[0]] = line[tab + 1]
                    }
                }
        }
        tradSimp = map
        return map
    }

    /**
     * 匯入一本辭書（或一組 StarDict 檔案）。
     *
     * [uris] 可以是一個檔案，也可以是使用者一次多選的三件套
     * （`.ifo` + `.idx` + `.dict`／`.dict.dz`），或一個把三件套打包起來的 zip。
     * 為什麼要接受多選：StarDict 的索引與資料是分開的兩個檔案，缺一個就查不了；
     * 逼使用者先自己壓成 zip 再匯入，是把工具的麻煩轉嫁給人。
     *
     * 檔案內容若宣告了 `kind`，以檔案為準——使用者選的只是「檔案沒說時」的預設。
     */
    fun import(uris: List<Uri>, declaredKind: DictionaryKind): DictionaryInfo {
        if (uris.isEmpty()) throw DictionaryException(DictionaryError.EMPTY)
        root.mkdirs()
        // SAF 的 Uri 只能循序讀一次；StarDict 的索引與資料又要來回跳著讀，
        // 所以先全部落到快取目錄，解析完再整個刪掉。
        val work = File(appContext.cacheDir, "dict-import-${System.nanoTime()}")
        try {
            work.mkdirs()
            val names = ArrayList<String>(uris.size)
            val files = ArrayList<File>(uris.size)
            uris.forEachIndexed { index, uri ->
                val name = queryName(uri) ?: uri.lastPathSegment ?: "file-$index"
                names += name
                files += materialize(uri, work, index, name)
            }
            val detail = names.joinToString(", ") { it.take(60) }

            val unpacked = File(work, "zip")
            val candidates = if (files.size == 1 && DictionaryArchive.isArchive(files[0])) {
                DictionaryArchive.expand(files[0], unpacked, detail)
            } else {
                files
            }

            val ifo = candidates.firstOrNull { it.name.endsWith(".ifo", true) }
            if (ifo != null) {
                return importStarDict(ifo, candidates, declaredKind, work, detail)
            }
            if (candidates.size != 1) {
                throw DictionaryException(DictionaryError.UNSUPPORTED, detail)
            }
            return importText(candidates[0], names.first(), declaredKind, detail)
        } finally {
            work.deleteRecursively()
        }
    }

    /**
     * StarDict 三件套。
     *
     * 三個檔案必須同名：`.ifo` 只描述「我叫什麼、索引幾個位元組」，
     * 真正的詞條在 `.idx` 與 `.dict` 裡，靠同名把它們配起來。
     */
    private fun importStarDict(
        ifo: File,
        candidates: List<File>,
        declaredKind: DictionaryKind,
        work: File,
        detail: String
    ): DictionaryInfo {
        val base = ifo.name.removeSuffix(".ifo").removeSuffix(".IFO")
        fun sibling(vararg suffixes: String): File? = candidates.firstOrNull { file ->
            suffixes.any { suffix -> file.name.equals(base + suffix, ignoreCase = true) }
        }
        val idx = sibling(".idx", ".idx.gz")
            ?: throw DictionaryException(DictionaryError.MISSING_FILES, "$detail .idx")
        val dict = sibling(".dict", ".dict.dz")
            ?: throw DictionaryException(DictionaryError.MISSING_FILES, "$detail .dict")
        val parsed = StarDictReader.parse(ifo, idx, dict, work)
        if (parsed.entries.isEmpty()) {
            throw DictionaryException(DictionaryError.NO_ENTRIES, detail)
        }
        return writePack(
            kind = declaredKind,
            name = parsed.name ?: base.takeIf { it.isNotBlank() },
            entries = parsed.entries,
            detail = detail
        )
    }

    /** 單一文字檔：JSON／TSV／CSV／CEDICT／ECDICT 都走這條。 */
    private fun importText(
        file: File,
        fileName: String,
        declaredKind: DictionaryKind,
        detail: String
    ): DictionaryInfo {
        val text = try {
            file.inputStream().use { stream ->
                InputStreamReader(stream, StandardCharsets.UTF_8).use { reader -> readCapped(reader) }
            }
        } catch (failure: DictionaryException) {
            throw failure
        } catch (failure: Exception) {
            throw DictionaryException(DictionaryError.UNREADABLE, detail)
        }

        val parsed = DictionaryParser.parse(text, detail)
        if (parsed.entries.isEmpty()) {
            throw DictionaryException(DictionaryError.NO_ENTRIES, detail)
        }
        val kind = parsed.kind ?: declaredKind
        val name = parsed.name
            ?: fileName.substringBeforeLast('.')?.trim()?.takeIf { it.isNotEmpty() }
            ?: kind.id
        return writePack(kind, name, parsed.entries, detail)
    }

    /** 把解析好的詞條寫成詞庫包；失敗一律回 STORE_FAILED，暫存檔不留在目錄裡。 */
    private fun writePack(
        kind: DictionaryKind,
        name: String?,
        entries: List<DictionaryEntry>,
        detail: String
    ): DictionaryInfo {
        val id = USER_PREFIX + System.currentTimeMillis().toString(36) + "-" +
            Random.nextInt(0x10000).toString(16)
        val temp = File(root, "$id.tmp")
        try {
            DictionaryPack.write(temp, kind, name, entries)
            val dest = File(root, "$id.bin")
            if (!temp.renameTo(dest)) {
                temp.copyTo(dest, overwrite = true)
                temp.delete()
            }
            return DictionaryPack.readInfo(dest, id, false)
                ?: throw DictionaryException(DictionaryError.STORE_FAILED, detail)
        } catch (failure: DictionaryException) {
            temp.delete()
            throw failure
        } catch (failure: Exception) {
            temp.delete()
            throw DictionaryException(DictionaryError.STORE_FAILED, detail)
        }
    }

    /** 問 SAF 拿檔名；問不到就回 null，讓呼叫端改用量值或路徑。 */
    private fun queryName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
        }
    }.getOrNull()

    /**
     * 把 SAF 的內容複製成暫存檔，並**保留原始檔名**。
     *
     * 檔名不能動：StarDict 靠 `.ifo`／`.idx`／`.dict` 同名把三個檔案配成一組，
     * 一旦加上序號前綴就配不起來。同名衝突改由「一個檔案一個子目錄」解決。
     */
    private fun materialize(uri: Uri, dir: File, index: Int, name: String): File {
        val safe = name.replace(Regex("[^\\p{L}\\p{N}._-]"), "_").takeLast(80)
        val target = File(dir, "$index/$safe")
        target.parentFile?.mkdirs()
        try {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var written = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        written += read
                        if (written > MAX_IMPORT_BYTES) {
                            throw DictionaryException(DictionaryError.TOO_LARGE, name)
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: throw DictionaryException(DictionaryError.UNREADABLE, name)
        } catch (failure: DictionaryException) {
            throw failure
        } catch (failure: Exception) {
            throw DictionaryException(DictionaryError.UNREADABLE, name)
        }
        if (target.length() == 0L) throw DictionaryException(DictionaryError.EMPTY, name)
        return target
    }

    /** 刪除一本匯入的辭書；內建辭書不給刪（它只是 assets 的展開副本）。 */
    fun delete(info: DictionaryInfo): Boolean {
        if (info.builtin) return false
        return runCatching { fileOf(info).delete() }.getOrDefault(false)
    }

    /**
     * 展開一本內建辭書。
     *
     * 只做一次：檔案已存在（且非空）就直接返回。壞掉時整塊 `runCatching`——
     * 一本辭書解不開不該讓整個查詞面板跟著空白。
     */
    private fun ensureBuiltin(kind: DictionaryKind) {
        root.mkdirs()
        val asset = BUILTIN_ASSETS.firstOrNull { it.first == kind }?.second ?: return
        val dest = builtinFile(kind)
        if (dest.isFile && dest.length() > 0) return
        runCatching {
            // 暫存檔名帶奈秒：詞庫頁與查詞面板可能同時第一次開啟，
            // 共用同一個 .tmp 會一邊寫、一邊被另一邊改名，留下半本辭書。
            val temp = File(root, builtinId(kind) + "-" + System.nanoTime() + ".tmp")
            try {
                if (asset.endsWith(".bin")) {
                    // 預先編好的詞庫包：內容就是 DictionaryPack 的二進位格式，直接複製。
                    // 不要用 `.gz` 當副檔名——AAPT 會自動解壓並改名，App 反而找不到。
                    appContext.assets.open(asset).use { input ->
                        temp.outputStream().use { out -> input.copyTo(out) }
                    }
                } else {
                    val text = appContext.assets.open(asset)
                        .bufferedReader(StandardCharsets.UTF_8)
                        .use { reader -> readCapped(reader) }
                    val parsed = DictionaryParser.parse(text, asset)
                    DictionaryPack.write(temp, kind, null, parsed.entries)
                }
                if (!temp.renameTo(dest)) {
                    temp.copyTo(dest, overwrite = true)
                }
            } finally {
                temp.delete()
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
