package com.yuzlyn.mdeditor.data.local

/**
 * 编辑中、还没成功写回 `.md` 档的草稿（桌面版：MySQL 表 `note_drafts`）。
 *
 * 只要文件还没落盘，这笔资料就留着；下次启动时 NoteAutoSaver
 * 会把它写回文件并删除。用途与手机版相同：
 * 1. 打字打到一半行程被砍掉 → 重新打开还在。
 * 2. 文件写入失败（磁盘满、权限）→ 内容不会只剩在内存里。
 * 3. 写到一半断电被截断 → 草稿会再写一次，盖掉坏掉的文件。
 */
data class NoteDraftEntity(
    val noteId: String,
    val title: String,
    val content: String,
    val updatedAt: Long
) {
    companion object {
        const val TABLE_NAME = "note_drafts"
    }
}
