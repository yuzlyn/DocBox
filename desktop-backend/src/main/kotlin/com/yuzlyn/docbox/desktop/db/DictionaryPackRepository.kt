package com.yuzlyn.docbox.desktop.db

import com.yuzlyn.mdeditor.data.dictionary.DictionaryInfo

/**
 * `dictionary_packs` 元数据表。
 *
 * 词条本体仍然在 DXDC01 文件里（二分索引，几十 MB 不入库）， 这张表只负责“装了哪几本、多大、什么时候装的”，供列表与统计使用。
 */
class DictionaryPackRepository(private val database: Database) {

    fun list(): List<DictionaryInfo> =
        database.withConnection { connection ->
            connection
                .prepareStatement(
                    "SELECT id, kind, name, builtin, entry_count, byte_size FROM dictionary_packs"
                )
                .use { ps ->
                    ps.executeQuery().use { rs ->
                        buildList {
                            while (rs.next()) {
                                val kind =
                                    com.yuzlyn.mdeditor.data.dictionary.DictionaryKind.fromId(
                                        rs.getString("kind")
                                    ) ?: continue
                                add(
                                    DictionaryInfo(
                                        id = rs.getString("id"),
                                        kind = kind,
                                        name = rs.getString("name").ifEmpty { null },
                                        builtin = rs.getBoolean("builtin"),
                                        entryCount = rs.getInt("entry_count"),
                                        bytes = rs.getLong("byte_size"),
                                    )
                                )
                            }
                        }
                    }
                }
        }

    /** 把文件层扫出来的词库同步进表（多退少补由调用方决定，这里只做 upsert）。 */
    fun sync(infos: List<DictionaryInfo>) {
        database.transaction { connection ->
            connection
                .prepareStatement(
                    "INSERT INTO dictionary_packs (id, kind, name, builtin, entry_count, byte_size, file_name, created_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE kind = VALUES(kind), " +
                        "name = VALUES(name), builtin = VALUES(builtin), entry_count = VALUES(entry_count), " +
                        "byte_size = VALUES(byte_size), file_name = VALUES(file_name)"
                )
                .use { ps ->
                    infos.forEach { info ->
                        ps.setString(1, info.id)
                        ps.setString(2, info.kind.id)
                        ps.setString(3, info.name.orEmpty())
                        ps.setBoolean(4, info.builtin)
                        ps.setInt(5, info.entryCount)
                        ps.setLong(6, info.bytes)
                        ps.setString(
                            7,
                            if (info.builtin) "builtin-${info.kind.id}.bin" else "${info.id}.bin",
                        )
                        ps.setLong(8, System.currentTimeMillis())
                        ps.addBatch()
                    }
                    ps.executeBatch()
                }
        }
    }

    fun delete(id: String) {
        database.withConnection { connection ->
            connection.prepareStatement("DELETE FROM dictionary_packs WHERE id = ?").use { ps ->
                ps.setString(1, id)
                ps.executeUpdate()
            }
        }
    }
}
