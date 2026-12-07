package com.yuzlyn.mdeditor.data

data class NoteModel(
    val id: String,
    val title: String,
    val uriString: String,
    val content: String,
    val notebookTag: String,
    val lastModified: Long,
    val createdAt: Long,
    /** 这篇笔记自己的排版（true 直排 / false 横排）；null 表示沿用设定里的默认排版。 */
    val verticalLayout: Boolean? = null,
    /** 这篇笔记自己的书写辅助线（WritingGuide.id）；null 表示沿用设定里的默认。 */
    val writingGuide: String? = null,
    /** 这篇笔记自己的底纸（NoteBackground.id）；null 表示沿用设定里的默认。 */
    val backgroundPreset: String? = null,
    /** 这篇笔记自己的字色（NoteBackgroundInk.id）；null 表示沿用设定里的默认。 */
    val backgroundInk: String? = null,
    /** 这篇笔记自己的字体（FontStore 的档名或 SYSTEM）；null 表示沿用设定里的默认。 */
    val noteFont: String? = null,
    /**
     * 只在文件夹扫描时使用：true 表示这次读档失败（不是文件本来就空），
     * 导入时要保留数据库里既有的内容，不能拿空字符串盖掉。
     */
    val contentUnavailable: Boolean = false,
    /**
     * 这篇笔记的来源文件类型（Word／PDF／EPUB…），存的是 [com.yuzlyn.mdeditor.data.importer.ImportFormat.id]。
     * 空字符串＝在 App 里新建的笔记。首页卡片用它显示徽章。
     */
    val sourceFormat: String = "",
    /**
     * 来源文件的 Uri（目前只有 PDF 会填）。
     * 导入时一并取得常驻读取权限，编辑页顶栏才有办法把原始 PDF 重新打开。
     */
    val sourceUri: String = ""
)
