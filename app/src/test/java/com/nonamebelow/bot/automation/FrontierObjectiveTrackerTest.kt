package com.nonamebelow.bot.automation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FrontierObjectiveTrackerTest {
    @Test
    fun selectedFrontierIsInProgressButNeverClaimsFloorComplete() {
        val tracker = FrontierObjectiveTracker()
        val evidence = tracker.observe(null, GridPoint(12, 8))
        assertNotNull(evidence)
        assertEquals(FloorObjectiveStatus.IN_PROGRESS, evidence.objectives.single().status)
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
    fun replanningKeepsPreviousFrontierActionableAndAllowsRecheck() {
        val tracker = FrontierObjectiveTracker()
        tracker.observe(null, GridPoint(12, 8))
        val afterReplan = tracker.observe(null, GridPoint(13, 8))
        assertNotNull(afterReplan)
        assertEquals(
            listOf(FloorObjectiveStatus.IN_PROGRESS, FloorObjectiveStatus.IN_PROGRESS),
            afterReplan.objectives.map { it.status },
        )

        val selectedAgain = tracker.observe(null, GridPoint(12, 8))
        assertNotNull(selectedAgain)
        assertEquals(FloorObjectiveStatus.IN_PROGRESS, selectedAgain.objectives.first { it.cell == GridPoint(12, 8) }.status)

        val reached = tracker.observe(GridPoint(12, 8), null)
        assertNotNull(reached)
        assertEquals(FloorObjectiveStatus.COMPLETED, reached.objectives.first { it.cell == GridPoint(12, 8) }.status)
        assertEquals(FloorObjectiveStatus.IN_PROGRESS, reached.objectives.first { it.cell == GridPoint(13, 8) }.status)
    }

    @Test
    fun resetClearsPerFloorFrontierMemory() {
        val tracker = FrontierObjectiveTracker()
        tracker.observe(null, GridPoint(12, 8))
        tracker.reset()
        assertNull(tracker.observe(null, null))
    }
}
