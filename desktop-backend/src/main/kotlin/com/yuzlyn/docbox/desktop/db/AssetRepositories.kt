package com.yuzlyn.docbox.desktop.db

/** 字体与背景图的元数据表；文件本身仍在 dataDir 下的对应目录。 */
data class FontRow(
    val fileName: String,
    val displayName: String,
    val byteSize: Long,
    val addedAt: Long,
)

data class BackgroundRow(
    val fileName: String,
    val path: String,
    val byteSize: Long,
    val addedAt: Long,
)

class FontRepository(private val database: Database) {

    fun list(): List<FontRow> =
        database.withConnection { connection ->
            connection
                .prepareStatement(
                    "SELECT file_name, display_name, byte_size, added_at FROM fonts ORDER BY file_name"
                )
                .use { ps ->
                    ps.executeQuery().use { rs ->
                        buildList {
                            while (rs.next()) {
                                add(
                                    FontRow(
                                        fileName = rs.getString("file_name"),
                                        displayName = rs.getString("display_name"),
                                        byteSize = rs.getLong("byte_size"),
                                        addedAt = rs.getLong("added_at"),
                                    )
                                )
                            }
                        }
                    }
                }
        }

    fun upsert(fileName: String, displayName: String, byteSize: Long) {
        database.withConnection { connection ->
            connection
                .prepareStatement(
                    "INSERT INTO fonts (file_name, display_name, byte_size, added_at) VALUES (?, ?, ?, ?) " +
                        "ON DUPLICATE KEY UPDATE display_name = VALUES(display_name), byte_size = VALUES(byte_size)"
                )
                .use { ps ->
                    ps.setString(1, fileName)
                    ps.setString(2, displayName)
                    ps.setLong(3, byteSize)
                    ps.setLong(4, System.currentTimeMillis())
                    ps.executeUpdate()
                }
        }
    }

    fun delete(fileName: String) {
        database.withConnection { connection ->
            connection.prepareStatement("DELETE FROM fonts WHERE file_name = ?").use { ps ->
                ps.setString(1, fileName)
                ps.executeUpdate()
            }
        }
    }
}

class BackgroundRepository(private val database: Database) {

    fun list(): List<BackgroundRow> =
        database.withConnection { connection ->
            connection
                .prepareStatement(
                    "SELECT file_name, path, byte_size, added_at FROM note_backgrounds ORDER BY file_name DESC"
                )
                .use { ps ->
                    ps.executeQuery().use { rs ->
                        buildList {
                            while (rs.next()) {
                                add(
                                    BackgroundRow(
                                        fileName = rs.getString("file_name"),
                                        path = rs.getString("path"),
                                        byteSize = rs.getLong("byte_size"),
                                        addedAt = rs.getLong("added_at"),
                                    )
                                )
                            }
                        }
                    }
                }
        }

    fun upsert(fileName: String, path: String, byteSize: Long) {
        database.withConnection { connection ->
            connection
                .prepareStatement(
                    "INSERT INTO note_backgrounds (file_name, path, byte_size, added_at) VALUES (?, ?, ?, ?) " +
                        "ON DUPLICATE KEY UPDATE path = VALUES(path), byte_size = VALUES(byte_size)"
                )
                .use { ps ->
                    ps.setString(1, fileName)
                    ps.setString(2, path)
                    ps.setLong(3, byteSize)
                    ps.setLong(4, System.currentTimeMillis())
                    ps.executeUpdate()
                }
        }
    }

    fun delete(fileName: String) {
        database.withConnection { connection ->
            connection.prepareStatement("DELETE FROM note_backgrounds WHERE file_name = ?").use { ps
                ->
                ps.setString(1, fileName)
                ps.executeUpdate()
            }
        }
    }
}
