package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.colorspace.connect
import kotlin.math.sqrt

/**
 * 把「莫奈主色」落到色轮上最近的一格。
 *
 * 桌面图标的像素是打包进 APK 的，运行时改不了，所以只能预先烘好一批底色， 再挑最接近的那个别名启用（见 [LauncherWheelData] 与
 * `LauncherIcon`）。这决定了三条规矩：
 * 1. **按感知距离挑，不能按 RGB 欧氏距离** —— 后者把亮度差当成色相差， 深蓝和深紫在 RGB 值上是「邻居」，人眼却一眼看出是两种颜色。
 * 2. **用 OKLab 而不是 CIELAB 的 ΔE76** —— ΔE76 在蓝紫区会把很小的差异放大成十几个单位 （`#6C4BA8` 与 `#684FA4` 只差 4/4/4，ΔE76
 *    却算 9.6），拿它选色会做出反直觉的决定。 OKLab 的欧氏距离 ×100 与 ΔE00 基本同量级：3 以内人眼看不出，5 左右并排才看得出来。
 * 3. **不设阈值，永远返回一个结果** —— 色轮覆盖不到的极端壁纸（近灰、极艳）也得有图标， 宁可略微偏色，也不能让桌面停在上一套配色上。
 *
 * 纯函数、不碰 Context，是为了能直接用单测量覆盖质量（见 LauncherWheelCoverageTest）。
 */
internal object LauncherPalette {

    private val converter = ColorSpaces.Srgb.connect(ColorSpaces.Oklab)

    /** 同距離時保留原有順序。 */
    fun nearestIndex(colors: IntArray, argb: Int): Int {
        val target = oklab(argb)
        return colors.indices.minByOrNull { distanceSquared(target, oklab(colors[it])) } ?: 0
    }

    fun colorDistance(a: Int, b: Int): Double =
        sqrt(distanceSquared(oklab(a), oklab(b)).toDouble()) * 100

    private fun distanceSquared(a: FloatArray, b: FloatArray): Float {
        val dl = a[0] - b[0]
        val da = a[1] - b[1]
        val db = a[2] - b[2]
        return dl * dl + da * da + db * db
    }

    private fun oklab(argb: Int): FloatArray {
        val color = Color(argb)
        return converter.transform(color.red, color.green, color.blue)
    }
}
