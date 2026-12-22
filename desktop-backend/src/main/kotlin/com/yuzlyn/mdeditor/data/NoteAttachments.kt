package com.yuzlyn.mdeditor.data

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 插入图片失败的原因。 */
enum class ImageInsertError {
    /** 这篇笔记还没载入（没有文件位置）。 */
    NOTE_NOT_LOADED,

    /** 没有权限写入笔记所在的文件夹。 */
    PERMISSION_DENIED,

    /** 未预期的 IO 错误。 */
    UNKNOWN,

    /** 笔记文件不存在或不可写。 */
    NOT_WRITABLE,

    /** 图片格式不支持。 */
    UNSUPPORTED_FORMAT,

    /** 建立 images 文件夹失败。 */
    IMAGES_DIR_FAILED,

    /** 建立目标文件失败。 */
    CREATE_FAILED,

    /** 复制内容失败。 */
    COPY_FAILED,
}

sealed interface ImageInsertResult {
    /** [markdownPath] 是要插进笔记的相对路径（`images/…`）。 */
    data class Success(val markdownPath: String, val alt: String) : ImageInsertResult

    data class Failure(val error: ImageInsertError, val detail: String? = null) : ImageInsertResult
}

/**
 * 笔记的图片附件。
 *
 * 规则与手机版一致：一律复制进笔记目录下的 `images/`，档名取 `img_yyyyMMdd_HHmmss.ext`（重名补 `_2`、`_3`），Markdown 里用
 * `![alt](images/…)` 引用。不使用外部绝对路径——笔记文件夹被搬移或换电脑后， 引用仍然有效。
 */
object NoteAttachments {

    const val IMAGES_DIR = "images"

    /** 把 [source] 复制到笔记目录的 images/ 下，并回传可写入 Markdown 的相对路径。 */
    suspend fun insertImage(noteFile: Path, source: Path): ImageInsertResult =
        withContext(Dispatchers.IO) {
            if (!noteFile.isRegularFile()) {
                return@withContext ImageInsertResult.Failure(ImageInsertError.NOTE_NOT_LOADED)
            }
            if (!source.isRegularFile()) {
                return@withContext ImageInsertResult.Failure(ImageInsertError.UNKNOWN, "來源檔案不存在")
            }
            if (!Files.isWritable(noteFile.parent)) {
                return@withContext ImageInsertResult.Failure(ImageInsertError.NOT_WRITABLE)
            }
            val extension = imageExtensionFor(source.name)
            if (extension == null) {
                return@withContext ImageInsertResult.Failure(ImageInsertError.UNSUPPORTED_FORMAT)
            }

            val imagesDir = noteFile.parent.resolve(IMAGES_DIR)
            try {
                Files.createDirectories(imagesDir)
            } catch (e: Exception) {
                return@withContext ImageInsertResult.Failure(
                    ImageInsertError.IMAGES_DIR_FAILED,
                    e.message,
                )
            }

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            var target = imagesDir.resolve("img_$stamp.$extension")
            var index = 2
            while (Files.exists(target)) {
                target = imagesDir.resolve("img_${stamp}_$index.$extension")
                index++
            }

            try {
                Files.copy(source, target, StandardCopyOption.COPY_ATTRIBUTES)
            } catch (e: Exception) {
                runCatching { Files.deleteIfExists(target) }
                return@withContext ImageInsertResult.Failure(
                    ImageInsertError.COPY_FAILED,
                    e.message,
                )
            }

            val alt = sanitizeImageAlt(source.name.substringBeforeLast('.'))
            ImageInsertResult.Success(markdownPath = "$IMAGES_DIR/${target.name}", alt = alt)
        }

    /** 依副档名或 MIME 猜一个可用来存档的副档名；不支持回 null。 */
    fun imageExtensionFor(fileNameOrMime: String): String? {
        val value = fileNameOrMime.lowercase(Locale.ROOT)
        val extension =
            when {
                value.contains('/') ->
                    when {
                        value == "image/jpeg" -> "jpg"
                        value == "image/png" -> "png"
                        value == "image/gif" -> "gif"
                        value == "image/webp" -> "webp"
                        value == "image/svg+xml" -> "svg"
                        value == "image/bmp" -> "bmp"
                        value == "image/heic" -> "heic"
                        value == "image/heif" -> "heif"
                        value == "image/avif" -> "avif"
                        else -> null
                    }
                else -> value.substringAfterLast('.', "").takeIf { it in SUPPORTED }
            } ?: return null
        return extension
    }

    /** 给预览层用的 Content-Type。 */
    fun imageMimeForName(fileName: String): String =
        when (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "jpg",
            "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "svg" -> "image/svg+xml"
            "bmp" -> "image/bmp"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            "avif" -> "image/avif"
            else -> "application/octet-stream"
        }

    /** alt 文字不能把 Markdown 的图词组法撑破。 */
    fun sanitizeImageAlt(raw: String): String {
        val cleaned = raw.replace(Regex("""[[\]()\\`]"""), "_").trim()
        return cleaned.ifBlank { "image" }
    }

    private val SUPPORTED =
        setOf("jpg", "jpeg", "png", "gif", "webp", "svg", "bmp", "heic", "heif", "avif")
}
