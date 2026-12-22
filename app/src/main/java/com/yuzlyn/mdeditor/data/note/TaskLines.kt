package com.yuzlyn.mdeditor.data.note

/**
 * 一行待辦：Markdown 的 `- [ ] 文字`（未完成）或 `- [x] 文字`（已完成）。
 *
 * 只描述位置，不改字串——編輯器靠這些 offset 把方框畫在文字上、把已完成那行變灰， 真正翻狀態是 [TaskLines.toggle] 換掉方框裡的那一個字元。
 */
data class TaskLine(
    /** 行首（含縮排）在整篇文字裡的 offset。 */
    val lineStart: Int,
    /** `[` 在整篇文字裡的 offset。 */
    val boxStart: Int,
    /** `]` 之後的 offset（不含）。 */
    val boxEnd: Int,
    /** 文字內容的起點：跳過 `- [ ]` 與其後的空格。 */
    val contentStart: Int,
    /** 行尾，不含換行符。 */
    val lineEnd: Int,
    val checked: Boolean,
)

/**
 * 待辦清單的解析與翻狀態。
 *
 * 為什麼不另存一份清單：筆記本體就是 `.md`，`- [ ]` 是標準寫法，預覽、匯出、 別的編輯器都認得。勾選狀態只存在文字裡，不引入第二份會走樣的資料。
 */
object TaskLines {

    /** `- [ ]` / `* [x]`，前面可以有縮排；方框後面至少要有一個空白才算待辦。 */
    private val pattern = Regex("""(?dm)^[ \t]*[-*][ \t]+\[([ xX])][ \t]+""")

    fun parse(text: String): List<TaskLine> =
        pattern
            .findAll(text)
            .map { match ->
                val check = match.groups[1]!!
                val contentStart = match.range.last + 1
                val newline = text.indexOf('\n', contentStart)
                TaskLine(
                    lineStart = match.range.first,
                    boxStart = check.range.first - 1,
                    boxEnd = check.range.last + 2,
                    contentStart = contentStart,
                    lineEnd = if (newline < 0) text.length else newline,
                    checked = check.value != " ",
                )
            }
            .toList()

    /** [parse] 的結果按行首排序，行尾也是合法的游標位置。 */
    fun at(tasks: List<TaskLine>, offset: Int): TaskLine? {
        val index =
            tasks.binarySearch { task ->
                when {
                    task.lineEnd < offset -> -1
                    task.lineStart > offset -> 1
                    else -> 0
                }
            }
        return tasks.getOrNull(index)
    }

    /**
     * 翻轉 [task] 的勾選狀態，只改方框裡那一個字元。
     *
     * 只動一個字元是刻意的：游標、選取、復原堆疊都只是一個正常的文字編輯步驟， 不會因為「重排整行」把游標甩到別處。
     */
    fun toggle(text: String, task: TaskLine): String {
        val index = task.boxStart + 1
        if (index !in text.indices) return text
        val next = if (task.checked) ' ' else 'x'
        return text.replaceRange(index, index + 1, next.toString())
    }

    /** 這一行是不是待辦；不是就回 null。給「整行切換」之類的入口用。 */
    fun at(text: String, offset: Int): TaskLine? = at(parse(text), offset)
}
