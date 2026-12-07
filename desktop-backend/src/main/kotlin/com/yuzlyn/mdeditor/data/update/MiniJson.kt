package com.yuzlyn.mdeditor.data.update

/**
 * 只够这个功能用的 JSON 读取器。
 *
 * 为什么不用 `org.json`：单元测试跑在 JVM 上，`org.json` 是 mockable `android.jar`
 * 的 Stub，一呼叫就抛 `RuntimeException`——解析逻辑等于没法测，只能上真机试。
 * 也不想为了三个字段引进 `kotlinx-serialization`（多一个编译器插件、多一份 keep 规则）。
 *
 * 为什么不写正则：release 的 `body` 是一大段 Markdown，里面完全可能出现
 * `"tag_name"` 这种字样；正则会抓到错的那一个，然后把某段程序码当成版本号。
 * 这里按结构解析，只在顶层对象取字段。
 *
 * 回传型别刻意用 `Any?`：对象是 `Map<String, Any?>`、数组是 `List<Any?>`、
 * 数字一律 `Double`。呼叫端自己 `as?` 转型，转不过就当资料不合法。
 */
internal object MiniJson {

    /**
     * 巢状深度上限。
     *
     * 正常 release 回应不到 10 层；32 层足够，同时挡住刻意堆叠括号喂爆递回的输入。
     */
    private const val MAX_DEPTH = 32

    /** 解析失败一律回 null：这个功能不需要分辨“哪里错”，只需要知道“不能用”。 */
    fun parse(text: String): Any? = try {
        val parser = Parser(text)
        val value = parser.readValue(depth = 0)
        parser.skipWhitespace()
        if (parser.index != text.length) null else value
    } catch (failure: Malformed) {
        null
    }

    private class Malformed(message: String) : Exception(message)

    private class Parser(private val text: String) {
        var index = 0

        fun skipWhitespace() {
            while (index < text.length && text[index].isWhitespace()) index++
        }

        fun readValue(depth: Int): Any? {
            if (depth > MAX_DEPTH) throw Malformed("nesting too deep")
            skipWhitespace()
            return when (val current = text.getOrNull(index)) {
                null -> throw Malformed("unexpected end")
                '{' -> readObject(depth)
                '[' -> readArray(depth)
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                else -> if (current == '-' || current in '0'..'9') {
                    readNumber()
                } else {
                    throw Malformed("unexpected '$current' at $index")
                }
            }
        }

        private fun readObject(depth: Int): Map<String, Any?> {
            expect('{')
            val result = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (text.getOrNull(index) == '}') {
                index++
                return result
            }
            while (true) {
                skipWhitespace()
                val key = readString()
                skipWhitespace()
                expect(':')
                result[key] = readValue(depth + 1)
                skipWhitespace()
                when (text.getOrNull(index)) {
                    ',' -> index++
                    '}' -> {
                        index++
                        return result
                    }
                    else -> throw Malformed("expected ',' or '}' at $index")
                }
            }
        }

        private fun readArray(depth: Int): List<Any?> {
            expect('[')
            val result = ArrayList<Any?>()
            skipWhitespace()
            if (text.getOrNull(index) == ']') {
                index++
                return result
            }
            while (true) {
                result += readValue(depth + 1)
                skipWhitespace()
                when (text.getOrNull(index)) {
                    ',' -> index++
                    ']' -> {
                        index++
                        return result
                    }
                    else -> throw Malformed("expected ',' or ']' at $index")
                }
            }
        }

        private fun readString(): String {
            expect('"')
            val builder = StringBuilder()
            while (true) {
                val current = text.getOrNull(index) ?: throw Malformed("unterminated string")
                index++
                when (current) {
                    '"' -> return builder.toString()
                    '\\' -> builder.append(readEscape())
                    else -> builder.append(current)
                }
            }
        }

        private fun readEscape(): Char {
            val escape = text.getOrNull(index) ?: throw Malformed("unterminated escape")
            index++
            return when (escape) {
                '"', '\\', '/' -> escape
                'b' -> '\b'
                'f' -> '\u000C'
                'n' -> '\n'
                'r' -> '\r'
                't' -> '\t'
                'u' -> readUnicodeEscape()
                else -> throw Malformed("bad escape '\\$escape'")
            }
        }

        private fun readUnicodeEscape(): Char {
            if (index + 4 > text.length) throw Malformed("truncated \\u escape")
            val hex = text.substring(index, index + 4)
            index += 4
            return hex.toIntOrNull(16)?.toChar() ?: throw Malformed("bad \\u escape: $hex")
        }

        private fun readNumber(): Double {
            val start = index
            if (text.getOrNull(index) == '-') index++
            while (text.getOrNull(index)?.let { it in '0'..'9' } == true) index++
            if (text.getOrNull(index) == '.') {
                index++
                while (text.getOrNull(index)?.let { it in '0'..'9' } == true) index++
            }
            if (text.getOrNull(index) == 'e' || text.getOrNull(index) == 'E') {
                index++
                if (text.getOrNull(index) == '+' || text.getOrNull(index) == '-') index++
                while (text.getOrNull(index)?.let { it in '0'..'9' } == true) index++
            }
            val token = text.substring(start, index)
            return token.toDoubleOrNull() ?: throw Malformed("bad number '$token'")
        }

        private fun readLiteral(word: String, value: Any?): Any? {
            if (!text.startsWith(word, index)) throw Malformed("expected '$word' at $index")
            index += word.length
            return value
        }

        private fun expect(expected: Char) {
            if (text.getOrNull(index) != expected) {
                throw Malformed("expected '$expected' at $index")
            }
            index++
        }
    }
}
