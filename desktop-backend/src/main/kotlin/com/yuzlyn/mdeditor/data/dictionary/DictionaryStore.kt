package com.yuzlyn.mdeditor.data.dictionary

import com.yuzlyn.docbox.desktop.config.AppConfig
import com.yuzlyn.docbox.desktop.db.DictionaryPackRepository
import java.io.InputStreamReader
import java.io.Reader
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.random.Random

/**
 * 词库的文件层：内建辞书的展开、导入、列出、删除与查询。
 *
 * 与手机版的差别只在“从哪里读”：`assets` 换成磁盘上的 `dictionaries/` 目录， `content://` 换成本机路径。查询语义（同类多本合查、繁简回退、前缀建议）
 * 完全保留，因为这些规则由 [DictionaryPack] / [DictionaryQuery] 决定。
 */
class DictionaryStore(
    private val config: AppConfig,
    private val repository: DictionaryPackRepository,
) {

    private val root: Path
        get() = config.dictionariesDir

    private fun builtinId(kind: DictionaryKind): String = "builtin-${kind.id}"

    private fun builtinFile(kind: DictionaryKind): Path =
        root.resolve("builtin-${kind.id}-v$BUILTIN_VERSION.bin")

    private fun fileOf(info: DictionaryInfo): Path =
        if (info.builtin) builtinFile(info.kind) else root.resolve("${info.id}.bin")

    /**
     * 把随应用散布的六本词库包（手机版的 `assets/dictionaries`）复制进来。
     *
     * 桌面版不把 80 多 MB 的词库编进 JAR；发布时放在 `bundled-dictionaries/`， 首次启动或用户手动触发时复制一次。缺哪本跳过哪本，不影响其他功能。
     */
    fun installBundled(sourceDir: Path): Int {
        if (!Files.isDirectory(sourceDir)) return 0
        Files.createDirectories(root)
        var installed = 0
        BUILTIN_FILES.forEach { (kind, fileName) ->
            val source = sourceDir.resolve(fileName)
            if (!source.isRegularFile()) return@forEach
            val dest = builtinFile(kind)
            if (dest.isRegularFile() && Files.size(dest) > 0) return@forEach
            runCatching {
                val temp = root.resolve("${builtinId(kind)}-${System.nanoTime()}.tmp")
                Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING)
                moveReplacing(temp, dest)
                installed++
            }
        }
        val tradSimp = sourceDir.resolve("trad-simp.tsv")
        if (tradSimp.isRegularFile()) {
            runCatching {
                Files.copy(
                    tradSimp,
                    root.resolve("trad-simp.tsv"),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        }
        return installed
    }

    /**
     * 列出目前可用的辞书：六部内建在前，导入的依导入时间反序在后。
     *
     * 内建辞书必须先由 [installBundled] 展开；还没展开的直接略过， 查那个语言时自然就没有结果，而不是让整个面板失败。
     */
    fun installed(): List<DictionaryInfo> {
        Files.createDirectories(root)
        pruneBuiltinVersions()
        val result = ArrayList<DictionaryInfo>(DictionaryKind.entries.size + 4)
        DictionaryKind.entries.forEach { kind ->
            val file = builtinFile(kind)
            if (file.isRegularFile() && Files.size(file) > 0) {
                DictionaryPack.readInfo(file.toFile(), builtinId(kind), true)?.let(result::add)
            }
        }
        val users =
            Files.list(root).use { stream ->
                stream
                    .filter {
                        it.isRegularFile() &&
                            it.name.startsWith(USER_PREFIX) &&
                            it.name.endsWith(".bin")
                    }
                    .toList()
            }
        users
            .sortedByDescending {
                runCatching { Files.getLastModifiedTime(it).toMillis() }.getOrDefault(0L)
            }
            .forEach { file ->
                val id = file.name.removeSuffix(".bin")
                DictionaryPack.readInfo(file.toFile(), id, false)?.let(result::add)
            }
        repository.sync(result)
        return result
    }

    /**
     * 查一个词。
     *
     * 同一类底下的每一本都会查（用户自己导入的优先），全部命中一起回传； 都没有命中时才收集以这个字开头的候选词。
     *
     * 汉语辞书是简体，而界面是繁体：汉语查不到时会整串换成简体再试一次。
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
            DictionaryLookup(simplified, kind, retry.hits, direct.suggestions)
        } else {
            DictionaryLookup(term, kind, direct.hits, direct.suggestions)
        }
    }

    private class Collected(val hits: List<DictionaryHit>, val suggestions: List<String>)

    private fun collect(key: String, kind: DictionaryKind): Collected {
        val packs =
            installed()
                .filter { it.kind == kind }
                // 导入的排前面：用户特地放进来的辞书通常比内建精简版更符合期待。
                .sortedBy { it.builtin }
        val hits = ArrayList<DictionaryHit>()
        val suggestions = LinkedHashSet<String>()
        packs.forEach { info ->
            val found =
                runCatching {
                        DictionaryPack.open(fileOf(info).toFile(), info).use { index ->
                            val matched = index.lookup(key, 4)
                            if (matched.isEmpty()) {
                                val prefix =
                                    if (key.any { it.code in 0x3400..0x9FFF }) key.take(4) else key
                                index.suggest(prefix, 4).forEach { suggestions += it }
                            }
                            matched
                        }
                    }
                    .getOrElse { emptyList() }
            if (found.isNotEmpty()) hits += DictionaryHit(info, found)
        }
        return Collected(hits, suggestions.take(8))
    }

    @Volatile private var tradSimp: Map<Char, Char>? = null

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
        val file = root.resolve("trad-simp.tsv")
        runCatching {
            if (file.isRegularFile()) {
                Files.newBufferedReader(file, StandardCharsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        val tab = line.indexOf('\t')
                        if (tab == 1 && line.length >= 3) map[line[0]] = line[tab + 1]
                    }
                }
            }
        }
        tradSimp = map
        return map
    }

    /**
     * 导入一本辞书（或一组 StarDict 文件）。
     *
     * [paths] 可以是一个文件、用户一次多选的三件套，或把它们打包起来的压缩档。 文件内容若宣告了 `kind`，以文件为准。
     */
    fun import(paths: List<Path>, declaredKind: DictionaryKind): DictionaryInfo {
        if (paths.isEmpty()) throw DictionaryException(DictionaryError.EMPTY)
        Files.createDirectories(root)
        val work = config.tempDir.resolve("dict-import-${System.nanoTime()}")
        try {
            Files.createDirectories(work)
            val names = ArrayList<String>(paths.size)
            val files = ArrayList<Path>(paths.size)
            paths.forEachIndexed { index, path ->
                require(Files.isRegularFile(path)) { "檔案不存在：$path" }
                val name = path.name
                names.add(name)
                files.add(materialize(path, work, index))
            }
            val detail = names.joinToString(", ") { it.take(60) }

            val unpacked = work.resolve("zip")
            val candidates: List<Path> =
                if (files.size == 1 && DictionaryArchive.isArchive(files[0].toFile())) {
                    DictionaryArchive.expand(files[0].toFile(), unpacked.toFile(), detail).map {
                        it.toPath()
                    }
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
            runCatching { work.toFile().deleteRecursively() }
        }
    }

    private fun importStarDict(
        ifo: Path,
        candidates: List<Path>,
        declaredKind: DictionaryKind,
        work: Path,
        detail: String,
    ): DictionaryInfo {
        val base = ifo.name.removeSuffix(".ifo").removeSuffix(".IFO")
        fun sibling(vararg suffixes: String): Path? =
            candidates.firstOrNull { file ->
                suffixes.any { suffix -> file.name.equals(base + suffix, ignoreCase = true) }
            }
        val idx =
            sibling(".idx", ".idx.gz")
                ?: throw DictionaryException(DictionaryError.MISSING_FILES, "$detail .idx")
        val dict =
            sibling(".dict", ".dict.dz")
                ?: throw DictionaryException(DictionaryError.MISSING_FILES, "$detail .dict")
        val parsed = StarDictReader.parse(ifo.toFile(), idx.toFile(), dict.toFile(), work.toFile())
        if (parsed.entries.isEmpty()) {
            throw DictionaryException(DictionaryError.NO_ENTRIES, detail)
        }
        return writePack(
            kind = declaredKind,
            name = parsed.name ?: base.takeIf { it.isNotBlank() },
            entries = parsed.entries,
            detail = detail,
        )
    }

    private fun importText(
        file: Path,
        fileName: String,
        declaredKind: DictionaryKind,
        detail: String,
    ): DictionaryInfo {
        val text =
            try {
                Files.newInputStream(file).use { stream ->
                    InputStreamReader(stream, StandardCharsets.UTF_8).use(::readCapped)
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
        val name =
            parsed.name
                ?: fileName.substringBeforeLast('.')?.trim()?.takeIf { it.isNotEmpty() }
                ?: kind.id
        return writePack(kind, name, parsed.entries, detail)
    }

    private fun writePack(
        kind: DictionaryKind,
        name: String?,
        entries: List<DictionaryEntry>,
        detail: String,
    ): DictionaryInfo {
        val id =
            USER_PREFIX +
                System.currentTimeMillis().toString(36) +
                "-" +
                Random.nextInt(0x10000).toString(16)
        val temp = root.resolve("$id.tmp")
        try {
            DictionaryPack.write(temp.toFile(), kind, name, entries)
            val dest = root.resolve("$id.bin")
            moveReplacing(temp, dest)
            return DictionaryPack.readInfo(dest.toFile(), id, false)
                ?: throw DictionaryException(DictionaryError.STORE_FAILED, detail)
        } catch (failure: DictionaryException) {
            runCatching { Files.deleteIfExists(temp) }
            throw failure
        } catch (failure: Exception) {
            runCatching { Files.deleteIfExists(temp) }
            throw DictionaryException(DictionaryError.STORE_FAILED, detail)
        }
    }

    /** 复制到暂存目录，保留原始档名；同名冲突用“一个文件一个子目录”解决。 */
    private fun materialize(path: Path, dir: Path, index: Int): Path {
        val safe = path.name.replace(Regex("[^\\p{L}\\p{N}._-]"), "_").takeLast(80)
        val target = dir.resolve("$index").resolve(safe)
        Files.createDirectories(target.parent)
        try {
            Files.newInputStream(path).use { input ->
                Files.newOutputStream(target).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var written = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        written += read
                        if (written > MAX_IMPORT_BYTES) {
                            throw DictionaryException(DictionaryError.TOO_LARGE, path.name)
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
        } catch (failure: DictionaryException) {
            throw failure
        } catch (failure: Exception) {
            throw DictionaryException(DictionaryError.UNREADABLE, path.name)
        }
        if (Files.size(target) == 0L) throw DictionaryException(DictionaryError.EMPTY, path.name)
        return target
    }

    /** 删除一本导入的辞书；内建辞书不给删（它只是散布档的副本）。 */
    fun delete(info: DictionaryInfo): Boolean {
        if (info.builtin) return false
        val deleted = runCatching { Files.deleteIfExists(fileOf(info)) }.getOrDefault(false)
        if (deleted) repository.delete(info.id)
        return deleted
    }

    private fun pruneBuiltinVersions() {
        val keep = BUILTIN_KINDS.mapTo(HashSet()) { builtinFile(it).name }
        val stale =
            Files.list(root).use { stream ->
                stream
                    .filter {
                        it.isRegularFile() &&
                            it.name.startsWith("builtin-") &&
                            it.name.endsWith(".bin") &&
                            it.name !in keep
                    }
                    .toList()
            }
        stale.forEach { runCatching { Files.delete(it) } }
    }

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

    private fun moveReplacing(source: Path, dest: Path) {
        try {
            Files.move(
                source,
                dest,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: Exception) {
            Files.move(source, dest, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private companion object {
        /** 内建辞书的版本号；内容有变就 +1，档名跟着换，旧档自然被忽略。 与手机版保持一致，方便两边共用同一批 `.bin`。 */
        const val BUILTIN_VERSION = 6
        const val USER_PREFIX = "user-"
        const val MAX_IMPORT_BYTES = 512L * 1024 * 1024

        val BUILTIN_KINDS = DictionaryKind.entries

        /** `bundled-dictionaries/` 里的档名，与手机版 assets 相同。 */
        val BUILTIN_FILES =
            mapOf(
                DictionaryKind.EN_ZH to "en-zh.bin",
                DictionaryKind.EN_EN to "en-en.bin",
                DictionaryKind.FR_ZH to "fr-zh.bin",
                DictionaryKind.ZH_ZH to "zh-zh.bin",
                DictionaryKind.ZH_EN to "zh-en.bin",
                DictionaryKind.ZH_FR to "zh-fr.bin",
            )
    }
}
