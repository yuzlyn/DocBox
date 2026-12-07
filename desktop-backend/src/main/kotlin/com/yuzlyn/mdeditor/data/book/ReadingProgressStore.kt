package com.yuzlyn.mdeditor.data.book

import com.yuzlyn.docbox.desktop.db.ProgressStore
import java.security.MessageDigest

/** 上次读到哪里。 */
data class ReadingProgress(
    /** 章节序号（0 基）。 */
    val chapter: Int,
    /** 章内锚点；没有就靠 [fraction] 换算。 */
    val anchor: String?,
    /** 章内比例 0..1。翻页模式是“第几页 ÷ 总页数”，滚动模式是卷动距离。 */
    val fraction: Float,
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * 阅读进度的落地储存。
 *
 * 手机版用 SharedPreferences；桌面版改存 MySQL 的 `reading_progress`。
 * 键仍然不是文件路径——同一本书从不同入口打开（书库、最近开启、直接选档）
 * 都该接上进度，所以用“书名 + 作者 + 章数”的 SHA-1 前 20 位，
 * 这也让手机端既有的进度在日后迁移时仍然对得上。
 */
class ReadingProgressStore(private val store: ProgressStore) {

    fun keyOf(book: Book): String {
        val meta = book.metadata
        val raw = listOf(
            meta.title,
            meta.author.orEmpty(),
            book.chapterCount.toString()
        ).joinToString("|")
        val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(20)
    }

    fun load(key: String): ReadingProgress? = store.load(key)

    fun save(key: String, progress: ReadingProgress) {
        if (progress.chapter < 0) return
        store.save(key, progress, MAX_ENTRIES)
    }

    fun clear(key: String) = store.clear(key)

    private companion object {
        /** 只留最近 80 本，免得读过几百本就开始长灰。 */
        const val MAX_ENTRIES = 80
    }
}
