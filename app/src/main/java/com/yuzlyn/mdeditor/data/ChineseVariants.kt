package com.yuzlyn.mdeditor.data

import android.content.res.AssetManager
import java.io.IOException
import java.io.Reader

/** CC-CEDICT 字形對照。只供查詢比對，顯示文字與連結一律沿用來源原文。 */
internal class ChineseVariants(open: () -> Reader) {
    constructor(
        assets: AssetManager
    ) : this({ assets.open("dictionaries/trad-simp.tsv").bufferedReader() })

    private val table by lazy {
        try {
            open().useLines { lines ->
                buildMap<Char, Char>(4096) {
                    for (line in lines) if (line.length >= 3 && line[1] == '\t')
                        put(line[0], line[2])
                }
            }
        } catch (_: IOException) {
            emptyMap()
        }
    }

    fun simplify(text: String): String {
        if (text.none { it.code in 0x3400..0x9fff }) return text
        val map = table
        return buildString(text.length) { for (c in text) append(map[c] ?: c) }
    }
}
