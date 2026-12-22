package com.yuzlyn.docbox.desktop.db

import com.yuzlyn.mdeditor.data.local.NoteDraftEntity
import com.yuzlyn.mdeditor.data.local.NoteEntity
import java.sql.Connection
import java.sql.ResultSet
import java.sql.Types

/**
 * `notes` / `note_drafts` 两张表的 JDBC 实现。
 *
 * 语句与手机版 NoteDao / NoteDraftDao 一一对应，所以 NoteMerge、NoteAutoSaver 这些上层逻辑可以原样保留。
 */
class NoteStore(private val database: Database) {

    fun all(): List<NoteEntity> =
        database.withConnection { connection ->
            connection.prepareStatement("SELECT * FROM notes ORDER BY last_modified DESC").use { ps
                ->
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toNote()) } }
            }
        }

    fun get(id: String): NoteEntity? =
        database.withConnection { connection ->
            connection.prepareStatement("SELECT * FROM notes WHERE id = ?").use { ps ->
                ps.setString(1, id)
                ps.executeQuery().use { rs -> if (rs.next()) rs.toNote() else null }
            }
        }

    /** 扫描后整批替换；调用方负责先算好合并结果。 */
    fun replaceAll(notes: List<NoteEntity>) =
        database.transaction { connection ->
            connection.createStatement().use { it.executeUpdate("DELETE FROM notes") }
            insertAll(connection, notes)
        }

    fun insertAll(notes: List<NoteEntity>) =
        database.transaction { connection -> insertAll(connection, notes) }

    fun insert(note: NoteEntity) =
        database.transaction { connection -> insertAll(connection, listOf(note)) }

    fun update(id: String, title: String, content: String, lastModified: Long) {
        database.withConnection { connection ->
            connection
                .prepareStatement(
                    "UPDATE notes SET title = ?, content = ?, last_modified = ? " +
                        "WHERE id = ? AND (title <> ? OR content <> ?)"
                )
                .use { ps ->
                    ps.setString(1, title)
                    ps.setString(2, content)
                    ps.setLong(3, lastModified)
                    ps.setString(4, id)
                    ps.setString(5, title)
                    ps.setString(6, content)
                    ps.executeUpdate()
                }
        }
    }

    fun updateVerticalLayout(id: String, value: Boolean?) =
        updateNullableInt("vertical_layout", id, value)

    fun updateWritingGuide(id: String, value: String?) =
        updateNullableString("writing_guide", id, value)

    fun updateBackgroundPreset(id: String, value: String?) =
        updateNullableString("background_preset", id, value)

    fun updateBackgroundInk(id: String, value: String?) =
        updateNullableString("background_ink", id, value)

    fun updateNoteFont(id: String, value: String?) = updateNullableString("note_font", id, value)

    fun setSourceDocument(id: String, format: String, uri: String) {
        database.withConnection { connection ->
            connection
                .prepareStatement("UPDATE notes SET source_format = ?, source_uri = ? WHERE id = ?")
                .use { ps ->
                    ps.setString(1, format)
                    ps.setString(2, uri)
                    ps.setString(3, id)
                    ps.executeUpdate()
                }
        }
    }

    fun clearAllSourceUris() {
        database.withConnection { connection ->
            connection.createStatement().use {
                it.executeUpdate("UPDATE notes SET source_uri = '' WHERE source_uri <> ''")
            }
        }
    }

    fun clearSourceUrisNotIn(valid: List<String>) {
        database.withConnection { connection ->
            if (valid.isEmpty()) {
                connection.createStatement().use {
                    it.executeUpdate("UPDATE notes SET source_uri = '' WHERE source_uri <> ''")
                }
                return@withConnection
            }
            val placeholders = valid.joinToString(",") { "?" }
            connection
                .prepareStatement(
                    "UPDATE notes SET source_uri = '' WHERE source_uri <> '' AND source_uri NOT IN ($placeholders)"
                )
                .use { ps ->
                    valid.forEachIndexed { index, value -> ps.setString(index + 1, value) }
                    ps.executeUpdate()
                }
        }
    }

    fun delete(id: String) {
        database.transaction { connection ->
            connection.prepareStatement("DELETE FROM notes WHERE id = ?").use { ps ->
                ps.setString(1, id)
                ps.executeUpdate()
            }
            // 与手机版一致：删笔记时连同草稿一起删掉，避免留下孤儿草稿
            connection.prepareStatement("DELETE FROM note_drafts WHERE note_id = ?").use { ps ->
                ps.setString(1, id)
                ps.executeUpdate()
            }
        }
    }

    // ---- 草稿 -------------------------------------------------------------

    fun draft(noteId: String): NoteDraftEntity? =
        database.withConnection { connection ->
            connection.prepareStatement("SELECT * FROM note_drafts WHERE note_id = ?").use { ps ->
                ps.setString(1, noteId)
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        NoteDraftEntity(
                            noteId = rs.getString("note_id"),
                            title = rs.getString("title"),
                            content = rs.getString("content"),
                            updatedAt = rs.getLong("updated_at"),
                        )
                    } else {
                        null
                    }
                }
            }
        }

    fun allDrafts(): List<NoteDraftEntity> =
        database.withConnection { connection ->
            connection.prepareStatement("SELECT * FROM note_drafts").use { ps ->
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) {
                            add(
                                NoteDraftEntity(
                                    noteId = rs.getString("note_id"),
                                    title = rs.getString("title"),
                                    content = rs.getString("content"),
                                    updatedAt = rs.getLong("updated_at"),
                                )
                            )
                        }
                    }
                }
            }
        }

    fun upsertDraft(draft: NoteDraftEntity) {
        database.withConnection { connection ->
            connection
                .prepareStatement(
                    "INSERT INTO note_drafts (note_id, title, content, updated_at) VALUES (?, ?, ?, ?) " +
                        "ON DUPLICATE KEY UPDATE title = VALUES(title), content = VALUES(content), " +
                        "updated_at = VALUES(updated_at)"
                )
                .use { ps ->
                    ps.setString(1, draft.noteId)
                    ps.setString(2, draft.title)
                    ps.setString(3, draft.content)
                    ps.setLong(4, draft.updatedAt)
                    ps.executeUpdate()
                }
        }
    }

    fun deleteDraft(noteId: String) {
        database.withConnection { connection ->
            connection.prepareStatement("DELETE FROM note_drafts WHERE note_id = ?").use { ps ->
                ps.setString(1, noteId)
                ps.executeUpdate()
            }
        }
    }

    fun deleteDraftsOlderThan(cutoff: Long) {
        database.withConnection { connection ->
            connection.prepareStatement("DELETE FROM note_drafts WHERE updated_at < ?").use { ps ->
                ps.setLong(1, cutoff)
                ps.executeUpdate()
            }
        }
    }

    // ---- 内部 -------------------------------------------------------------

    private fun insertAll(connection: Connection, notes: List<NoteEntity>) {
        if (notes.isEmpty()) return
        connection
            .prepareStatement(
                "INSERT INTO notes (id, title, uri_string, content, notebook_tag, last_modified, created_at, " +
                    "vertical_layout, writing_guide, background_preset, background_ink, note_font, " +
                    "source_format, source_uri) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) " +
                    "ON DUPLICATE KEY UPDATE title = VALUES(title), uri_string = VALUES(uri_string), " +
                    "content = VALUES(content), notebook_tag = VALUES(notebook_tag), " +
                    "last_modified = VALUES(last_modified), created_at = VALUES(created_at), " +
                    "vertical_layout = VALUES(vertical_layout), writing_guide = VALUES(writing_guide), " +
                    "background_preset = VALUES(background_preset), background_ink = VALUES(background_ink), " +
                    "note_font = VALUES(note_font), source_format = VALUES(source_format), " +
                    "source_uri = VALUES(source_uri)"
            )
            .use { ps ->
                notes.forEach { note ->
                    ps.setString(1, note.id)
                    ps.setString(2, note.title)
                    ps.setString(3, note.uriString)
                    ps.setString(4, note.content)
                    ps.setString(5, note.notebookTag)
                    ps.setLong(6, note.lastModified)
                    ps.setLong(7, note.createdAt)
                    when (val vertical = note.verticalLayout) {
                        null -> ps.setNull(8, Types.TINYINT)
                        else -> ps.setInt(8, if (vertical) 1 else 0)
                    }
                    ps.setString(9, note.writingGuide)
                    ps.setString(10, note.backgroundPreset)
                    ps.setString(11, note.backgroundInk)
                    ps.setString(12, note.noteFont)
                    ps.setString(13, note.sourceFormat)
                    ps.setString(14, note.sourceUri)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
    }

    private fun updateNullableInt(column: String, id: String, value: Boolean?) {
        database.withConnection { connection ->
            connection.prepareStatement("UPDATE notes SET $column = ? WHERE id = ?").use { ps ->
                if (value == null) ps.setNull(1, Types.TINYINT)
                else ps.setInt(1, if (value) 1 else 0)
                ps.setString(2, id)
                ps.executeUpdate()
            }
        }
    }

    private fun updateNullableString(column: String, id: String, value: String?) {
        database.withConnection { connection ->
            connection.prepareStatement("UPDATE notes SET $column = ? WHERE id = ?").use { ps ->
                ps.setString(1, value)
                ps.setString(2, id)
                ps.executeUpdate()
            }
        }
    }

    private fun ResultSet.toNote(): NoteEntity =
        NoteEntity(
            id = getString("id"),
            title = getString("title"),
            uriString = getString("uri_string"),
            content = getString("content"),
            notebookTag = getString("notebook_tag"),
            lastModified = getLong("last_modified"),
            createdAt = getLong("created_at"),
            verticalLayout = getObject("vertical_layout")?.let { getInt("vertical_layout") != 0 },
            writingGuide = getString("writing_guide"),
            backgroundPreset = getString("background_preset"),
            backgroundInk = getString("background_ink"),
            noteFont = getString("note_font"),
            sourceFormat = getString("source_format"),
            sourceUri = getString("source_uri"),
        )
}
