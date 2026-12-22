package com.yuzlyn.mdeditor.data.export

import com.yuzlyn.mdeditor.data.settings.WritingGuide
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocxLayoutTest {
    private fun document(guide: WritingGuide, vertical: Boolean): String {
        val blocks = listOf(DocxBlock("甲🌿"), DocxBlock("乙&"))
        val bytes = DocxWriter.build(blocks, guide, vertical)
        return ZipInputStream(bytes.inputStream()).use { zip ->
            while (zip.nextEntry.name != "word/document.xml") zip.closeEntry()
            val xml = zip.readBytes()
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.inputStream())
            xml.decodeToString()
        }
    }

    @Test
    fun verticalGridPlacesFirstColumnOnRight() {
        val xml = document(WritingGuide.GRID, true)
        assertTrue(xml.contains("w:insideV") && xml.contains("w:insideH"))
        assertEquals(
            listOf("乙", "甲", "&amp;", "🌿"),
            Regex("<w:t [^>]*>(.*?)</w:t>").findAll(xml).map { it.groupValues[1] }.toList(),
        )
    }

    @Test
    fun rulesAndPlainDirection() {
        val horizontal = document(WritingGuide.RULED, false)
        assertTrue(horizontal.contains("w:insideH") && !horizontal.contains("w:insideV"))
        val vertical = document(WritingGuide.RULED, true)
        assertTrue(vertical.contains("w:insideV") && !vertical.contains("w:insideH"))
        assertTrue(document(WritingGuide.NONE, true).contains("tbRl"))
        assertTrue(!document(WritingGuide.NONE, false).contains("<w:tbl>"))
    }
}
