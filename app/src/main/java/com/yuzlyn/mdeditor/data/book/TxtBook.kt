package com.yuzlyn.mdeditor.data.book

import java.io.File
import java.io.InputStreamReader
import java.io.RandomAccessFile
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

/** 只索引原檔的位元組區間。超長章節與沒有換行的小說也能分段讀取。 */
internal class TxtBook
private constructor(
    private val file: File,
    title: String,
    private val charset: Charset,
    private val offsets: List<Long>,
    override val toc: List<TocEntry>,
) : Book {
    override val metadata = BookMetadata(title, format = BookFormat.TXT)
    override val chapterCount = offsets.size - 1
    override val readingDirection = "ltr"

    override fun close() = Unit

    override suspend fun cover(): ByteArray? = null

    override fun resolveHref(basePath: String, href: String): String? = null

    override fun chapterOfResource(key: String): Int? = null

    override suspend fun readResource(key: String): BookResource? = null

    override suspend fun readChapter(index: Int): ChapterContent {
        if (index !in 0 until chapterCount) throw BookException(BookError.CHAPTER_NOT_FOUND)
        val bytes = ByteArray((offsets[index + 1] - offsets[index]).toInt())
        RandomAccessFile(file, "r").use {
            it.seek(offsets[index])
            it.readFully(bytes)
        }
        val text =
            String(bytes, charset).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        return ChapterContent(
            "<div style=\"white-space:pre-wrap;overflow-wrap:anywhere\">$text</div>",
            "",
        )
    }

    companion object {
        private const val BLOCK = 16 * 1024
        private val heading =
            Regex(
                """(?i)^(?:第[零〇一二三四五六七八九十百千萬万兩两0-9０-９]+[章節节回卷部篇集]|chapter\s+[0-9ivxlcdm]+\b|序章|楔子|尾聲|尾声|後記|后记)"""
            )

        fun open(file: File, name: String): TxtBook {
            val title = name.substringBeforeLast('.')
            val bom = file.inputStream().use { it.read() shl 16 or (it.read() shl 8) or it.read() }
            return when {
                bom == 0xefbbbf -> index(file, title, Charsets.UTF_8, 3)
                bom ushr 8 == 0xfffe -> index(file, title, Charsets.UTF_16LE, 2)
                bom ushr 8 == 0xfeff -> index(file, title, Charsets.UTF_16BE, 2)
                else ->
                    try {
                        index(file, title, Charsets.UTF_8, 0)
                    } catch (_: CharacterCodingException) {
                        index(file, title, Charset.forName("GB18030"), 0)
                    }
            }
        }

        private fun index(file: File, title: String, charset: Charset, bomSize: Long): TxtBook {
            val offsets = mutableListOf<Long>()
            val toc = mutableListOf<TocEntry>()
            val length = file.length()
            if (length <= bomSize) throw BookException(BookError.FILE_EMPTY)
            var start = bomSize
            var hasText = false
            val chars = CharArray(BLOCK + 1)
            // 交給平台的串流解碼器處理跨區塊字元。讀取時只保留一段和未讀完的行。
            file.inputStream().use { input ->
                input.channel.position(bomSize)
                val reader = InputStreamReader(input, charset.newDecoder()).buffered()
                var carry = 0
                while (true) {
                    val count = reader.read(chars, carry, BLOCK - carry)
                    if (count < 0 && carry == 0) break
                    var size = carry + count.coerceAtLeast(0)
                    if (chars[size - 1].isHighSurrogate()) {
                        val next = reader.read()
                        if (next >= 0) chars[size++] = next.toChar()
                    }
                    val text = String(chars, 0, size)
                    val split = if (size < BLOCK) -1 else text.lastIndexOf('\n')
                    val end = if (split >= size / 2) split + 1 else size
                    val block = text.substring(0, end)
                    carry = size - end
                    if (carry > 0) chars.copyInto(chars, 0, end, size)
                    if (block.isNotBlank()) hasText = true
                    offsets.add(start)
                    var pos = 0
                    var bytePos = start
                    var previous = 0
                    while (pos < end) {
                        val lineEnd = block.indexOf('\n', pos).let { if (it < 0) end else it }
                        if (lineEnd - pos in 1..100 && toc.size < 10000) {
                            val line = block.substring(pos, lineEnd).trim()
                            if (heading.containsMatchIn(line)) {
                                if (pos > 0) {
                                    bytePos +=
                                        block.substring(previous, pos).toByteArray(charset).size
                                    previous = pos
                                    offsets.add(bytePos)
                                }
                                toc.add(TocEntry(line, offsets.lastIndex))
                            }
                        }
                        pos = lineEnd + 1
                    }
                    start += block.toByteArray(charset).size
                }
            }
            if (!hasText) throw BookException(BookError.NO_CONTENT)
            offsets.add(length)
            if (toc.isEmpty())
                for (i in 0 until offsets.lastIndex) toc.add(TocEntry("$title · ${i + 1}", i))
            return TxtBook(file, title, charset, offsets, toc)
        }
    }
}
