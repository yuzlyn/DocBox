package com.yuzlyn.mdeditor.ui.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.yuzlyn.mdeditor.data.book.BookLibrary
import com.yuzlyn.mdeditor.data.book.ShelfBook
import com.yuzlyn.mdeditor.ui.screen.openPdf
import com.yuzlyn.mdeditor.ui.screen.renderPdfPage
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class BookCoverCache(private val library: BookLibrary) {
    data class Entry(val image: ImageBitmap?)

    private data class Key(val id: String, val addedAt: Long, val trim: Boolean)

    private val worker = Dispatchers.IO.limitedParallelism(1)
    private val cache =
        object : LruCache<Key, Entry>(12 * 1024 * 1024) {
            override fun sizeOf(key: Key, value: Entry): Int =
                value.image?.let { it.width * it.height * 4 } ?: 1024
        }

    private var onlineRevision by androidx.compose.runtime.mutableIntStateOf(0)

    fun invalidateOnline() {
        cache.snapshot().keys.filter { it.id.startsWith("web-") }.forEach { cache.remove(it) }
        onlineRevision++
    }

    @Composable
    fun rememberCover(book: ShelfBook, trim: Boolean): State<Entry?> {
        val identity = Key(book.id, book.addedAt, trim)
        return key(this, identity, if (book.online) onlineRevision else 0) {
            produceState<Entry?>(cache.get(identity)) {
                if (value == null) value = Entry(load(book, trim))
            }
        }
    }

    suspend fun load(book: ShelfBook, trim: Boolean = false): ImageBitmap? =
        withContext(worker) {
            val key = Key(book.id, book.addedAt, trim)
            cache.get(key)?.let {
                return@withContext it.image
            }
            val image =
                try {
                    val bitmap =
                        if (book.isPdf) {
                            openPdf(library.openDescriptor(book), library.directory()).use {
                                renderPdfPage(it, 0, 480, 720)
                            }
                        } else library.coverOf(book)?.let(::thumbnail)
                    bitmap?.let { (if (trim) trimCoverMargins(it) else it).asImageBitmap() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            if (image != null || book.documentUri == null) cache.put(key, Entry(image))
            image
        }

    private fun thumbnail(bytes: ByteArray): Bitmap? {
        val options =
            BitmapFactory.Options().apply {
                inJustDecodeBounds = true
                inSampleSize = 1
            }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        val edge = maxOf(options.outWidth, options.outHeight)
        while (edge / options.inSampleSize > 960) options.inSampleSize *= 2
        options.inJustDecodeBounds = false
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }
}

internal fun trimCoverMargins(bitmap: Bitmap): Bitmap {
    val width = bitmap.width
    val height = bitmap.height
    val line = IntArray(maxOf(width, height))
    fun margin(horizontal: Boolean, reverse: Boolean): Int {
        val length = if (horizontal) width else height
        val depth = if (horizontal) height else width
        var reference = 0
        for (distance in 0..depth / 8) {
            val index = if (reverse) depth - 1 - distance else distance
            if (horizontal) bitmap.getPixels(line, 0, width, 0, index, width, 1)
            else bitmap.getPixels(line, 0, 1, index, 0, 1, height)
            if (distance == 0) reference = line[length / 2]
            for (pixel in 0 until length) {
                val color = line[pixel]
                for (shift in 0..24 step 8) {
                    if (abs(((color ushr shift) and 255) - ((reference ushr shift) and 255)) > 18)
                        return distance
                }
            }
        }
        return 0
    }
    val left = margin(false, false)
    val right = margin(false, true)
    val top = margin(true, false)
    val bottom = margin(true, true)
    if (left + right + top + bottom == 0) return bitmap
    return Bitmap.createBitmap(bitmap, left, top, width - left - right, height - top - bottom)
}

@Composable
internal fun BookCover(
    image: ImageBitmap,
    modifier: Modifier,
    title: String? = null,
    crop: Boolean = false,
) {
    Image(
        bitmap = image,
        contentDescription = title,
        modifier = modifier,
        contentScale = if (crop) ContentScale.Crop else ContentScale.Fit,
        filterQuality = FilterQuality.Medium,
    )
}
