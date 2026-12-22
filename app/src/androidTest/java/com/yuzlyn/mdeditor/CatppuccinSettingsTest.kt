package com.yuzlyn.mdeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.CatAccent
import com.yuzlyn.mdeditor.data.settings.ThemeMode
import com.yuzlyn.mdeditor.ui.screen.SegmentedListGroup
import com.yuzlyn.mdeditor.ui.screen.SettingsRow
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.MDEditorTheme
import com.yuzlyn.mdeditor.ui.theme.catPalettes
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import ui.feice.mochi.theme.MochiTheme

class CatppuccinSettingsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun settingsUseDesktopPageAndCardColorsAfterSwitchingFlavors() {
        val mode = mutableStateOf(ThemeMode.LATTE)
        compose.setContent {
            MDEditorTheme(AppSettings(themeMode = mode.value)) {
                Box(
                    Modifier.testTag("page")
                        .background(MochiTheme.colorScheme.surface)
                        .padding(16.dp)
                ) {
                    SegmentedListGroup(
                        "Settings",
                        listOf(SettingsRow(AppIcons.Palette, "Theme") {}),
                    )
                }
            }
        }
        val expected =
            listOf(
                Triple(ThemeMode.LATTE, Color(0xffe6e9ef), Color(0xffeff1f5)),
                Triple(ThemeMode.FRAPPE, Color(0xff292c3c), Color(0xff303446)),
                Triple(ThemeMode.MACCHIATO, Color(0xff1e2030), Color(0xff24273a)),
                Triple(ThemeMode.MOCHA, Color(0xff181825), Color(0xff1e1e2e)),
            )
        for ((flavor, mantle, base) in expected) {
            val scheme = catPalettes.getValue(flavor).scheme(CatAccent.Blue)
            assertEquals(mantle, scheme.surface)
            assertEquals(base, scheme.surfaceContainerLow)
            compose.runOnIdle { mode.value = flavor }
            compose.waitForIdle()
            val page = compose.onNodeWithTag("page")
            val row = compose.onNodeWithText("Theme").fetchSemanticsNode().boundsInRoot
            val center = (row.center.y - page.fetchSemanticsNode().boundsInRoot.top).toInt()
            val pixels = page.captureToImage().toPixelMap()
            assertPixel("$flavor page", mantle, pixels[1, center])
            assertPixel(
                "$flavor card",
                base,
                pixels[with(compose.density) { 22.dp.roundToPx() }, center],
            )
        }
    }

    private fun assertPixel(label: String, expected: Color, actual: Color) {
        val tolerance = 1.01f / 255f
        assertEquals(label, expected.red, actual.red, tolerance)
        assertEquals(label, expected.green, actual.green, tolerance)
        assertEquals(label, expected.blue, actual.blue, tolerance)
    }
}
