package com.yuzlyn.docbox.desktop

import com.yuzlyn.docbox.desktop.config.AppConfig
import com.yuzlyn.docbox.desktop.http.ApiServer
import java.util.concurrent.CountDownLatch
import kotlin.system.exitProcess

/**
 * 桌面后端的入口。
 *
 * 启动顺序：读配置 → 连数据库并建表 → 扫描笔记目录 / 恢复草稿 → 起本地 HTTP 服务。 数据库连不上时直接退出并打印排查提示，而不是起一个“所有接口都 500”的服务。
 */
fun main() {
    val config = AppConfig.load()
    val app =
        try {
            DocBoxApp(config).also { it.bootstrap() }
        } catch (e: Throwable) {
            System.err.println("DocBox desktop backend 启动失败：${e.message}")
            if (config.database.embedded) {
                e.printStackTrace()
                exitProcess(1)
            }
            System.err.println()
            System.err.println("请确认：")
            System.err.println("  1. 本机 MySQL 已启动（默认 127.0.0.1:3306）")
            System.err.println("  2. 已创建数据库 docbox：CREATE DATABASE docbox CHARACTER SET utf8mb4;")
            System.err.println("  3. 连接参数正确：DOCBOX_DB_URL / DOCBOX_DB_USER / DOCBOX_DB_PASSWORD")
            System.err.println(
                "     或写入 %APPDATA%\\DocBox\\config.properties（见 config/application.example.properties）"
            )
            e.printStackTrace()
            exitProcess(1)
        }

    val server = ApiServer(app, config)
    server.start()

    println("DocBox desktop backend 已启动：http://${config.host}:${server.port}")
    println("笔记目录：${config.activeNotesDir}")
    println("数据目录：${config.dataDir}")

    Runtime.getRuntime()
        .addShutdownHook(
            Thread {
                runCatching { server.stop() }
                runCatching { app.close() }
            }
        )

    if (System.getenv("DOCBOX_DESKTOP_TOKEN") != null) {
        println("DOCBOX_READY=${server.port}")
        System.out.flush()
        System.`in`.read()
        exitProcess(0)
    }
    CountDownLatch(1).await()
}
