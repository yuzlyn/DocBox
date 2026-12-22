package com.yuzlyn.mdeditor.data.importer

import java.io.File
import java.io.OutputStream
import org.apache.poi.xwpf.usermodel.IBody
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.apache.poi.xwpf.usermodel.XWPFParagraph
import org.apache.poi.xwpf.usermodel.XWPFRun
import org.apache.poi.xwpf.usermodel.XWPFTable

/** 使用 Apache POI 的段落、文字區段及表格 API，存副本時只改使用者動過的文字。 */
internal class EditableDocx(private val source: File) {
    private fun open(): XWPFDocument = source.inputStream().use { XWPFDocument(it) }

    private fun paragraphs(body: IBody): List<XWPFParagraph> = buildList {
        for (item in body.bodyElements) when (item) {
            is XWPFParagraph -> add(item)
            is XWPFTable ->
                for (row in item.rows) for (cell in row.tableCells) addAll(paragraphs(cell))
        }
    }

    val paragraphs =
        open().use { doc ->
            paragraphs(doc)
                .map { p -> p.runs.joinToString("") { it.text() } }
                .also { require(it.isNotEmpty()) }
        }

    private fun XWPFRun.replaceText(value: String) {
        val run = ctr
        while (run.sizeOfTArray() > 0) run.removeT(0)
        while (run.sizeOfBrArray() > 0) run.removeBr(0)
        while (run.sizeOfCrArray() > 0) run.removeCr(0)
        while (run.sizeOfTabArray() > 0) run.removeTab(0)
        value.split('\n').forEachIndexed { line, text ->
            if (line > 0) addBreak()
            text.split('\t').forEachIndexed { column, part ->
                if (column > 0) addTab()
                if (part.isNotEmpty()) setText(part)
            }
        }
    }

    private fun edit(p: XWPFParagraph, original: String, value: String) {
        val start = original.commonPrefixWith(value).length
        val suffix = original.substring(start).commonSuffixWith(value.substring(start)).length
        val end = original.length - suffix
        val replacement = value.substring(start, value.length - suffix)
        var offset = 0
        var inserted = false
        for (run in p.runs) {
            val part = run.text()
            val next = offset + part.length
            if ((next > start && offset < end) || (!inserted && start == end && next >= start)) {
                run.replaceText(
                    part.take((start - offset).coerceAtLeast(0)) +
                        (if (inserted) "" else replacement) +
                        part.drop((end - offset).coerceAtLeast(0))
                )
                inserted = true
            }
            offset = next
        }
        if (!inserted) p.createRun().replaceText(replacement)
    }

    fun save(changes: Map<Int, String>, output: OutputStream) {
        open().use { doc ->
            val nodes = paragraphs(doc)
            for ((i, value) in changes) edit(nodes[i], paragraphs[i], value)
            doc.write(output)
        }
    }

    companion object {
        init {
            // poi-on-android 以 Aalto 提供重新定位後的 StAX 介面。
            for (factory in listOf("InputFactory", "OutputFactory", "EventFactory")) {
                System.setProperty(
                    "org.apache.poi.javax.xml.stream.XML$factory",
                    "com.fasterxml.aalto.stax.${factory}Impl",
                )
            }
        }
    }
}
