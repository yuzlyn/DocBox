package com.yuzlyn.mdeditor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import org.junit.Assert.assertTrue

/**
 * Measure after the keyboard closes. The sheet renders its full content even at the medium stop.
 */
internal fun ComposeTestRule.assertHalfSheetExpands(anchor: SemanticsNodeInteraction) {
    waitUntil(6000) { anchor.isDisplayed() }
    waitForIdle()
    val height = onAllNodes(isRoot()).fetchSemanticsNodes().maxOf { it.size.height }.toFloat()
    fun position() = anchor.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.center.y / height
    val initial = position()
    assertTrue("Expected medium sheet, y=$initial", initial in 0.49f..0.8f)
    anchor.performTouchInput { swipe(center, center - Offset(0f, height * 0.4f), 350L) }
    waitForIdle()
    val expanded = position()
    assertTrue("Expected expanded sheet, y=$expanded", expanded < 0.4f)
}
