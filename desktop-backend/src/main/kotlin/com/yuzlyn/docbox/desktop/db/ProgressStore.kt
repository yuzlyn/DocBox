package com.yuzlyn.docbox.desktop.db

import com.yuzlyn.mdeditor.data.book.ReadingProgress

/** `reading_progress` 表。 */
class ProgressStore(private val database: Database) {

    fun load(key: String): ReadingProgress? =
        database.withConnection { connection ->
            connection
                .prepareStatement(
                    "SELECT chapter, anchor, fraction, updated_at FROM reading_progress WHERE book_key = ?"
                )
                .use { ps ->
                    ps.setString(1, key)
                    ps.executeQuery().use { rs ->
                        if (!rs.next()) return@withConnection null
                        ReadingProgress(
                            chapter = rs.getInt("chapter").coerceAtLeast(0),
                            anchor = rs.getString("anchor")?.takeIf { it.isNotBlank() },
                            fraction = rs.getDouble("fraction").toFloat().coerceIn(0f, 1f),
                            updatedAt = rs.getLong("updated_at"),
                        )
                    }
                }
        }

    fun save(key: String, progress: ReadingProgress, maxEntries: Int) {
        database.transaction { connection ->
            connection
                .prepareStatement(
                    "INSERT INTO reading_progress (book_key, chapter, anchor, fraction, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE chapter = VALUES(chapter), " +
                        "anchor = VALUES(anchor), fraction = VALUES(fraction), updated_at = VALUES(updated_at)"
                )
                .use { ps ->
                    ps.setString(1, key)
                    ps.setInt(2, progress.chapter)
                    ps.setString(3, progress.anchor.orEmpty())
                    ps.setDouble(4, progress.fraction.toDouble())
                    ps.setLong(5, progress.updatedAt)
                    ps.executeUpdate()
                }
            connection
                .prepareStatement(
                    "DELETE FROM reading_progress WHERE book_key NOT IN (" +
                        "SELECT book_key FROM (SELECT book_key FROM reading_progress " +
                        "ORDER BY updated_at DESC LIMIT ?) AS recent)"
                )
                .use { ps ->
                    ps.setInt(1, maxEntries)
                    ps.executeUpdate()
                }
        }
    }

    fun clear(key: String) {
        database.withConnection { connection ->
            connection.prepareStatement("DELETE FROM reading_progress WHERE book_key = ?").use { ps
                ->
                ps.setString(1, key)
                ps.executeUpdate()
            }
        }
    }
}
