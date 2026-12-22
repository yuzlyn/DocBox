package com.yuzlyn.mdeditor.data.stats

import com.yuzlyn.docbox.desktop.db.StatsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/**
 * 统计纪录的落盘端（桌面版：MySQL `stats_rows`）。
 *
 * 手机版为了避免频繁整档重写，用追加式文字档 + 启动时压实； 桌面版直接把“一天一格”交给 MySQL 的主键与累加，写入次数不再是问题， 但对外仍然暴露同一份不可变快照
 * [StatsSnapshot]，统计页的聚合逻辑完全共用。
 */
class StatsStore(private val repository: StatsRepository) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _snapshot = MutableStateFlow(StatsSnapshot())
    val snapshot: StateFlow<StatsSnapshot> = _snapshot.asStateFlow()

    /** 记一笔。[key] 要跨天稳定（书用书名+作者摘要、文件用笔记 id）， 排行榜才合得起来。呼叫端负责先看设定里有没有允许记录。 */
    fun record(kind: StatKind, key: String, name: String, value: Long = 1) {
        if (key.isBlank() || value <= 0) return
        scope.launch {
            runCatching {
                    repository.record(kind, key, name, value)
                    reloadLocked()
                }
                .onFailure { log.error("[StatsStore] 記統計失敗", it) }
        }
    }

    /** 立刻重新读取（离开阅读器或关闭应用前呼叫）。 */
    fun flushNow() {
        scope.launch {
            runCatching { reloadLocked() }.onFailure { log.error("[StatsStore] 刷新統計失敗", it) }
        }
    }

    /** 清空全部纪录。设定页的“清除统计”用。 */
    fun clear() {
        scope.launch {
            runCatching {
                    repository.clear()
                    _snapshot.value = StatsSnapshot()
                }
                .onFailure { log.error("[StatsStore] 清除統計失敗", it) }
        }
    }

    /** 读取指定区间的快照（统计页可以用任意年份）。 */
    suspend fun load(from: String, to: String): StatsSnapshot =
        runCatching { repository.snapshot(from, to) }
            .onFailure { log.error("[StatsStore] 讀取統計失敗", it) }
            .getOrDefault(StatsSnapshot())

    suspend fun reload() = reloadLocked()

    private suspend fun reloadLocked() {
        _snapshot.value = load(StatsDates.daysAgo(WINDOW_DAYS), StatsDates.today())
    }

    private companion object {
        /** 首页统计默认看一年；热力图再往前留一点余量。 */
        const val WINDOW_DAYS = 400L
        val log = LoggerFactory.getLogger(StatsStore::class.java)
    }
}
