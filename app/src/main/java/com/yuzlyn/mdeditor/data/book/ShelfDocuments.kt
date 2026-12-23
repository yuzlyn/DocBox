package com.yuzlyn.mdeditor.data.book

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.yuzlyn.mdeditor.data.importer.ImportFormat
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class ShelfDocument(val uri: Uri, val name: String, val size: Long)

/** 每層目錄一次查詢。DocumentFile 的 name、isDirectory 和 length 會分別再查一次提供者。 */
internal suspend fun ContentResolver.shelfDocuments(tree: Uri): List<ShelfDocument> {
    val job = currentCoroutineContext()
    val projection =
        arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
        )
    val seen = mutableSetOf<String>()
    val files = mutableListOf<ShelfDocument>()
    fun collect(parent: String, depth: Int) {
        job.ensureActive()
        if (depth > MAX_DEPTH || files.size >= MAX_FILES || !seen.add(parent)) return
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
        val directories = mutableListOf<String>()
        val cursor =
            query(children, projection, null, null, null)
                ?: throw BookException(BookError.FILE_UNREADABLE)
        cursor.use {
            val idColumn = it.getColumnIndexOrThrow(Document.COLUMN_DOCUMENT_ID)
            val nameColumn = it.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME)
            val typeColumn = it.getColumnIndexOrThrow(Document.COLUMN_MIME_TYPE)
            val sizeColumn = it.getColumnIndex(Document.COLUMN_SIZE)
            while (files.size < MAX_FILES && it.moveToNext()) {
                job.ensureActive()
                val id = it.getString(idColumn) ?: continue
                val type = it.getString(typeColumn)
                if (type == Document.MIME_TYPE_DIR) {
                    directories += id
                    continue
                }
                val name = it.getString(nameColumn)?.trim()?.takeIf(String::isNotEmpty) ?: continue
                val displayName =
                    when {
                        ImportFormat.fromFileName(name) == ImportFormat.PDF ||
                            BookFormat.fromFileName(name) != null -> name
                        type == "application/pdf" || type == "application/x-pdf" -> "$name.pdf"
                        else -> continue
                    }
                val size =
                    if (sizeColumn < 0 || it.isNull(sizeColumn)) -1L else it.getLong(sizeColumn)
                if (size != 0L)
                    files +=
                        ShelfDocument(
                            DocumentsContract.buildDocumentUriUsingTree(tree, id),
                            displayName,
                            size,
                        )
            }
            if (
                it.extras.containsKey(DocumentsContract.EXTRA_ERROR) ||
                    it.extras.getBoolean(DocumentsContract.EXTRA_LOADING)
            )
                throw BookException(BookError.FILE_UNREADABLE)
        }
        for (directory in directories) {
            if (files.size >= MAX_FILES) break
            collect(directory, depth + 1)
        }
    }
    collect(DocumentsContract.getTreeDocumentId(tree), 0)
    return files
}

private const val MAX_DEPTH = 4
internal const val MAX_FILES = 3000
