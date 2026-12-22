package com.yuzlyn.mdeditor.data.fonts

import com.yuzlyn.docbox.desktop.config.AppConfig
import com.yuzlyn.docbox.desktop.db.FontRepository
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.extension
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

/**
 * 用户导入的字体。
 *
 * 文件放在 `dataDir/fonts/`，档名就是识别码（存在 AppSettings 的 `noteFont` / `readerFont` 里）；文件夹内容即字体库，另有 `fonts`
 * 表记录 显示名与导入时间，两边以档名对齐。
 */
object FontStore {

    /** 系统字体：不算在字体库里，用它表示“不套自订字体”。 */
    const val SYSTEM = "system"

    /** 只认这几种；其余（woff、ttc 的某些变体）桌面字体引擎也读不动。 */
    private val SUPPORTED = setOf("ttf", "otf")

    data class FontFile(val fileName: String, val displayName: String, val sizeBytes: Long)

    fun directory(config: AppConfig): Path = config.fontsDir

    /** 字体库（档名排序，顺序稳定）。 */
    fun list(config: AppConfig): List<FontFile> {
        val dir = directory(config)
        if (!Files.isDirectory(dir)) return emptyList()
        return Files.list(dir).use { stream ->
            stream
                .filter { it.isRegularFile() && it.extension.lowercase() in SUPPORTED }
                .sorted(compareBy { it.name.lowercase() })
                .map { FontFile(it.name, it.name.substringBeforeLast('.'), Files.size(it)) }
                .toList()
        }
    }

    fun fileOf(config: AppConfig, fileName: String): Path? {
        if (fileName.isBlank() || fileName == SYSTEM) return null
        val file = directory(config).resolve(fileName)
        return file.takeIf { it.isRegularFile() }
    }

    /**
     * 复制一份进来，回传新档名；失败回传 null。
     *
     * 档名取“显示名称去掉副档名”清洗过的字符串，重名时补 `-2`、`-3`。
     */
    fun import(config: AppConfig, source: Path, displayName: String? = null): String? {
        if (!source.isRegularFile()) return null
        val rawName =
            displayName ?: source.fileName?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val extension =
            rawName.substringAfterLast('.', "").lowercase().takeIf { it in SUPPORTED }
                ?: source.extension.lowercase().takeIf { it in SUPPORTED }
                ?: "ttf"
        val base = sanitize(rawName.substringBeforeLast('.'))
        Files.createDirectories(directory(config))
        val target = uniqueFile(config, base, extension)
        return runCatching {
                Files.copy(source, target, StandardCopyOption.COPY_ATTRIBUTES)
                if (Files.size(target) == 0L) {
                    Files.deleteIfExists(target)
                    null
                } else {
                    target.name
                }
            }
            .getOrNull()
    }

    fun delete(config: AppConfig, fileName: String): Boolean {
        val file = fileOf(config, fileName) ?: return false
        return runCatching { Files.delete(file) }.isSuccess
    }

    private fun sanitize(name: String): String {
        val cleaned = name.replace(Regex("""[\\/:*?"<>|\s]+"""), "-").trim('-', '.').take(48)
        return cleaned.ifBlank { "font" }
    }

    private fun uniqueFile(config: AppConfig, base: String, extension: String): Path {
        val dir = directory(config)
        var candidate = dir.resolve("$base.$extension")
        var index = 2
        while (Files.exists(candidate)) {
            candidate = dir.resolve("$base-$index.$extension")
            index++
        }
        return candidate
    }
}

/** `fonts` 表的元数据读写（可选，用于桌面端列表显示导入时间）。 */
class FontCatalog(private val repository: FontRepository) {

    fun sync(config: AppConfig) {
        FontStore.list(config).forEach { file ->
            repository.upsert(file.fileName, file.displayName, file.sizeBytes)
        }
    }
}
