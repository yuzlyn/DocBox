package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.yuzlyn.mdeditor.data.settings.CatAccent
import com.yuzlyn.mdeditor.data.settings.ThemeMode
import ui.feice.mochi.theme.MochiColorScheme
import ui.feice.mochi.theme.darkColorScheme
import ui.feice.mochi.theme.lightColorScheme

internal fun Color.contrastInk() = if (luminance() > 0.179f) Color.Black else Color.White

internal val LocalCatppuccin = compositionLocalOf { false }

internal class CatPalette(
    private val text: Int,
    private val muted: Int,
    private val line: Int,
    private val stroke: Int,
    private val base: Int,
    private val mantle: Int,
    private val crust: Int,
    vararg accents: Int,
) {
    private val colors = CatAccent.entries.zip(accents.map { it.color() }).toMap()

    private fun Int.color() = Color(this or 0xFF000000.toInt())

    fun accent(name: CatAccent) = colors.getValue(name)

    fun scheme(name: CatAccent): MochiColorScheme {
        val primary = accent(name)
        val onPrimary = primary.contrastInk()
        val container = lerp(base.color(), primary, 0.2f)
        val scheme =
            if (base.color().luminance() < 0.5f) darkColorScheme(primary)
            else lightColorScheme(primary)
        return scheme.copy(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = container,
            onPrimaryContainer = text.color(),
            secondary = primary,
            onSecondary = onPrimary,
            secondaryContainer = container,
            onSecondaryContainer = text.color(),
            tertiary = primary,
            onTertiary = onPrimary,
            tertiaryContainer = container,
            onTertiaryContainer = text.color(),
            background = mantle.color(),
            onBackground = text.color(),
            surface = mantle.color(),
            onSurface = text.color(),
            surfaceVariant = stroke.color(),
            onSurfaceVariant = muted.color(),
            surfaceTint = primary,
            outline = muted.color(),
            outlineVariant = line.color(),
            surfaceDim = crust.color(),
            surfaceBright = base.color(),
            surfaceContainerLowest = crust.color(),
            surfaceContainerLow = base.color(),
            surfaceContainer = lerp(base.color(), stroke.color(), 0.5f),
            surfaceContainerHigh = stroke.color(),
            surfaceContainerHighest = line.color(),
        )
    }
}

internal val catPalettes =
    mapOf(
        ThemeMode.LATTE to
            CatPalette(
                0x4c4f69,
                0x6c6f85,
                0xbcc0cc,
                0xccd0da,
                0xeff1f5,
                0xe6e9ef,
                0xdce0e8,
                0xdc8a78,
                0xdd7878,
                0xea76cb,
                0x8839ef,
                0xd20f39,
                0xe64553,
                0xfe640b,
                0xdf8e1d,
                0x40a02b,
                0x179299,
                0x04a5e5,
                0x209fb5,
                0x1e66f5,
                0x7287fd,
            ),
        ThemeMode.FRAPPE to
            CatPalette(
                0xc6d0f5,
                0xa5adce,
                0x51576d,
                0x414559,
                0x303446,
                0x292c3c,
                0x232634,
                0xf2d5cf,
                0xeebebe,
                0xf4b8e4,
                0xca9ee6,
                0xe78284,
                0xea999c,
                0xef9f76,
                0xe5c890,
                0xa6d189,
                0x81c8be,
                0x99d1db,
                0x85c1dc,
                0x8caaee,
                0xbabbf1,
            ),
        ThemeMode.MACCHIATO to
            CatPalette(
                0xcad3f5,
                0xa5adcb,
                0x494d64,
                0x363a4f,
                0x24273a,
                0x1e2030,
                0x181926,
                0xf4dbd6,
                0xf0c6c6,
                0xf5bde6,
                0xc6a0f6,
                0xed8796,
                0xee99a0,
                0xf5a97f,
                0xeed49f,
                0xa6da95,
                0x8bd5ca,
                0x91d7e3,
                0x7dc4e4,
                0x8aadf4,
                0xb7bdf8,
            ),
        ThemeMode.MOCHA to
            CatPalette(
                0xcdd6f4,
                0xa6adc8,
                0x45475a,
                0x313244,
                0x1e1e2e,
                0x181825,
                0x11111b,
                0xf5e0dc,
                0xf2cdcd,
                0xf5c2e7,
                0xcba6f7,
                0xf38ba8,
                0xeba0ac,
                0xfab387,
                0xf9e2af,
                0xa6e3a1,
                0x94e2d5,
                0x89dceb,
                0x74c7ec,
                0x89b4fa,
                0xb4befe,
            ),
    )
