package com.yuzlyn.mdeditor.data.repository

import com.yuzlyn.docbox.desktop.db.NoteStore
import com.yuzlyn.mdeditor.data.NoteModel
import com.yuzlyn.mdeditor.data.local.NoteDraftEntity
import com.yuzlyn.mdeditor.data.local.toDomain
import com.yuzlyn.mdeditor.data.local.toEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * 笔记仓库：手机版交给 Room，桌面版交给 [NoteStore]（MySQL）。
 *
 * 对外界面刻意保持与手机版一致，因此 [com.yuzlyn.mdeditor.data.NoteAutoSaver] 的状态机可以原样沿用。
 *
 * `notes` 是内存快照 + 主动刷新：桌面端写入都在后端完成，没有第二个程序 直接改数据库，不需要 Room 那种观察资料表的能力。
 */
class NoteRepository(private val store: NoteStore) {

    private val _notes = MutableStateFlow<List<NoteModel>>(emptyList())

    val notes: Flow<List<NoteModel>> = _notes

    suspend fun refresh(): List<NoteModel> =
        withContext(Dispatchers.IO) {
            val snapshot = store.all().map { it.toDomain() }
            _notes.value = snapshot
            snapshot
        }

    fun observeNote(noteId: String): Flow<NoteModel?> =
        _notes.map { list -> list.firstOrNull { it.id == noteId } }

    suspend fun getNote(noteId: String): NoteModel? =
        withContext(Dispatchers.IO) { store.get(noteId)?.toDomain() }

    /**
     * 把文件夹扫描结果并回数据库。
     *
     * 合并规则在 [NoteMerge]：逐篇判断谁比较新，读档失败时保留手上的内容， 不拿空字符串覆盖既有笔记。
     */
    suspend fun applyScan(scanned: List<NoteModel>): List<NoteModel> =
        withContext(Dispatchers.IO) {
            val saved = store.all().associateBy { it.id }
            val drafts = store.allDrafts().associateBy { it.noteId }
            val merged = NoteMerge.merge(scanned = scanned, saved = saved, drafts = drafts)
            store.replaceAll(merged)
            val snapshot = merged.map { it.toDomain() }
            _notes.value = snapshot
            snapshot
        }

    suspend fun setVerticalLayout(noteId: String, vertical: Boolean?) =
        withContext(Dispatchers.IO) { store.updateVerticalLayout(noteId, vertical) }

    suspend fun setWritingGuide(noteId: String, guide: String?) =
        withContext(Dispatchers.IO) { store.updateWritingGuide(noteId, guide) }

    suspend fun setBackgroundPreset(noteId: String, preset: String?) =
        withContext(Dispatchers.IO) { store.updateBackgroundPreset(noteId, preset) }

    suspend fun setBackgroundInk(noteId: String, ink: String?) =
        withContext(Dispatchers.IO) { store.updateBackgroundInk(noteId, ink) }

    suspend fun setNoteFont(noteId: String, font: String?) =
        withContext(Dispatchers.IO) { store.updateNoteFont(noteId, font) }

    suspend fun insert(note: NoteModel) =
        withContext(Dispatchers.IO) {
            store.insert(note.toEntity())
            upsertSnapshot(note)
        }

    suspend fun update(noteId: String, title: String, content: String, lastModified: Long) =
        withContext(Dispatchers.IO) {
            store.update(noteId, title, content, lastModified)
            _notes.value =
                _notes.value.map {
                    if (it.id == noteId)
                        it.copy(title = title, content = content, lastModified = lastModified)
                    else it
                }
        }

    suspend fun delete(noteId: String) =
        withContext(Dispatchers.IO) {
            store.delete(noteId)
            _notes.value = _notes.value.filterNot { it.id == noteId }
        }

    // ---- 自动保存草稿 ----------------------------------------------------

    suspend fun writeDraft(noteId: String, title: String, content: String) =
        withContext(Dispatchers.IO) {
            store.upsertDraft(
                NoteDraftEntity(
                    noteId = noteId,
                    title = title,
                    content = content,
                    updatedAt = System.currentTimeMillis(),
                )
            )
        }

    suspend fun getDraft(noteId: String): NoteDraftEntity? =
        withContext(Dispatchers.IO) { store.draft(noteId) }

    suspend fun allDrafts(): List<NoteDraftEntity> =
        withContext(Dispatchers.IO) { store.allDrafts() }

    suspend fun deleteDraft(noteId: String) =
        withContext(Dispatchers.IO) { store.deleteDraft(noteId) }

    suspend fun pruneDrafts(cutoff: Long) =
        withContext(Dispatchers.IO) { store.deleteDraftsOlderThan(cutoff) }

    /** 记下这篇笔记的原始档（目前用来回开 PDF 之类的来源文件）。 */
    suspend fun setSourceDocument(noteId: String, format: String, uri: String) =
        withContext(Dispatchers.IO) { store.setSourceDocument(noteId, format, uri) }

    /** 启动自检：把已经读不到的来源路径清掉。 文件被删、被移走时，顶栏那颗“开启原始档”就会变成一颗按了必然失败的按钮。 */
    suspend fun pruneSourceUris(valid: Set<String>) =
        withContext(Dispatchers.IO) {
            if (valid.isEmpty()) store.clearAllSourceUris()
            else store.clearSourceUrisNotIn(valid.toList())
        }

    private fun upsertSnapshot(note: NoteModel) {
        val current = _notes.value
        _notes.value =
            if (current.any { it.id == note.id }) {
                current.map { if (it.id == note.id) note else it }
            } else {
                (current + note).sortedByDescending { it.lastModified }
            }
    }
}
