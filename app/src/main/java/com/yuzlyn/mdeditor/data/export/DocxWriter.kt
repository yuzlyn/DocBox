package com.yuzlyn.mdeditor.data.export

import com.yuzlyn.mdeditor.data.settings.WritingGuide
import java.io.ByteArrayOutputStream
import java.text.BreakIterator
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Word 段落；[headingLevel] 1～3 表示標題，0 表示正文。 */
internal data class DocxBlock(val text: String, val headingLevel: Int = 0)

/**
 * 產生最基本的 .docx（OOXML）。
 *
 * 只用到三個部件：`[Content_Types].xml`、`_rels/.rels`、`word/document.xml`。 Word、WPS、Google Docs
 * 都能開啟；沒有樣式表，標題用粗體＋字級直接標在 run 上， 這樣就不必再維護一份 styles.xml。
 */
internal object DocxWriter {

    fun build(
        blocks: List<DocxBlock>,
        guide: WritingGuide = WritingGuide.NONE,
        vertical: Boolean = false,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write(CONTENT_TYPES.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("_rels/.rels"))
            zip.write(ROOT_RELS.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(documentXml(blocks, guide, vertical).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return out.toByteArray()
    }

    private fun documentXml(
        blocks: List<DocxBlock>,
        guide: WritingGuide,
        vertical: Boolean,
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append(
            """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">"""
        )
        append("<w:body>")
        if (guide != WritingGuide.NONE) {
            paperTables(blocks, guide, vertical)
        } else
            blocks.forEach { block ->
                append("<w:p>")
                when {
                    block.headingLevel > 0 -> {
                        val size =
                            when (block.headingLevel) {
                                1 -> 36
                                2 -> 32
                                else -> 28
                            }
                        append("""<w:pPr><w:spacing w:before="240" w:after="120"/></w:pPr>""")
                        append("<w:r><w:rPr><w:b/><w:sz w:val=\"$size\"/></w:rPr>")
                        append("""<w:t xml:space="preserve">${escapeXml(block.text)}</w:t>""")
                        append("</w:r>")
                    }

                    block.text.isNotEmpty() -> {
                        append(
                            """<w:r><w:t xml:space="preserve">${escapeXml(block.text)}</w:t></w:r>"""
                        )
                    }

                    else -> Unit // 空行只留一個空段落
                }
                append("</w:p>")
            }
        append(
            """<w:sectPr><w:pgSz w:w="11906" w:h="16838"/>""" +
                """<w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" """ +
                """w:header="720" w:footer="720" w:gutter="0"/>"""
        )
        if (vertical && guide == WritingGuide.NONE) append("""<w:textDirection w:val="tbRl"/>""")
        append("</w:sectPr>")
        append("</w:body></w:document>")
    }

    private fun StringBuilder.paperTables(
        blocks: List<DocxBlock>,
        guide: WritingGuide,
        vertical: Boolean,
    ) {
        val columns = 22
        val rows = 33
        val grid = guide == WritingGuide.GRID
        val breaker = BreakIterator.getCharacterInstance()
        val lines =
            blocks.flatMap { block ->
                breaker.setText(block.text)
                val glyphs = buildList {
                    var start = breaker.first()
                    while (start < block.text.length) {
                        val end = breaker.next()
                        add(block.text.substring(start, end))
                        start = end
                    }
                }
                glyphs.chunked(if (vertical) rows else columns).ifEmpty { listOf(emptyList()) }
            }
        lines.chunked(if (vertical) columns else rows).forEachIndexed { page, linesOnPage ->
            if (page > 0) append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
            append("""<w:tbl><w:tblPr><w:tblW w:w="8800" w:type="dxa"/><w:tblBorders>""")
            val borders =
                if (grid) listOf("top", "left", "bottom", "right", "insideH", "insideV")
                else listOf(if (vertical) "insideV" else "insideH")
            for (edge in borders) append("""<w:$edge w:val="single" w:sz="4" w:color="C8C8C8"/>""")
            append("""</w:tblBorders><w:tblLayout w:type="fixed"/><w:tblCellMar>""")
            for (edge in listOf("top", "left", "bottom", "right")) append(
                """<w:$edge w:w="0" w:type="dxa"/>"""
            )
            append("</w:tblCellMar></w:tblPr><w:tblGrid>")
            repeat(columns) { append("""<w:gridCol w:w="400"/>""") }
            append("</w:tblGrid>")
            repeat(
                if (vertical) linesOnPage.maxOf { it.size }.coerceAtLeast(1) else linesOnPage.size
            ) { row ->
                append(
                    """<w:tr><w:trPr><w:cantSplit/><w:trHeight w:val="400" w:hRule="exact"/></w:trPr>"""
                )
                repeat(columns) { column ->
                    val glyph =
                        if (vertical) linesOnPage.getOrNull(columns - column - 1)?.getOrNull(row)
                        else linesOnPage[row].getOrNull(column)
                    append(
                        """<w:tc><w:tcPr><w:tcW w:w="400" w:type="dxa"/><w:vAlign w:val="center"/></w:tcPr>"""
                    )
                    append(
                        """<w:p><w:pPr><w:spacing w:before="0" w:after="0"/><w:jc w:val="center"/></w:pPr>"""
                    )
                    if (glyph != null)
                        append(
                            """<w:r><w:rPr><w:sz w:val="24"/></w:rPr><w:t xml:space="preserve">${escapeXml(glyph)}</w:t></w:r>"""
                        )
                    append("</w:p></w:tc>")
                }
                append("</w:tr>")
            }
            append("</w:tbl>")
        }
    }

    /** XML 只認得這五個實體；控制字元會讓 Word 直接判定檔案損毀，一併濾掉。 */
    fun escapeXml(value: String): String =
        buildString(value.length) {
            value.forEach { ch ->
                when {
                    ch == '&' -> append("&amp;")
                    ch == '<' -> append("&lt;")
                    ch == '>' -> append("&gt;")
                    ch == '"' -> append("&quot;")
                    ch == '\'' -> append("&apos;")
                    ch.code < 0x20 && ch != '\t' -> Unit
                    else -> append(ch)
                }
            }
        }

    private const val CONTENT_TYPES =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

    private const val ROOT_RELS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""
}

/** Markdown → Word 段落：標題保留層級，其餘把行內記號清掉。 */
internal fun markdownToDocxBlocks(markdown: String): List<DocxBlock> =
    markdown
        .lineSequence()
        .map { raw ->
            val line = raw.trimEnd()
            val level =
                when {
                    line.startsWith("### ") -> 3
                    line.startsWith("## ") -> 2
                    line.startsWith("# ") -> 1
                    else -> 0
                }
            val text =
                if (level > 0) {
                    markdownToPlainText(line.drop(level + 1))
                } else {
                    markdownToPlainText(line)
                }
            DocxBlock(text, level)
        }
        .toList()
