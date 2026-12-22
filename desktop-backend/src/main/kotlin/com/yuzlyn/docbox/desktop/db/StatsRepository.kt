package com.yuzlyn.docbox.desktop.db

import com.yuzlyn.mdeditor.data.stats.StatKind
import com.yuzlyn.mdeditor.data.stats.StatRow
import com.yuzlyn.mdeditor.data.stats.StatsDates
import com.yuzlyn.mdeditor.data.stats.StatsSnapshot
import java.sql.Date

/**
 * `stats_rows` 表：手机版 `reading_stats.log` 的 MySQL 形态。
 *
 * “同一天、同一对象、同一事件”仍然是一格（主键 `day + kind + object_key`）， 重复记录就累加，因此查询时的聚合逻辑可以完全复用 [StatsSnapshot]。
 */
class StatsRepository(private val database: Database) {

    fun record(
        kind: StatKind,
        key: String,
        name: String,
        value: Long = 1,
        day: String = StatsDates.today(),
    ) {
        if (key.isBlank() || value <= 0) return
        database.withConnection { connection ->
            connection
                .prepareStatement(
                    "INSERT INTO stats_rows (day, kind, object_key, name, value) VALUES (?, ?, ?, ?, ?) " +
                        "ON DUPLICATE KEY UPDATE value = value + VALUES(value), name = VALUES(name)"
                )
                .use { ps ->
                    ps.setDate(1, Date.valueOf(day))
                    ps.setString(2, kind.id)
                    ps.setString(3, key)
                    ps.setString(4, name)
                    ps.setLong(5, value)
                    ps.executeUpdate()
                }
        }
    }

    /** 读取区间内的所有格子（含头含尾）。 */
    fun rows(from: String, to: String): List<StatRow> =
        database.withConnection { connection ->
            connection
                .prepareStatement(
                    "SELECT day, kind, object_key, name, value FROM stats_rows " +
                        "WHERE day >= ? AND day <= ? ORDER BY day"
                )
                .use { ps ->
                    ps.setDate(1, Date.valueOf(from))
                    ps.setDate(2, Date.valueOf(to))
                    ps.executeQuery().use { rs ->
                        buildList {
                            while (rs.next()) {
                                val kind = StatKind.fromId(rs.getString("kind")) ?: continue
                                val value = rs.getLong("value")
                                if (value <= 0) continue
                                add(
                                    StatRow(
                                        day = rs.getDate("day").toLocalDate().toString(),
                                        kind = kind,
                                        key = rs.getString("object_key"),
                                        name = rs.getString("name"),
                                        value = value,
                                    )
                                )
                            }
                        }
                    }
                }
        }

    fun snapshot(from: String, to: String): StatsSnapshot =
        StatsSnapshot.fromRows(rows(from, to).asSequence())

    fun clear() {
        database.withConnection { connection ->
            connection.createStatement().use { it.executeUpdate("DELETE FROM stats_rows") }
        }
    }
}
