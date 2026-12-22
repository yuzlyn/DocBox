package com.yuzlyn.mdeditor.data.export

import com.yuzlyn.mdeditor.data.settings.WritingGuide
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** 导出结果；[truncated] 只有图片会用到（内容太长被截断）。 */
class ExportResult(val bytes: ByteArray, val truncated: Boolean = false)

/**
 * 把当前笔记转成各种格式。
 *
 * 桌面版后端只负责 **Markdown / 纯文字 / Word** 三种“内容型”格式： 三者都只碰字符串与 ZIP，没有图形依赖，输出与手机版逐字节一致。
 *
 * PDF 与 PNG 需要排版引擎（手机版是 Canvas 手绘稿纸），属于前端渲染的范畴， 因此这里明确拒绝，而不是产出一份和编辑器所见不一致的文件。
 */
class NoteExportManager {

    fun build(
        title: String,
        body: String,
        format: NoteExportFormat,
        /** 名片（含位置、字段、头像）；null 表示不附名片。 */
        card: ExportCard?,
        guide: WritingGuide = WritingGuide.NONE,
        vertical: Boolean = false,
    ): ExportResult =
        when (format) {
            NoteExportFormat.MARKDOWN ->
                ExportResult(buildMarkdown(title, body, card).toByteArray(Charsets.UTF_8))

            NoteExportFormat.TEXT ->
                ExportResult(buildPlainText(title, body, card).toByteArray(Charsets.UTF_8))

            NoteExportFormat.WORD ->
                ExportResult(DocxWriter.build(buildBlocks(title, body, card), guide, vertical))

            NoteExportFormat.PDF,
            NoteExportFormat.IMAGE ->
                throw UnsupportedOperationException(
                    "PDF/PNG 由桌面端前端渲染；后端只提供 ${NoteExportFormat.MARKDOWN.extension}/" +
                        "${NoteExportFormat.TEXT.extension}/${NoteExportFormat.WORD.extension}"
                )
        }

    fun fileName(title: String, format: NoteExportFormat): String =
        sanitizeFileName(title) + "." + format.extension

    /** 把导出内容写到指定目录（默认是 `dataDir/exports`），回传落地路径。 */
    fun save(title: String, result: ExportResult, format: NoteExportFormat, directory: Path): Path {
        Files.createDirectories(directory)
        val target = directory.resolve(fileName(title, format))
        val temp = target.resolveSibling(".${target.fileName}.tmp")
        Files.write(temp, result.bytes)
        try {
            Files.move(
                temp,
                target,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: Exception) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
        }
        return target
    }

    /** 名片放在正文之前的那一份文字；位置不是“之前”就没有。 */
    private fun beforeText(card: ExportCard?): String? =
        card?.takeIf { it.position == CardPosition.BEFORE }?.text

    /** 名片放在正文之后的那一份文字。 */
    private fun afterText(card: ExportCard?): String? =
        card?.takeIf { it.position == CardPosition.AFTER }?.text

    private fun buildMarkdown(title: String, body: String, card: ExportCard?): String =
        buildString {
            if (title.isNotBlank()) append("# ").append(title).append("\n\n")
            beforeText(card)?.let { append(it).append("\n\n---\n\n") }
            append(body.trimEnd())
            afterText(card)?.let { append("\n\n---\n\n").append(it) }
            append("\n")
        }

    private fun buildPlainText(title: String, body: String, card: ExportCard? = null): String =
        buildString {
            if (title.isNotBlank()) append(title).append("\n\n")
            beforeText(card)?.let { append(it).append("\n\n———\n\n") }
            append(markdownToPlainText(body))
            afterText(card)?.let { append("\n\n———\n").append(it) }
            append("\n")
        }

    private fun buildBlocks(title: String, body: String, card: ExportCard?): List<DocxBlock> {
        val blocks = mutableListOf<DocxBlock>()
        if (title.isNotBlank()) blocks += DocxBlock(title, headingLevel = 1)
        val before = beforeText(card)
        if (before != null) {
            before.lines().forEach { blocks += DocxBlock(it) }
            blocks += DocxBlock("")
            blocks += DocxBlock("———")
        }
        blocks += markdownToDocxBlocks(body)
        val after = afterText(card)
        if (after != null) {
            blocks += DocxBlock("")
            blocks += DocxBlock("———")
            after.lines().forEach { blocks += DocxBlock(it) }
        }
        return blocks
    }
}
