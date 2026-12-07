package com.yuzlyn.docbox.desktop.db

import com.yuzlyn.docbox.desktop.config.DatabaseConfig
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import java.io.Closeable
import java.sql.Connection
import java.sql.ResultSet

/**
 * MySQL 连接池 + 结构迁移。
 *
 * 手机版用 Room 管理 schema（版本 8）；桌面版是另一套规范化的表，
 * 由 `db/schema.sql` 一次建好幂等的结构，再用 `schema_version` 记录版本，
 * 后续要加字段时在这里追加迁移即可。
 */
class Database(config: DatabaseConfig) : Closeable {

    private val dataSource = HikariDataSource(
        HikariConfig().apply {
            jdbcUrl = config.url
            username = config.user
            password = config.password
            maximumPoolSize = 8
            minimumIdle = 1
            connectionTimeout = 10_000
            poolName = "docbox-desktop"
            addDataSourceProperty("cachePrepStmts", "true")
            addDataSourceProperty("prepStmtCacheSize", "256")
            addDataSourceProperty("prepStmtCacheSqlLimit", "2048")
        }
    )

    fun <T> withConnection(block: (Connection) -> T): T = dataSource.connection.use(block)

    fun <T> transaction(block: (Connection) -> T): T = withConnection { connection ->
        val previous = connection.autoCommit
        connection.autoCommit = false
        try {
            val result = block(connection)
            connection.commit()
            result
        } catch (t: Throwable) {
            runCatching { connection.rollback() }
            throw t
        } finally {
            runCatching { connection.autoCommit = previous }
        }
    }

    /** 建表 + 记录版本；重复调用是安全的。 */
    fun migrate() {
        val sql = javaClass.classLoader.getResourceAsStream("db/schema.sql")
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            ?: error("classpath 中缺少 db/schema.sql")

        val statements = sqlStatements(sql)
        transaction { connection ->
            connection.createStatement().use { statement ->
                statements.forEach(statement::execute)
            }
        }
        withConnection { connection ->
            val applied = connection.prepareStatement(
                "SELECT 1 FROM schema_version WHERE version = ?"
            ).use { ps ->
                ps.setInt(1, SCHEMA_VERSION)
                ps.executeQuery().use(ResultSet::next)
            }
            if (!applied) {
                connection.prepareStatement(
                    "INSERT INTO schema_version (version, applied_at) VALUES (?, ?)"
                ).use { ps ->
                    ps.setInt(1, SCHEMA_VERSION)
                    ps.setLong(2, System.currentTimeMillis())
                    ps.executeUpdate()
                }
            }
        }
    }

    override fun close() = dataSource.close()

    companion object {
        const val SCHEMA_VERSION = 1
    }
}

/**
 * 把 schema.sql 拆成单条语句。
 *
 * 只支持“`--` 独占一行”的注释写法（schema.sql 遵守这个约定），
 * 字符串常量里不出现分号，因此按分号切分是安全的。
 */
internal fun sqlStatements(sql: String): List<String> =
    sql.split(';')
        .map { chunk ->
            chunk.lines()
                .filterNot { it.trimStart().startsWith("--") }
                .joinToString("\n")
                .trim()
        }
        .filter { it.isNotEmpty() }
