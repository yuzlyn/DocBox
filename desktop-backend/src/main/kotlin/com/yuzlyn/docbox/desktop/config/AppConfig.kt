package com.yuzlyn.docbox.desktop.config

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.util.Properties
import java.util.UUID

data class DatabaseConfig(val url: String, val user: String, val password: String) {
    val embedded
        get() = url.startsWith("jdbc:h2:")

    companion object {
        fun embedded(directory: Path): DatabaseConfig {
            val file = directory.toAbsolutePath().normalize().resolve("docbox")
            require(';' !in file.toString()) { "Invalid database directory" }
            return DatabaseConfig(
                "jdbc:h2:file:$file;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=DAY,VALUE;DB_CLOSE_ON_EXIT=FALSE",
                "sa",
                "",
            )
        }
    }
}

/**
 * 桌面后端的运行配置。
 *
 * 读取顺序：环境变量 > `%APPDATA%\DocBox\config.properties` > 默认值。 默认把应用数据放在 `%LOCALAPPDATA%\DocBox`，笔记目录放在
 * `%USERPROFILE%\Documents\DocBox`， 两者分开是有意的：笔记是用户资产，应用数据可以随卸载清掉。
 */
data class AppConfig(
    val host: String,
    val port: Int,
    val dataDir: Path,
    val notesDir: Path,
    val database: DatabaseConfig,
) {
    private val selection
        get() = dataDir.resolve("notes-folder.txt")

    fun preferredNotesDir(): Path =
        runCatching { Path.of(Files.readString(selection)) }.getOrDefault(notesDir)

    // Resolve once per launch so that outstanding writes finish against their original folder.
    val activeNotesDir =
        preferredNotesDir().takeIf {
            Files.isDirectory(it) && Files.isReadable(it) && Files.isWritable(it)
        } ?: notesDir

    fun selectNotesDir(path: Path): Path {
        val target = path.toAbsolutePath().normalize()
        require(Files.isDirectory(target) && Files.isReadable(target) && Files.isWritable(target))
        val temp = Files.createTempFile(dataDir, "notes-folder-", ".tmp")
        try {
            Files.writeString(temp, target.toString())
            Files.move(
                temp,
                selection,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } finally {
            Files.deleteIfExists(temp)
        }
        return target
    }

    // Note IDs are relative paths. Never replay another folder's drafts over matching filenames.
    fun notesDatabase(): DatabaseConfig {
        if (activeNotesDir == notesDir) return database
        val id = UUID.nameUUIDFromBytes(activeNotesDir.toString().toByteArray())
        return DatabaseConfig.embedded(dataDir.resolve("note-indexes").resolve(id.toString()))
    }

    val booksDir: Path
        get() = dataDir.resolve("books")

    val fontsDir: Path
        get() = dataDir.resolve("fonts")

    val backgroundsDir: Path
        get() = dataDir.resolve("note_backgrounds")

    val dictionariesDir: Path
        get() = dataDir.resolve("dictionaries")

    val cacheDir: Path
        get() = dataDir.resolve("cache")

    val exportsDir: Path
        get() = dataDir.resolve("exports")

    val tempDir: Path
        get() = dataDir.resolve("tmp")

    fun ensureDirectories() {
        listOf(
                dataDir,
                booksDir,
                fontsDir,
                backgroundsDir,
                dictionariesDir,
                cacheDir,
                exportsDir,
                tempDir,
            )
            .forEach { Files.createDirectories(it) }
        Files.createDirectories(notesDir)
    }

    companion object {
        private const val DEFAULT_PORT = 8765

        fun load(): AppConfig {
            val file = configFile()
            val properties =
                Properties().apply {
                    if (Files.isRegularFile(file)) {
                        Files.newInputStream(file).use { load(it) }
                    }
                }

            val home = System.getProperty("user.home")
            val localAppData =
                System.getenv("LOCALAPPDATA") ?: Paths.get(home, "AppData", "Local").toString()

            val dataDir =
                Paths.get(
                    env("DOCBOX_DATA_DIR")
                        ?: properties.getProperty("paths.data")
                        ?: Paths.get(localAppData, "DocBox").toString()
                )
            val notesDir =
                Paths.get(
                    env("DOCBOX_NOTES_DIR")
                        ?: properties.getProperty("paths.notes")
                        ?: Paths.get(home, "Documents", "DocBox").toString()
                )

            val url = env("DOCBOX_DB_URL") ?: properties.getProperty("db.url")
            val managed = env("DOCBOX_DESKTOP_TOKEN") != null
            return AppConfig(
                host = env("DOCBOX_HOST") ?: properties.getProperty("server.host") ?: "127.0.0.1",
                port =
                    (env("DOCBOX_PORT") ?: properties.getProperty("server.port"))?.toIntOrNull()
                        ?: DEFAULT_PORT,
                dataDir = dataDir.toAbsolutePath().normalize(),
                notesDir = notesDir.toAbsolutePath().normalize(),
                database =
                    if (managed && url == null) DatabaseConfig.embedded(dataDir)
                    else
                        DatabaseConfig(
                            url =
                                url
                                    ?: "jdbc:mysql://127.0.0.1:3306/docbox" +
                                        "?useUnicode=true&characterEncoding=utf8&useSSL=false&allowPublicKeyRetrieval=true" +
                                        "&serverTimezone=Asia/Shanghai&zeroDateTimeBehavior=convertToNull",
                            user =
                                env("DOCBOX_DB_USER")
                                    ?: properties.getProperty("db.user")
                                    ?: "root",
                            password =
                                env("DOCBOX_DB_PASSWORD")
                                    ?: properties.getProperty("db.password")
                                    ?: "",
                        ),
            )
        }

        /** `%APPDATA%\DocBox\config.properties`；可用 `DOCBOX_CONFIG` 指向别的文件。 */
        fun configFile(): Path {
            val override = env("DOCBOX_CONFIG")
            if (!override.isNullOrBlank()) return Paths.get(override)
            val appData =
                System.getenv("APPDATA")
                    ?: Paths.get(System.getProperty("user.home"), "AppData", "Roaming").toString()
            return Paths.get(appData, "DocBox", "config.properties")
        }

        private fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }
    }
}
