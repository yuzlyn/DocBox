package com.yuzlyn.mdeditor.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface NoteDraftDao {

    @Query(
        "SELECT noteId, title, updatedAt, " +
            "$CONTENT_COLUMNS FROM ${NoteDraftEntity.TABLE_NAME} WHERE noteId = :noteId"
    )
    suspend fun row(noteId: String): DraftRow?

    @Query(
        "SELECT noteId, title, updatedAt, " +
            "$CONTENT_COLUMNS FROM ${NoteDraftEntity.TABLE_NAME} ORDER BY updatedAt DESC"
    )
    suspend fun rows(): List<DraftRow>

    @Query(
        "SELECT substr(CAST(content AS BLOB), :start, $CHUNK_BYTES) FROM ${NoteDraftEntity.TABLE_NAME} WHERE noteId = :noteId"
    )
    suspend fun chunk(noteId: String, start: Int): ByteArray

    private suspend fun complete(row: DraftRow): NoteDraftEntity =
        if (row.byteCount <= CHUNK_BYTES) row.draft
        else row.draft.copy(content = readChunks(row.byteCount) { chunk(row.draft.noteId, it) })

    @Transaction
    suspend fun get(noteId: String): NoteDraftEntity? = row(noteId)?.let { complete(it) }

    @Transaction suspend fun getAll(): List<NoteDraftEntity> = rows().map { complete(it) }

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(draft: NoteDraftEntity)

    @Query("DELETE FROM ${NoteDraftEntity.TABLE_NAME} WHERE noteId = :noteId")
    suspend fun delete(noteId: String)

    @Query("DELETE FROM ${NoteDraftEntity.TABLE_NAME} WHERE updatedAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query("DELETE FROM ${NoteDraftEntity.TABLE_NAME}") suspend fun deleteAll()
}
