package com.yuzlyn.mdeditor.data.local

/**
 * 笔记的持久化形态（桌面版：MySQL 表 `notes`）。
 *
 * 字段与手机版 Room 的 `mdeditor_notes` 一一对应，方便两边对照；
 * 差别只在 `id`——手机版是 SAF 的 document uri，桌面版是相对于笔记根目录的相对路径。
 */
data class NoteEntity(
    val id: String,
    val title: String,
    val uriString: String,
    val content: String,
    val notebookTag: String,
    val lastModified: Long,
    val createdAt: Long,
    /** 这篇笔记自己的排版；null 表示沿用设定里的默认排版。 */
    val verticalLayout: Boolean? = null,
    /** 这篇笔记自己的书写辅助线（WritingGuide.id）；null 表示沿用设定里的默认。 */
    val writingGuide: String? = null,
    /** 这篇笔记自己的底纸（NoteBackground.id）；null 表示沿用设定里的默认。 */
    val backgroundPreset: String? = null,
    /** 这篇笔记自己的字色（NoteBackgroundInk.id）；null 表示沿用设定里的默认。 */
    val backgroundInk: String? = null,
    /** 这篇笔记自己的字体（FontStore 的档名或 SYSTEM）；null 表示沿用设定里的默认。 */
    val noteFont: String? = null,
    /** 来源文件类型（ImportFormat.id）；空字符串＝App 内新建。 */
    val sourceFormat: String = "",
    /** 来源文件路径；空字符串＝没有可回开的原始档。 */
    val sourceUri: String = ""
) {
    companion object {
        const val TABLE_NAME = "notes"
    }
}
