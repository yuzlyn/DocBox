package com.yuzlyn.mdeditor.ui.theme

import ui.feice.mochi.theme.MochiColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import ui.feice.mochi.theme.PaletteStyle
import ui.feice.mochi.theme.darkColorScheme
import ui.feice.mochi.theme.lightColorScheme
import com.materialkolor.hct.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 深色表面色階的上抬。
 *
 * 這裡顧三件事：卡片真的浮起來了、階梯沒被壓平或反轉、亮色方案一個位元都沒動。
 * 配色是算出來的，換種子色、換莫奈壁紙都會重算，所以每次動這條規則都要重跑。
 */
class DarkSurfacesTest {

    private val seeds = listOf(
        "紫" to Color(0xFF6750A4),
        "藍" to Color(0xFF1F6FEB),
        "橙" to Color(0xFFFF7A00),
        "綠" to Color(0xFF2E7D32),
        "灰" to Color(0xFF6B6B6B)
    )

    /**
     * 深色「容器階梯」的順序（由暗到亮）。
     *
     * 只列**容器家族**：lowest → surface → low → container → high → highest。
     * 這六層是本專案真正在用的一條階梯（頁面底色、卡片、抽屜、對話框），
     * 「越靠使用者越亮」的語義必須守著，`liftDarkSurfaces()` 也不能把它壓平。
     *
     * 刻意**不**列入 `surfaceBright` 與 `surfaceVariant`：
     * 換到 Mochi 之後配色改用 materialkolor 的 `ColorSpec.SPEC_2025`，
     * 這兩個角色在深色下的 tone 與舊的 M3 規範不同——`surfaceVariant`（約 22.8）
     * 比 `surfaceBright`（約 26.1）暗，也就是「最亮的一階」換人了。
     * 那是配色庫的既定輸出，不是這支函數造成的；把它們塞進容器階梯比較，
     * 等於用舊規範去否決新規範，測到的不是本專案的行為。
     * 這兩個角色另外用下面的獨立斷言檢查「有沒有被抬過頭」。
     */
    private fun ladder(scheme: MochiColorScheme): List<Pair<String, Double>> = listOf(
        "surfaceContainerLowest" to tone(scheme.surfaceContainerLowest),
        "surface" to tone(scheme.surface),
        "surfaceContainerLow" to tone(scheme.surfaceContainerLow),
        "surfaceContainer" to tone(scheme.surfaceContainer),
        "surfaceContainerHigh" to tone(scheme.surfaceContainerHigh),
        "surfaceContainerHighest" to tone(scheme.surfaceContainerHighest)
    )

    private fun dark(seed: Color): MochiColorScheme =
        darkColorScheme(keyColor = seed, style = PaletteStyle.TonalSpot)

    @Test
    fun `深色卡片要明顯浮出頁面底色`() {
        for ((name, seed) in seeds) {
            val before = dark(seed)
            val after = before.liftDarkSurfaces()
            val gapBefore = tone(before.surfaceContainerLow) - tone(before.surface)
            val gapAfter = tone(after.surfaceContainerLow) - tone(after.surface)

            // M3 原本只差 4 階，實機上等於沒有；抬完至少要 7 階才看得出來。
            assertTrue("$name 抬之前落差就不對：$gapBefore", gapBefore < 5)
            assertTrue("$name 卡片與底色的落差只有 $gapAfter 階", gapAfter >= 7)
            assertTrue("$name 落差沒有變大", gapAfter > gapBefore)
        }
    }

    @Test
    fun `色階順序不變 也沒有兩層被壓成同一階`() {
        for ((name, seed) in seeds) {
            val steps = ladder(dark(seed).liftDarkSurfaces())
            for (i in 0 until steps.size - 1) {
                val (lowerName, lower) = steps[i]
                val (higherName, higher) = steps[i + 1]
                assertTrue(
                    "$name：$lowerName($lower) 應該暗於 $higherName($higher)",
                    higher > lower
                )
                // 相鄰兩層要有肉眼可見的差，否則抽屜／對話框／卡片會看起來是同一塊。
                assertTrue("$name：$lowerName 與 $higherName 黏在一起", higher - lower >= 1.0)
            }
        }
    }

    /**
     * `surfaceBright` / `surfaceVariant` 不在容器階梯裡（見 [ladder] 的說明），
     * 但「抬過頭」一樣會壞事：這兩個角色是頂欄收合、分隔線、次要底色的依據，
     * 抬到超過 `surfaceContainerHighest` 就等於把「最亮一階」讓給了一片本該退後的底紙。
     * 所以另外釘一條：抬完之後兩者都必須仍然亮於（或等於）最高的容器層。
     */
    @Test
    fun `最亮與次亮的輔助底色不會反超容器階梯`() {
        for ((name, seed) in seeds) {
            val after = dark(seed).liftDarkSurfaces()
            val highest = tone(after.surfaceContainerHighest)
            assertTrue(
                "$name：surfaceBright(${tone(after.surfaceBright)}) 掉到容器階梯之下（$highest）",
                tone(after.surfaceBright) >= highest
            )
            // surfaceVariant 在 SPEC_2025 的深色方案裡本來就比 surfaceBright 暗，
            // 它只需要「比最高的容器層亮」，不必比 surfaceBright 亮。
            assertTrue(
                "$name：surfaceVariant(${tone(after.surfaceVariant)}) 掉到容器階梯之下（$highest）",
                tone(after.surfaceVariant) >= highest
            )
        }
    }

    @Test
    fun `亮色方案原樣返回`() {        for ((_, seed) in seeds) {
            val light = lightColorScheme(keyColor = seed, style = PaletteStyle.TonalSpot)
            assertSame(light, light.liftDarkSurfaces())
        }
    }

    @Test
    fun `正文在抬過的卡片上仍然過 AA`() {
        for ((name, seed) in seeds) {
            val before = dark(seed)
            val after = before.liftDarkSurfaces()
            val ratioBefore = contrast(before.onSurface, before.surfaceContainerLow)
            val ratioAfter = contrast(after.onSurface, after.surfaceContainerLow)
            // 底紙變亮，對比一定略降——這是「卡片浮起來」的代價，但不能降破 AA。
            assertTrue("$name 正文對比掉到 7 以下：$ratioAfter", ratioAfter >= 7.0)
            assertTrue("$name 對比掉了太多：$ratioBefore → $ratioAfter", ratioAfter > ratioBefore - 3.0)
        }
    }

    @Test
    fun `抬色階不能把中性色拉出色偏`() {
        for ((name, seed) in seeds) {
            val before = Hct.fromInt(dark(seed).surfaceContainerLow.toArgb())
            val after = Hct.fromInt(dark(seed).liftDarkSurfaces().surfaceContainerLow.toArgb())
            // 走 HCT 抬 tone 就只動明度這一維；要是哪天改成「混白色」，
            // 深色底本來幾乎無彩度，混一點白就會變成看得出來的灰藍，這條會立刻紅。
            assertEquals("$name 彩度被改動", before.chroma, after.chroma, 1.0)
            // 近黑的色相量測本身不穩（數度到十幾度都正常），所以只驗「還是中性」——
            // 真被拉出色偏時彩度會一起跑掉，上面那條也擋得住。
            assertTrue("$name 抬完變成有色紙（chroma=${after.chroma}）", after.chroma <= 10.0)
        }
    }

    private fun tone(color: Color): Double = Hct.fromInt(color.toArgb()).tone

    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return if (la > lb) la / lb else lb / la
    }
}
