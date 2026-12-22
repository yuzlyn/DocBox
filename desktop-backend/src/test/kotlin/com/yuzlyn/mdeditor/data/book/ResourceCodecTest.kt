package com.yuzlyn.mdeditor.data.book

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ResourceCodecTest {
    @Test
    fun pathDecodingPreservesLiteralPlusAndMalformedEscapes() {
        assertEquals("a+書+%ZZ%", percentDecode("a+%E6%9B%B8%2B%ZZ%"))
        assertEquals("%20", percentDecode("%2520"))
    }

    @Test
    fun readerUsesUnpaddedUrlAlphabet() {
        val bytes = byteArrayOf(-5, -1)
        assertEquals("-_8", ReaderPaths.base64UrlEncode(bytes))
        assertArrayEquals(bytes, ReaderPaths.base64UrlDecode("-_8="))
        assertNull(ReaderPaths.decode("%"))
    }

    @Test
    fun fb2AcceptsLineWrappedStandardBase64() = runBlocking {
        val file = File.createTempFile("book", ".fb2")
        try {
            file.writeText(
                """<FictionBook><body><section><p>書</p></section></body>
                    <binary id="a">+/
                    8=</binary></FictionBook>"""
            )
            Fb2Book.open(file).use { book ->
                assertArrayEquals(byteArrayOf(-5, -1), book.readResource("bin:a")?.bytes)
            }
        } finally {
            file.delete()
        }
    }
}
