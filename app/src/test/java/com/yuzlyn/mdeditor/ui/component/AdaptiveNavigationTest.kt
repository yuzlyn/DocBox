package com.yuzlyn.mdeditor.ui.component

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveNavigationTest {
    @Test
    fun compactWindowsKeepDrawer() {
        assertFalse(hasRoomForSidebar(360, 792))
        assertFalse(hasRoomForSidebar(900, 400))
        assertFalse(hasRoomForSidebar(839, 1280))
        assertFalse(hasRoomForSidebar(1280, 479))
    }

    @Test
    fun tabletUsesSidebarInBothOrientations() {
        assertTrue(hasRoomForSidebar(840, 480))
        assertTrue(hasRoomForSidebar(960, 1280))
        assertTrue(hasRoomForSidebar(1280, 800))
    }

    @Test
    fun minimumExpandedPaneStillFitsTwoListColumns() {
        val available = 840.dp - SideBarWidth - 24.dp
        assertEquals(2, listColumns(available))
        assertEquals(3, masonryColumns(available))
    }
}
