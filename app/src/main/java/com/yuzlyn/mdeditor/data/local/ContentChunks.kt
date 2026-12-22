package com.yuzlyn.mdeditor.data.local

import androidx.room.Embedded

// CursorWindow 必須裝得下整列。小筆記一次取完，大筆記在同一交易內分段取回，
// 連舊版寫入的超長正文也能讀取。以位元組切割，合併後才解碼，避免切斷多位元字元。
internal const val CHUNK_BYTES = 262144
internal const val CONTENT_COLUMNS =
    "length(CAST(content AS BLOB)) AS byteCount, " +
        "CASE WHEN length(CAST(content AS BLOB)) <= $CHUNK_BYTES THEN content ELSE '' END AS content"

data class NoteRow(@Embedded val note: NoteEntity, val byteCount: Int)

data class DraftRow(@Embedded val draft: NoteDraftEntity, val byteCount: Int)

internal suspend fun readChunks(size: Int, fetch: suspend (Int) -> ByteArray): String {
    val bytes = ByteArray(size)
    var offset = 0
    while (offset < size) {
        val chunk = fetch(offset + 1) // SQLite substr 從 1 開始。
        check(chunk.isNotEmpty())
        chunk.copyInto(bytes, offset)
        offset += chunk.size
    }
    return bytes.decodeToString()
}
