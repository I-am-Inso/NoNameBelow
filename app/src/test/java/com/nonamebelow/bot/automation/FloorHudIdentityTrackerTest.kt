package com.nonamebelow.bot.automation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FloorHudIdentityTrackerTest {
    private val first = DungeonFloorIdentity("T2", 1, 10)
    private val second = DungeonFloorIdentity("T2", 2, 10)

    @Test
    fun initializesOnlyAfterTwoStableReadings() {
        val tracker = FloorHudIdentityTracker()
        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(FloorHudReading(first, 0.99f)))
        assertNull(tracker.currentIdentity)
        assertEquals(FloorIdentityUpdate.INITIALIZED, tracker.observe(FloorHudReading(first, 0.99f)))
        assertEquals(first, tracker.currentIdentity)
    }

    @Test
    fun oneNoisyReadingNeverConfirmsFloorTransition() {
        val tracker = FloorHudIdentityTracker()
        tracker.observe(FloorHudReading(first, 0.99f))
        tracker.observe(FloorHudReading(first, 0.99f))

        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(FloorHudReading(second, 0.99f)))
        assertEquals(first, tracker.currentIdentity)
        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(null))
        assertEquals(first, tracker.currentIdentity)
    }

    @Test
    fun stableNewLayerConfirmsTransition() {
        val tracker = FloorHudIdentityTracker()
        tracker.observe(FloorHudReading(first, 0.99f))
        tracker.observe(FloorHudReading(first, 0.99f))

        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(FloorHudReading(second, 0.99f)))
        assertEquals(FloorIdentityUpdate.TRANSITION_CONFIRMED, tracker.observe(FloorHudReading(second, 0.99f)))
        assertEquals(second, tracker.currentIdentity)
    }

    @Test
    fun lowConfidenceAndUnknownFramesDoNotAdvanceCandidate() {
        val tracker = FloorHudIdentityTracker()
        tracker.observe(FloorHudReading(first, 0.99f))
        tracker.observe(FloorHudReading(first, 0.99f))

        tracker.observe(FloorHudReading(second, 0.99f))
        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(FloorHudReading(second, 0.50f)))
        assertEquals(first, tracker.currentIdentity)
        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(FloorHudReading(second, 0.99f)))
        assertEquals(first, tracker.currentIdentity)
    }

    @Test
    fun resetForNewRunClearsIdentity() {
        val tracker = FloorHudIdentityTracker()
        tracker.observe(FloorHudReading(first, 0.99f))
        tracker.observe(FloorHudReading(first, 0.99f))
        tracker.reset()
        assertNull(tracker.currentIdentity)
        assertEquals(FloorIdentityUpdate.UNKNOWN, tracker.observe(FloorHudReading(second, 0.99f)))
    }
}
