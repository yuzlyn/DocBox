package com.yuzlyn.mdeditor.data.note

/**
 * 一行待办：Markdown 的 `- [ ] 文字`（未完成）或 `- [x] 文字`（已完成）。
 *
 * 只描述位置，不改字符串——编辑器靠这些 offset 把方框画在文字上、把已完成那行变灰， 真正翻状态是 [TaskLines.toggle] 换掉方框里的那一个字元。
 */
data class TaskLine(
    /** 行首（含缩排）在整篇文字里的 offset。 */
    val lineStart: Int,
    /** `[` 在整篇文字里的 offset。 */
    val boxStart: Int,
    /** `]` 之后的 offset（不含）。 */
    val boxEnd: Int,
    /** 文字内容的起点：跳过 `- [ ]` 与其后的空格。 */
    val contentStart: Int,
    /** 行尾，不含换行符。 */
    val lineEnd: Int,
    val checked: Boolean,
)

/**
 * 待办清单的解析与翻状态。
 *
 * 为什么不另存一份清单：笔记本体就是 `.md`，`- [ ]` 是标准写法，预览、导出、 别的编辑器都认得。勾选状态只存在文字里，不引入第二份会走样的资料。
 */
object TaskLines {

    /** `- [ ]` / `* [x]`，前面可以有缩排；方框后面至少要有一个空白才算待办。 */
    private val PATTERN = Regex("""^([ \t]*[-*][ \t]+)(\[)([ xX])(\])([ \t]+)""")

    fun parse(text: String): List<TaskLine> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<TaskLine>()
        var lineStart = 0
        while (lineStart <= text.length) {
            val newline = text.indexOf('\n', lineStart)
            val lineEnd = if (newline < 0) text.length else newline
            val match =
                PATTERN.find(text.substring(lineStart, lineEnd))?.takeIf { it.range.first == 0 }
            if (match != null) {
                val boxStart = lineStart + match.groups[2]!!.range.first
                val boxEnd = lineStart + match.groups[4]!!.range.last + 1
                result +=
                    TaskLine(
                        lineStart = lineStart,
                        boxStart = boxStart,
                        boxEnd = boxEnd,
                        contentStart = lineStart + match.range.last + 1,
                        lineEnd = lineEnd,
                        checked = match.groups[3]!!.value != " ",
                    )
            }
            if (newline < 0) break
            lineStart = newline + 1
        }
        return result
    }

    /**
     * 翻转 [task] 的勾选状态，只改方框里那一个字元。
     *
     * 只动一个字元是刻意的：游标、选取、复原堆叠都只是一个正常的文字编辑步骤， 不会因为“重排整行”把游标甩到别处。
     */
    fun toggle(text: String, task: TaskLine): String {
        val index = task.boxStart + 1
        if (index !in text.indices) return text
        val next = if (task.checked) ' ' else 'x'
        return text.replaceRange(index, index + 1, next.toString())
    }

    /** 这一行是不是待办；不是就回 null。给“整行切换”之类的入口用。 */
    fun at(text: String, offset: Int): TaskLine? =
        parse(text).firstOrNull { offset in it.lineStart..it.lineEnd }
}
