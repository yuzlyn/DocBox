package com.yuzlyn.mdeditor.data

import com.yuzlyn.mdeditor.data.repository.NoteRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.slf4j.LoggerFactory

/** 单篇笔记目前的保存状态，给编辑器显示用。 */
enum class NoteSaveState {
    /** 没有未保存的改动。 */
    IDLE,

    /** 刚改完，还在防抖窗口内。 */
    PENDING,

    /** 正在写入文件。 */
    SAVING,

    /** 已写回 `.md` 档。 */
    SAVED,

    /** 写档失败（草稿已保留，下次会重试）。 */
    FAILED,
}

/**
 * 笔记自动保存引擎。
 *
 * 三条防线，任何一条成立内容都不会掉：
 * 1. **防抖写草稿**：停止输入 400ms 就把整篇内容写进 Room 的草稿表，成本极低、不会漏。
 * 2. **空闲／定时落盘**：停手 1.2s 或持续输入每 5s，把草稿写回 `.md` 档并更新数据库。
 * 3. **强制落盘**：切到背景、返回、离开编辑器、页面销毁时立即写一次。
 *
 * 写档一律“先写数据库、再写文件”：文件写失败时数据库与草稿都还有内容， 下次启动会重试，不会出现“文件旧、数据库新、扫描时被旧档盖掉”。
 */
class NoteAutoSaver(private val repository: NoteRepository, private val files: FsNoteDataSource) {

    private data class PendingEdit(val title: String, val content: String, val revision: Long)

    private val lock = Any()
    private val writeMutex = Mutex()

    private val pending = mutableMapOf<String, PendingEdit>()
    private val draftJobs = mutableMapOf<String, Job>()
    private val flushJobs = mutableMapOf<String, Job>()
    private val fileDirty = mutableSetOf<String>()
    private val failures = mutableMapOf<String, Int>()

    /** 每篇笔记最后一次确认写入的 (标题, 内容)，用来滤掉“只是移动游标”的伪改动。 */
    private val lastCommitted = mutableMapOf<String, Pair<String, String>>()

    /** 每篇笔记最后一次写草稿的时间，用来做草稿节流。 */
    private val lastDraftWrittenAt = mutableMapOf<String, Long>()

    /** 每篇笔记最后一次尝试落盘的时间，持续输入时靠它做定时兜底。 */
    private val lastFlushedAt = mutableMapOf<String, Long>()

    private var revisionCounter = 0L
    private var tickerRunning = false

    private val _states = MutableStateFlow<Map<String, NoteSaveState>>(emptyMap())
    val states: StateFlow<Map<String, NoteSaveState>> = _states.asStateFlow()

    private val _recovered = MutableStateFlow<Set<String>>(emptySet())
    val recovered: StateFlow<Set<String>> = _recovered.asStateFlow()

    /** 每次输入都呼叫；内部只做状态记录与排程，不会同步写盘。 */
    fun onEdit(noteId: String, title: String, content: String) {
        val snapshot =
            synchronized(lock) {
                // TextFieldValue 连游标一起回报，选取范围变动也会走到这里；
                // 文字真的没变就不要排程，免得只是点一下就把笔记重写一遍。
                if (lastCommitted[noteId] == title to content) return
                val current = pending[noteId]
                if (current != null && current.title == title && current.content == content) return
                val next =
                    PendingEdit(title = title, content = content, revision = ++revisionCounter)
                pending[noteId] = next
                next
            }
        publish(noteId, NoteSaveState.PENDING)
        scheduleDraft(noteId, snapshot.revision)
        scheduleFlush(noteId)
        ensureTicker()
    }

    /** 编辑器载入完成时登记目前内容；之后只有文字真的变了才会排程保存。 */
    fun markLoaded(noteId: String, title: String, content: String) {
        synchronized(lock) { if (pending[noteId] == null) lastCommitted[noteId] = title to content }
        // 重新打开一篇笔记时先回到“没有改动”，让标题先露出来；
        // 只有真的存过／存失败，顶栏才换成状态字样。失败状态保留，不要盖掉警告。
        _states.update { current ->
            if (current[noteId] == NoteSaveState.SAVED) {
                current + (noteId to NoteSaveState.IDLE)
            } else {
                current
            }
        }
    }

    /** 立即排一次落盘（不等待结果），给返回、切背景、页面销毁用。 */
    fun flush(noteId: String) {
        val hasPending = synchronized(lock) { pending.containsKey(noteId) }
        if (!hasPending) return
        scope.launch { flushInternal(noteId) }
    }

    /** 等待落盘完成；活动结束前想确保写完时用。 */
    suspend fun flushAndWait(noteId: String) = flushInternal(noteId)

    /** 笔记被删除时呼叫：丢掉未保存内容，避免已删的笔记又被写回来。 */
    fun discard(noteId: String) {
        synchronized(lock) {
            pending.remove(noteId)
            draftJobs.remove(noteId)?.cancel()
            flushJobs.remove(noteId)?.cancel()
            fileDirty.remove(noteId)
            failures.remove(noteId)
            lastCommitted.remove(noteId)
            lastDraftWrittenAt.remove(noteId)
            lastFlushedAt.remove(noteId)
        }
        _states.update { it - noteId }
        _recovered.update { it - noteId }
    }

    /** 用户已看到“草稿已还原”提示。 */
    fun acknowledgeRecovery(noteId: String) {
        _recovered.update { it - noteId }
    }

    /**
     * 启动时把上次没写完的草稿补写回文件。
     *
     * 草稿存在代表“上次离开前没能成功写档”，所以这里无条件再写一次， 即使数据库内容看起来一样（很可能只是数据库写成功了、文件没写进去）。
     */
    suspend fun recoverPendingDrafts() {
        val drafts =
            runCatching { repository.allDrafts() }
                .onFailure { log.error("[NoteAutoSaver] 讀取草稿失敗", it) }
                .getOrDefault(emptyList())
        if (drafts.isEmpty()) return

        val now = System.currentTimeMillis()
        runCatching { repository.pruneDrafts(now - DRAFT_TTL_MS) }

        val restored = mutableSetOf<String>()
        val failed = mutableSetOf<String>()
        drafts.forEach { draft ->
            if (draft.updatedAt < now - DRAFT_TTL_MS) return@forEach
            writeMutex.withLock {
                val note = runCatching { repository.getNote(draft.noteId) }.getOrNull()
                if (note == null) {
                    // 笔记已经不在清单里（可能被外部删除）；草稿留着，不主动清掉内容。
                    return@withLock
                }
                // 数据库可能比草稿还新（写完数据库就断电），那就以数据库为准；
                // 反过来若草稿比较新，代表文件还没写成功，草稿才是最新内容。
                val dbIsNewer = note.lastModified > draft.updatedAt
                val title = if (dbIsNewer) note.title else draft.title
                val content = if (dbIsNewer) note.content else draft.content

                val wrote =
                    runCatching { files.writeContent(note.uriString, content) }.getOrDefault(false)
                if (wrote) {
                    runCatching { repository.deleteDraft(draft.noteId) }
                } else {
                    failed.add(draft.noteId)
                }
                // 不论文件写不写得回去，数据库都要有这分内容，编辑器打开时才看得到。
                runCatching {
                    repository.update(
                        draft.noteId,
                        title,
                        content,
                        if (wrote) System.currentTimeMillis() else draft.updatedAt,
                    )
                }
                restored.add(draft.noteId)
                synchronized(lock) { lastCommitted[draft.noteId] = title to content }
            }
        }

        if (restored.isNotEmpty()) {
            log.debug("[NoteAutoSaver] 已還原 ${restored.size} 篇草稿")
            _recovered.update { it + restored }
            _states.update { current ->
                current +
                    restored.associateWith { noteId ->
                        if (noteId in failed) NoteSaveState.FAILED else NoteSaveState.SAVED
                    }
            }
        }
    }

    // ---- 内部 -----------------------------------------------------------

    /**
     * 草稿节流：两次写入至少间隔 [DRAFT_DEBOUNCE_MS]。
     *
     * 单纯的防抖在“一直打字停不下来”时永远等不到写入时机，所以这里改成 “距离上次写入满 400ms 就补一次”，最坏情况也只丢掉最后 400ms 的字。
     */
    private fun scheduleDraft(noteId: String, revision: Long) {
        synchronized(lock) { draftJobs.remove(noteId)?.cancel() }
        val wait =
            synchronized(lock) {
                val dueAt = (lastDraftWrittenAt[noteId] ?: 0L) + DRAFT_DEBOUNCE_MS
                (dueAt - System.currentTimeMillis()).coerceAtLeast(0L)
            }
        val job =
            scope.launch {
                if (wait > 0) delay(wait)
                val snapshot = synchronized(lock) { pending[noteId] } ?: return@launch
                if (snapshot.revision != revision) return@launch
                runCatching { repository.writeDraft(noteId, snapshot.title, snapshot.content) }
                    .onFailure { log.error("[NoteAutoSaver] 草稿寫入失敗: $noteId", it) }
                synchronized(lock) { lastDraftWrittenAt[noteId] = System.currentTimeMillis() }
            }
        synchronized(lock) { draftJobs[noteId] = job }
    }

    private fun scheduleFlush(noteId: String) {
        synchronized(lock) { flushJobs.remove(noteId)?.cancel() }
        val job =
            scope.launch {
                delay(IDLE_FLUSH_MS)
                flushInternal(noteId)
            }
        synchronized(lock) { flushJobs[noteId] = job }
    }

    /** 持续输入时（防抖永远等不到）由这个循环每 [PERIODIC_FLUSH_MS] 落盘一次； 没有待写内容就自动结束，不会常驻。 */
    private fun ensureTicker() {
        synchronized(lock) {
            if (tickerRunning) return
            tickerRunning = true
        }
        scope.launch {
            try {
                while (true) {
                    delay(PERIODIC_FLUSH_MS)
                    val due =
                        synchronized(lock) {
                            if (pending.isEmpty()) {
                                null
                            } else {
                                // 用“上次落盘时间”而不是“最后编辑时间”判断：
                                // 一直打字时最后编辑时间会不停往后跑，永远等不到落盘时机。
                                val now = System.currentTimeMillis()
                                pending.keys.filter { noteId ->
                                    now - (lastFlushedAt[noteId] ?: 0L) >= PERIODIC_FLUSH_MS
                                }
                            }
                        } ?: return@launch
                    due.forEach { flushInternal(it) }
                }
            } finally {
                synchronized(lock) { tickerRunning = false }
            }
        }
    }

    private suspend fun flushInternal(noteId: String) {
        if (synchronized(lock) { pending[noteId] } == null) return

        writeMutex.withLock {
            val snapshot = synchronized(lock) { pending[noteId] } ?: return@withLock
            publish(noteId, NoteSaveState.SAVING)

            val note = runCatching { repository.getNote(noteId) }.getOrNull()
            if (note == null) {
                // 笔记已被删除或还没导入：丢掉这分内容，避免写回已删的文件。
                synchronized(lock) { pending.remove(noteId) }
                publish(noteId, NoteSaveState.IDLE)
                return@withLock
            }

            val now = System.currentTimeMillis()
            synchronized(lock) { lastFlushedAt[noteId] = now }
            // 数据库先写：即使接着文件写失败，内容也还在，重启后扫描不会拿旧档盖掉。
            runCatching { repository.update(noteId, snapshot.title, snapshot.content, now) }
                .onFailure { log.error("[NoteAutoSaver] 資料庫寫入失敗: $noteId", it) }

            val needsFileWrite =
                synchronized(lock) { noteId in fileDirty } || note.content != snapshot.content
            val fileOk =
                if (needsFileWrite) {
                    runCatching { files.writeContent(note.uriString, snapshot.content) }
                        .getOrDefault(false)
                } else {
                    true
                }

            if (fileOk) {
                synchronized(lock) {
                    fileDirty.remove(noteId)
                    failures.remove(noteId)
                    lastCommitted[noteId] = snapshot.title to snapshot.content
                }
                runCatching { repository.deleteDraft(noteId) }
                    .onFailure { log.error("[NoteAutoSaver] 刪除草稿失敗: $noteId", it) }
                val stillDirty =
                    synchronized(lock) {
                        if (pending[noteId]?.revision == snapshot.revision) {
                            pending.remove(noteId)
                            false
                        } else {
                            // 写盘期间又打了字：这批算存好了，但画面上还有更新的内容待写。
                            pending.containsKey(noteId)
                        }
                    }
                publish(noteId, if (stillDirty) NoteSaveState.PENDING else NoteSaveState.SAVED)
            } else {
                // 文件写不回去：草稿留着，数据库也已经是新的，等下一轮或下次启动重试。
                runCatching { repository.writeDraft(noteId, snapshot.title, snapshot.content) }
                val attempts =
                    synchronized(lock) {
                        fileDirty.add(noteId)
                        val next = (failures[noteId] ?: 0) + 1
                        failures[noteId] = next
                        if (next >= MAX_FILE_RETRIES) pending.remove(noteId)
                        next
                    }
                log.error(
                    "[NoteAutoSaver] 檔案寫入失敗 ({} / {}): {}",
                    attempts,
                    MAX_FILE_RETRIES,
                    note.uriString,
                )
                publish(noteId, NoteSaveState.FAILED)
            }
        }
    }

    private fun publish(noteId: String, state: NoteSaveState) {
        _states.update { current ->
            if (current[noteId] == state) current else current + (noteId to state)
        }
    }

    companion object {
        private val log = LoggerFactory.getLogger(NoteAutoSaver::class.java)

        private const val TAG = "MDEditor_Debug"

        /** 停止输入多久后把内容写进草稿表。 */
        private const val DRAFT_DEBOUNCE_MS = 400L

        /** 停止输入多久后把草稿落盘成 `.md` 档。 */
        private const val IDLE_FLUSH_MS = 1_200L

        /** 持续输入时，最久每隔这么久落盘一次。 */
        private const val PERIODIC_FLUSH_MS = 5_000L

        /** 文件连续写失败几次后不再自动重试（草稿仍保留，下次启动再试）。 */
        private const val MAX_FILE_RETRIES = 5

        /** 草稿保留天数；更旧的草稿在启动时清掉。 */
        private const val DRAFT_TTL_MS = 7L * 24 * 60 * 60 * 1000

        /**
         * 写入用的 Process 级 Scope：离开编辑器或 Activity 被回收后，已经排队的 落盘仍会完成，不会因为 viewModelScope 被取消而写到一半断掉。
         */
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
