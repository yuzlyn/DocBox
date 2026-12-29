package com.yuzlyn.docbox.desktop.db

import com.yuzlyn.mdeditor.data.book.ShelfBook
import com.yuzlyn.mdeditor.data.book.ShelfFolder

/** `book_folders` / `books` / `book_ignored` 三张表。 */
class LibraryStore(private val database: Database) {

    fun books(id: String? = null): List<ShelfBook> =
        database.withConnection { connection ->
            connection
                .prepareStatement(
                    "SELECT id, file_name, display_name, added_at, last_opened_at, folder_id FROM books" +
                        if (id == null) "" else " WHERE id = ?"
                )
                .use { ps ->
                    if (id != null) ps.setString(1, id)
                    ps.executeQuery().use { rs ->
                        buildList {
                            while (rs.next()) {
                                add(
                                    ShelfBook(
                                        id = rs.getString("id"),
                                        fileName = rs.getString("file_name"),
                                        displayName = rs.getString("display_name"),
                                        addedAt = rs.getLong("added_at"),
                                        lastOpenedAt = rs.getLong("last_opened_at"),
                                        folderId = rs.getString("folder_id"),
                                    )
                                )
                            }
                        }
                    }
                }
        }

    fun upsertBook(book: ShelfBook) {
        database.withConnection { connection ->
            connection
                .prepareStatement(
                    "INSERT INTO books (id, file_name, display_name, added_at, last_opened_at, folder_id) " +
                        "VALUES (?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE file_name = VALUES(file_name), " +
                        "display_name = VALUES(display_name), added_at = VALUES(added_at), " +
                        "last_opened_at = VALUES(last_opened_at), folder_id = VALUES(folder_id)"
                )
                .use { ps ->
                    ps.setString(1, book.id)
                    ps.setString(2, book.fileName)
                    ps.setString(3, book.displayName)
                    ps.setLong(4, book.addedAt)
                    ps.setLong(5, book.lastOpenedAt)
                    ps.setString(6, book.folderId)
                    ps.executeUpdate()
                }
        }
    }

    fun deleteBook(id: String) {
        database.withConnection { connection ->
            connection.prepareStatement("DELETE FROM books WHERE id = ?").use { ps ->
                ps.setString(1, id)
                ps.executeUpdate()
            }
        }
    }

    fun touchBook(id: String, at: Long) {
        database.withConnection { connection ->
            connection.prepareStatement("UPDATE books SET last_opened_at = ? WHERE id = ?").use { ps
                ->
                ps.setLong(1, at)
                ps.setString(2, id)
                ps.executeUpdate()
            }
        }
    }

    fun setBookFolder(id: String, folderId: String?) {
        database.withConnection { connection ->
            connection.prepareStatement("UPDATE books SET folder_id = ? WHERE id = ?").use { ps ->
                ps.setString(1, folderId)
                ps.setString(2, id)
                ps.executeUpdate()
            }
        }
    }

    // ---- 文件夹 -----------------------------------------------------------

    fun folders(): List<ShelfFolder> =
        database.withConnection { connection ->
            connection
                .prepareStatement("SELECT id, path, name, added_at, last_scan_at FROM book_folders")
                .use { ps ->
                    ps.executeQuery().use { rs ->
                        buildList {
                            while (rs.next()) {
                                add(
                                    ShelfFolder(
                                        id = rs.getString("id"),
                                        path = rs.getString("path"),
                                        name = rs.getString("name"),
                                        addedAt = rs.getLong("added_at"),
                                        lastScanAt = rs.getLong("last_scan_at"),
                                    )
                                )
                            }
                        }
                    }
                }
        }

    fun upsertFolder(folder: ShelfFolder) {
        database.withConnection { connection ->
            connection
                .prepareStatement(
                    "INSERT INTO book_folders (id, path, name, added_at, last_scan_at) VALUES (?, ?, ?, ?, ?) " +
                        "ON DUPLICATE KEY UPDATE path = VALUES(path), name = VALUES(name), " +
                        "added_at = VALUES(added_at), last_scan_at = VALUES(last_scan_at)"
                )
                .use { ps ->
                    ps.setString(1, folder.id)
                    ps.setString(2, folder.path)
                    ps.setString(3, folder.name)
                    ps.setLong(4, folder.addedAt)
                    ps.setLong(5, folder.lastScanAt)
                    ps.executeUpdate()
                }
        }
    }

    fun deleteFolder(id: String) {
        database.withConnection { connection ->
            connection.prepareStatement("DELETE FROM book_folders WHERE id = ?").use { ps ->
                ps.setString(1, id)
                ps.executeUpdate()
            }
        }
    }

    fun touchFolder(id: String, at: Long) {
        database.withConnection { connection ->
            connection
                .prepareStatement("UPDATE book_folders SET last_scan_at = ? WHERE id = ?")
                .use { ps ->
                    ps.setLong(1, at)
                    ps.setString(2, id)
                    ps.executeUpdate()
                }
        }
    }

    // ---- 忽略名单 ---------------------------------------------------------

    fun ignored(): Set<String> =
        database.withConnection { connection ->
            connection.prepareStatement("SELECT file_name FROM book_ignored").use { ps ->
                ps.executeQuery().use { rows ->
                    buildSet { while (rows.next()) add(rows.getString(1)) }
                }
            }
        }

    fun addIgnored(fileName: String) {
        database.withConnection { connection ->
            connection
                .prepareStatement("INSERT IGNORE INTO book_ignored (file_name) VALUES (?)")
                .use { ps ->
                    ps.setString(1, fileName)
                    ps.executeUpdate()
                }
        }
    }

    fun removeIgnored(fileName: String) {
        database.withConnection { connection ->
            connection.prepareStatement("DELETE FROM book_ignored WHERE file_name = ?").use { ps ->
                ps.setString(1, fileName)
                ps.executeUpdate()
            }
        }
    }
}
