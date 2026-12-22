package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class AppInsetsTest {
    private val density = Density(1f)
    private val empty = WindowInsets(bottom = 0)
    private val handle = WindowInsets(bottom = 48)
    private val buttons = WindowInsets(bottom = 126)
    private val ime = WindowInsets(bottom = 720)

    @Test
    fun actualHandleAndBottomCutoutOnly() {
        val safe = appBarInsets(handle, WindowInsets(left = 40, top = 152, right = 40))
        assertEquals(48, safe.getBottom(density))
        assertEquals(0, safe.getLeft(density, LayoutDirection.Ltr))
        assertEquals(0, safe.getRight(density, LayoutDirection.Ltr))
        assertEquals(0, safe.getTop(density))
        assertEquals(100, appBarInsets(handle, WindowInsets(bottom = 100)).getBottom(density))
        assertEquals(0, appBarInsets(empty, empty).getBottom(density))
        assertEquals(
            126,
            appBarInsets(WindowInsets(right = 126), empty).getRight(density, LayoutDirection.Ltr),
        )
    }

    @Test
    fun sheetSpacingDoesNotStackWithTheHandleOrKeyboard() {
        val spacing = WindowInsets(bottom = 72)
        assertEquals(72, scrollInsets(spacing, handle, empty).getBottom(density))
        assertEquals(126, scrollInsets(spacing, buttons, empty).getBottom(density))
        assertEquals(72, scrollInsets(spacing, buttons, ime).getBottom(density))
        assertEquals(0, scrollInsets(empty, handle, ime).getBottom(density))
        assertEquals(48, scrollInsets(empty, handle, empty).getBottom(density))
    }
}
