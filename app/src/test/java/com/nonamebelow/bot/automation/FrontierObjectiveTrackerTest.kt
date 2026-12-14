package com.nonamebelow.bot.automation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FrontierObjectiveTrackerTest {
    @Test
    fun selectedFrontierIsDiscoveredButNeverClaimsFloorComplete() {
        val tracker = FrontierObjectiveTracker()
        val evidence = tracker.observe(null, GridPoint(12, 8))
        assertNotNull(evidence)
        assertEquals(FloorObjectiveStatus.DISCOVERED, evidence.objectives.single().status)
        assertFalse(evidence.frontierScanComplete)
        assertFalse(evidence.stairsConfirmedReachable)
    }

    @Test
    fun reachingSelectedFrontierCompletesOnlyThatObjective() {
        val tracker = FrontierObjectiveTracker()
        tracker.observe(null, GridPoint(12, 8))
        val evidence = tracker.observe(GridPoint(12, 8), null)
        assertNotNull(evidence)
        assertEquals(FloorObjectiveStatus.COMPLETED, evidence.objectives.single().status)
        assertFalse(evidence.frontierScanComplete)
        assertFalse(evidence.stairsConfirmedReachable)
    }

    @Test
    fun abandonedFrontierBecomesUncertainWhenPlannerSelectsAnother() {
        val tracker = FrontierObjectiveTracker()
        tracker.observe(null, GridPoint(12, 8))
        val evidence = tracker.observe(null, GridPoint(13, 8))
        assertNotNull(evidence)
        assertEquals(
            listOf(FloorObjectiveStatus.UNCERTAIN, FloorObjectiveStatus.DISCOVERED),
            evidence.objectives.map { it.status },
        )
    }

    @Test
    fun resetClearsPerFloorFrontierMemory() {
        val tracker = FrontierObjectiveTracker()
        tracker.observe(null, GridPoint(12, 8))
        tracker.reset()
        assertNull(tracker.observe(null, null))
    }
}
