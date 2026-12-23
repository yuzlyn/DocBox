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
 * 手机版用 Room 管理 schema（版本 8）；桌面版是另一套规范化的表， 由 `db/schema.sql` 一次建好幂等的结构，再用 `schema_version` 记录版本，
 * 后续要加字段时在这里追加迁移即可。
 */
class Database(config: DatabaseConfig) : Closeable {

    private val embedded = config.embedded

    private val dataSource =
        HikariDataSource(
            HikariConfig().apply {
                jdbcUrl = config.url
                username = config.user
                password = config.password
                maximumPoolSize = 8
                minimumIdle = 1
                connectionTimeout = 10_000
                poolName = "docbox-desktop"
                if (!embedded) {
                    addDataSourceProperty("cachePrepStmts", "true")
                    addDataSourceProperty("prepStmtCacheSize", "256")
                    addDataSourceProperty("prepStmtCacheSqlLimit", "2048")
                }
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
        val sql =
            javaClass.classLoader
                .getResourceAsStream("db/schema.sql")
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() } ?: error("classpath 中缺少 db/schema.sql")

        val statements =
            sqlStatements(
                if (embedded)
                    sql.replace("path(191)", "path")
                        .replace("UNIX_TIMESTAMP() * 1000", "UNIX_TIMESTAMP() * 1000.0")
                else sql
            )
        transaction { connection ->
            connection.createStatement().use { statement -> statements.forEach(statement::execute) }
        }
        withConnection { connection ->
            val applied =
                connection.prepareStatement("SELECT 1 FROM schema_version WHERE version = ?").use {
                    ps ->
                    ps.setInt(1, SCHEMA_VERSION)
                    ps.executeQuery().use(ResultSet::next)
                }
            if (!applied) {
                connection.createStatement().use { statement ->
                    val existing =
                        statement.executeQuery("SELECT * FROM app_settings WHERE 1 = 0").use { rows
                            ->
                            val metadata = rows.metaData
                            (1..metadata.columnCount)
                                .map { metadata.getColumnName(it).lowercase() }
                                .toSet()
                        }
                    val columns =
                        mapOf(
                            "pdf_mode" to "VARCHAR(16) NOT NULL DEFAULT 'paged'",
                            "pdf_margin" to "INT NOT NULL DEFAULT 20",
                            "pdf_right_to_left" to "TINYINT(1) NOT NULL DEFAULT 0",
                            "cover_style" to "VARCHAR(16) NOT NULL DEFAULT 'fit'",
                            "caret_shape" to "VARCHAR(16) NOT NULL DEFAULT 'BAR'",
                            "caret_blink" to "TINYINT(1) NOT NULL DEFAULT 1",
                            "caret_duration" to "INT NOT NULL DEFAULT 90",
                        )
                    for ((name, type) in columns) {
                        if (name !in existing)
                            statement.execute("ALTER TABLE app_settings ADD COLUMN $name $type")
                    }
                }
                connection
                    .prepareStatement(
                        "INSERT INTO schema_version (version, applied_at) VALUES (?, ?)"
                    )
                    .use { ps ->
                        ps.setInt(1, SCHEMA_VERSION)
                        ps.setLong(2, System.currentTimeMillis())
                        ps.executeUpdate()
                    }
            }
        }
    }

    override fun close() = dataSource.close()

    companion object {
        const val SCHEMA_VERSION = 4
    }
}

/**
 * 把 schema.sql 拆成单条语句。
 *
 * 除了普通建表语句，还要兼容课程实验里常见的视图、触发器和存储过程：
 * - `--`、`#` 行注释与斜杠星号块注释不参与分句；
 * - 单引号/双引号/反引号内的分号、注释符号原样保留；
 * - 支持 mysql 客户端的 `DELIMITER $$` 指令；
 * - 没有写 DELIMITER 时，按 `BEGIN/CASE ... END` 嵌套识别存储程序体， 不会把程序体内部的 `;` 误当成分句符。
 */
internal fun sqlStatements(sql: String): List<String> {
    val statements = mutableListOf<String>()
    val current = StringBuilder()
    var delimiter = ";"
    var depth = 0
    var i = 0
    var lineStart = true

    fun flush() {
        val text = current.toString().trim()
        if (text.isNotEmpty()) statements += text
        current.clear()
        depth = 0
    }

    while (i < sql.length) {
        // DELIMITER 指令必须独占一行，且只出现在两条语句之间
        if (lineStart && current.isBlank()) {
            val lineEnd = sql.indexOf('\n', i).let { if (it < 0) sql.length else it }
            val line = sql.substring(i, lineEnd)
            val directive = DELIMITER_LINE.matchEntire(line)
            if (directive != null) {
                delimiter = directive.groupValues[1]
                current.clear()
                i = if (lineEnd < sql.length) lineEnd + 1 else lineEnd
                lineStart = true
                continue
            }
        }
        val c = sql[i]

        // 行注释：-- 或 #（引号内不会走到这里）
        if (
            (c == '-' &&
                i + 1 < sql.length &&
                sql[i + 1] == '-' &&
                (i + 2 >= sql.length || sql[i + 2].isWhitespace())) || c == '#'
        ) {
            while (i < sql.length && sql[i] != '\n') i++
            continue
        }

        // 块注释
        if (c == '/' && i + 1 < sql.length && sql[i + 1] == '*') {
            val end = sql.indexOf("*/", i + 2)
            i = if (end < 0) sql.length else end + 2
            continue
        }

        // 自定义分隔符（例如 DELIMITER $$）
        if (delimiter != ";" && sql.startsWith(delimiter, i)) {
            flush()
            i += delimiter.length
            lineStart = false
            continue
        }

        // 引号内的内容原样保留，不参与分句；支持反斜线与连续引号转义
        if (c == '\'' || c == '"' || c == '`') {
            val quote = c
            current.append(c)
            i++
            while (i < sql.length) {
                val ch = sql[i]
                current.append(ch)
                i++
                if (ch == '\\' && quote != '`' && i < sql.length) {
                    current.append(sql[i])
                    i++
                    continue
                }
                if (ch == quote) {
                    if (i < sql.length && sql[i] == quote) {
                        current.append(sql[i])
                        i++
                        continue
                    }
                    break
                }
            }
            lineStart = false
            continue
        }

        // 默认分号：只有在存储程序体之外才分句
        if (c == ';' && delimiter == ";" && depth == 0) {
            flush()
            i++
            lineStart = false
            continue
        }

        // 追踪 BEGIN / CASE ... END，允许触发器、存储过程不写 DELIMITER
        if (c.isLetter() || c == '_') {
            val start = i
            while (i < sql.length && (sql[i].isLetterOrDigit() || sql[i] == '_')) i++
            val word = sql.substring(start, i)
            current.append(word)
            when (word.uppercase()) {
                "BEGIN",
                "CASE" -> depth++
                "END" -> {
                    val next = nextSqlWord(sql, i).uppercase()
                    // END IF / END LOOP / END WHILE / END REPEAT 结束的是控制结构，不是 BEGIN/CASE 块
                    if (next !in NON_BLOCK_END) depth = (depth - 1).coerceAtLeast(0)
                    if (next == "CASE") {
                        // 跳过 END CASE 的 CASE，避免被主循环再算一次 CASE
                        while (i < sql.length && sql[i].isWhitespace()) {
                            current.append(sql[i])
                            i++
                        }
                        val wordStart = i
                        while (i < sql.length && (sql[i].isLetterOrDigit() || sql[i] == '_')) i++
                        current.append(sql.substring(wordStart, i))
                    }
                }
            }
            lineStart = false
            continue
        }

        if (c == '\n') lineStart = true else lineStart = false
        current.append(c)
        i++
    }
    flush()
    return statements
}

private val DELIMITER_LINE = Regex("""^\s*DELIMITER\s+(\S+)\s*$""", RegexOption.IGNORE_CASE)
private val NON_BLOCK_END = setOf("IF", "LOOP", "WHILE", "REPEAT")

/** 读取 [pos] 之后的下一个单词（跳过空白），用于判断 `END` 后面跟的是结构名还是另一个词。 */
private fun nextSqlWord(sql: String, pos: Int): String {
    var i = pos
    while (i < sql.length && sql[i].isWhitespace()) i++
    val start = i
    while (i < sql.length && (sql[i].isLetterOrDigit() || sql[i] == '_')) i++
    return sql.substring(start, i)
}
