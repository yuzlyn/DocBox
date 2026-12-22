package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.animation.core.SnapSpec
import com.yuzlyn.mdeditor.data.settings.AppSettings
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignTokensTest {
    @Test
    fun defaultCardHasModerateCorners() {
        assertTrue(AppSettings().cardShape.radiusDp in 8..12)
        assertTrue(Space.s150.value in 8f..12f)
        assertTrue(Space.s125.value in 8f..10f)
    }

    @Test
    fun reducedMotionSkipsSpatialAndColorTransitions() {
        with(reducedMotion) {
            val specs =
                listOf(
                    fastSpatial,
                    defaultSpatial,
                    slowSpatial,
                    fastEffects,
                    defaultEffects,
                    slowEffects,
                )
            assertTrue(specs.all { it is SnapSpec<*> })
        }
    }
}
