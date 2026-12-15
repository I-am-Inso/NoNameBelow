package com.nonamebelow.bot.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class OverlayPanelStateTest {
    @Test
    fun defaultsToCollapsedWithDetailsHidden() {
        assertEquals(OverlayPanelState(isCollapsed = true, areDetailsExpanded = false), OverlayPanelState())
    }

    @Test
    fun collapseToggleChangesOnlyCollapsedState() {
        val initial = OverlayPanelState(isCollapsed = true, areDetailsExpanded = true)
        assertEquals(
            OverlayPanelState(isCollapsed = false, areDetailsExpanded = true),
            initial.toggleCollapsed(),
        )
    }

    @Test
    fun detailsToggleChangesOnlyDetailsVisibility() {
        val initial = OverlayPanelState(isCollapsed = false, areDetailsExpanded = false)
        assertEquals(
            OverlayPanelState(isCollapsed = false, areDetailsExpanded = true),
            initial.toggleDetails(),
        )
    }
}