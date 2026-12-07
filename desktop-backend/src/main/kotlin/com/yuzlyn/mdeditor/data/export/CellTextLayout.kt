package com.yuzlyn.mdeditor.data.export

/**
 * 稿纸排版的最小单位。
 *
 * 方格（作文格）要求“一个字刚好占一格”，而 Android 的排版引擎是按比例排字的：
 * 中文 1em、英文 0.4em、标点不一定满格。两套座标系放在一起，误差会逐字累积，
 * 于是出现“只有行首第一字在格子里、越往右越歪”。编辑器用的是同一套解法：
 * 把文字切成整数格的原子，再自己排（见 `CellAlignedTransformation`）。
 *
 * 原子有两种：
 * - 汉字、标点、emoji：各占 1 格。[cells] 记的是占几格。
 * - 英数单词：整串量一次宽再向上取整成 N 格，单词内部保持连写（在 N 格里居中）。
 */
internal data class CellAtom(
    /** 要画的字。[isBreak] 为 true 时是换段记号，不画也不占格。 */
    val text: String,
    /** 占几格。 */
    val cells: Int
) {
    /** 换段：横排换行、直排换到左边一栏。 */
    val isBreak: Boolean get() = text == BREAK

    companion object {
        const val BREAK = "\n"
        val Break = CellAtom(BREAK, 0)
    }
}

/**
 * 把原子装成一列一列（横排是一行一行，直排是一栏一栏——装箱规则完全一样）。
 *
 * 规则刻意单纯：装到满就换下一个，遇到换段记号也换。
 * 单一原子比整列还长（例如一长串英文）时**不切**——宁可让它溢出，
 * 也不要把单词劈成两半，那比排版难看更难读；呼叫端在建原子时已经按列长切过。
 */
internal fun packCellLines(atoms: List<CellAtom>, cellsPerLine: Int): List<List<CellAtom>> {
    if (cellsPerLine <= 0) return emptyList()
    val lines = ArrayList<List<CellAtom>>()
    var current = ArrayList<CellAtom>()
    var used = 0

    fun flush() {
        if (current.isNotEmpty()) {
            lines.add(current)
            current = ArrayList()
            used = 0
        }
    }

    atoms.forEach { atom ->
        if (atom.isBreak) {
            flush()
            return@forEach
        }
        val need = atom.cells.coerceAtLeast(1)
        if (used + need > cellsPerLine && current.isNotEmpty()) flush()
        current.add(atom)
        used += need
    }
    flush()
    return lines
}

/** 一列已经用掉几格。 */
internal fun List<CellAtom>.usedCells(): Int = sumOf { it.cells.coerceAtLeast(1) }
