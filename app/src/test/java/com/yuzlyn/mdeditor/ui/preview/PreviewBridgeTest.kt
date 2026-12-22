package com.yuzlyn.mdeditor.ui.preview

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewBridgeTest {
    @Test
    fun pageReadyInvokesTheCallbackOnce() {
        var calls = 0
        val bridge = PreviewBridge { calls++ }
        assertEquals(0, calls)
        bridge.onReady()
        assertEquals(1, calls)
    }
}
