package com.yuzlyn.mdeditor.data.backgrounds

import com.yuzlyn.docbox.desktop.config.AppConfig
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Locale
import kotlin.io.path.name

/**
 * 笔记背景图库。
 *
 * 导入的图都留在 `dataDir/note_backgrounds/`，列表本身是文件夹的内容； 设定只记绝对路径，选哪张不影响其他笔记。
 */
object BackgroundStore {

    private val SUPPORTED = setOf("jpg", "jpeg", "png", "webp", "heic", "heif")

    fun directory(config: AppConfig): Path = config.backgroundsDir

    /** 图库内容，新的排前面（档名用时间戳，字符串排序即时间排序）。 */
    fun list(config: AppConfig): List<Path> {
        val dir = directory(config)
        if (!Files.isDirectory(dir)) return emptyList()
        return Files.list(dir).use { stream ->
            stream
                .filter { Files.isRegularFile(it) && Files.size(it) > 0 }
                .sorted(compareByDescending { it.name })
                .toList()
        }
    }

    fun import(config: AppConfig, source: Path, displayName: String? = null): String? {
        if (!Files.isRegularFile(source)) return null
        val rawName = displayName ?: source.name
        val extension =
            rawName.substringAfterLast('.', "").lowercase(Locale.ROOT).takeIf { it in SUPPORTED }
                ?: source.name.substringAfterLast('.', "").lowercase(Locale.ROOT).takeIf {
                    it in SUPPORTED
                }
                ?: "jpg"
        val dir = directory(config)
        Files.createDirectories(dir)
        val stamp = System.currentTimeMillis()
        var target = dir.resolve("bg-$stamp.$extension")
        var index = 2
        while (Files.exists(target)) {
            target = dir.resolve("bg-$stamp-$index.$extension")
            index++
        }
        return runCatching {
                Files.copy(source, target, StandardCopyOption.COPY_ATTRIBUTES)
                target.toAbsolutePath().normalize().toString()
            }
            .getOrNull()
    }

    fun delete(path: String): Boolean {
        if (path.isBlank()) return false
        val file = Path.of(path)
        if (!Files.exists(file)) return false
        return runCatching { Files.delete(file) }.isSuccess
    }

    /** 这张图还在不在（设定值可能指向已被清掉的外部文件）。 */
    fun exists(path: String): Boolean = path.isNotBlank() && Files.isRegularFile(Path.of(path))
}
