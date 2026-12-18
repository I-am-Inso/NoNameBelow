package com.nonamebelow.bot.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class OverlayPanelStateTest {
    @Test
    fun compactOverlayUsesOneAndAHalfTimesSmallerControls() {
        assertEquals(32, OverlayControlLayout.buttonSizeDp)
        assertEquals(17, OverlayControlLayout.buttonBodySizeDp)
        assertEquals(8, OverlayControlLayout.uploadDotSizeDp)
    }

    @Test
    fun compactOverlayFitsTwoControlsDotAndDragHandleWithoutLabels() {
        assertEquals(94, OverlayControlLayout.widthDp)
        assertEquals(36, OverlayControlLayout.heightDp)
        assertEquals(10, OverlayControlLayout.dragHandleWidthDp)
    }
}
