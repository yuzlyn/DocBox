package com.yuzlyn.mdeditor.data.repository

import com.yuzlyn.mdeditor.data.NoteModel
import com.yuzlyn.mdeditor.data.local.NoteDraftEntity
import com.yuzlyn.mdeditor.data.local.NoteEntity
import com.yuzlyn.mdeditor.data.local.toEntity

/**
 * 文件夹扫描结果与数据库的合并规则。
 *
 * 这里是“内容会不会消失”的最后一道关卡，所以抽成不碰 IO 的纯函数， 由单元测试一条一条守住：
 * 1. 全新文件：读得到才纳入，读不到就等下次扫描。
 * 2. 草稿与数据库：取时间较新的那一份。
 * 3. 这次读档失败：一律保留手上的内容，不能拿空字符串盖。
 * 4. 文件明显较新：视为在别的 App 改过，以文件为准，但标题／排版／建立时间沿用数据库。
 * 5. 文件不见了：没有草稿才移除，有草稿就留下来，免得内容跟着文件一起消失。
 */
internal object NoteMerge {

    /** 文件 mtime 多半只有秒级精度，比对时放宽一秒。 */
    const val MTIME_GRACE_MS = 1_000L

    fun merge(
        scanned: List<NoteModel>,
        saved: Map<String, NoteEntity>,
        drafts: Map<String, NoteDraftEntity>,
    ): List<NoteEntity> {
        val merged = mutableListOf<NoteEntity>()
        val scannedIds = scanned.mapTo(mutableSetOf()) { it.id }

        scanned.forEach { note ->
            val previous = saved[note.id]
            val draft = drafts[note.id]

            // 全新文件：读不到就别建一笔空笔记，下次扫描再说。
            if (previous == null && draft == null) {
                if (!note.contentUnavailable) merged.add(note.toEntity())
                return@forEach
            }

            val draftIsNewer = draft != null && draft.updatedAt >= (previous?.lastModified ?: 0L)
            val baseTitle =
                if (draftIsNewer) {
                    draft?.title ?: note.title
                } else {
                    previous?.title ?: note.title
                }
            val baseContent =
                if (draftIsNewer) {
                    draft?.content ?: note.content
                } else {
                    previous?.content ?: note.content
                }
            val baseUpdatedAt =
                if (draftIsNewer) {
                    draft?.updatedAt ?: note.lastModified
                } else {
                    previous?.lastModified ?: note.lastModified
                }

            val fileIsNewer =
                !note.contentUnavailable &&
                    note.content != baseContent &&
                    note.lastModified > baseUpdatedAt - MTIME_GRACE_MS

            // 来源格式只存在数据库里（档名永远是 .md），扫描时要从旧资料接回来，
            // 否则每次启动、每次换文件夹，卡片上的 Word/PDF 徽章都会掉。
            val entity =
                if (fileIsNewer) {
                    note.copy(
                        title = baseTitle,
                        createdAt = previous?.createdAt ?: note.createdAt,
                        verticalLayout = previous?.verticalLayout,
                        writingGuide = previous?.writingGuide,
                        backgroundPreset = previous?.backgroundPreset,
                        backgroundInk = previous?.backgroundInk,
                        noteFont = previous?.noteFont,
                        sourceFormat = previous?.sourceFormat ?: "",
                        sourceUri = previous?.sourceUri ?: "",
                    )
                } else {
                    note.copy(
                        title = baseTitle,
                        content = baseContent,
                        lastModified = baseUpdatedAt,
                        createdAt = previous?.createdAt ?: note.createdAt,
                        verticalLayout = previous?.verticalLayout,
                        writingGuide = previous?.writingGuide,
                        backgroundPreset = previous?.backgroundPreset,
                        backgroundInk = previous?.backgroundInk,
                        noteFont = previous?.noteFont,
                        sourceFormat = previous?.sourceFormat ?: "",
                        sourceUri = previous?.sourceUri ?: "",
                    )
                }
            merged.add(entity.toEntity())
        }

        // 数据库有、这次扫描没看到：文件被外部删掉就一起移除，
        // 但还有草稿的留下来，免得内容跟着文件一起消失。
        saved.values.forEach { entity ->
            if (entity.id !in scannedIds && drafts.containsKey(entity.id)) {
                merged.add(entity)
            }
        }

        return merged
    }
}
