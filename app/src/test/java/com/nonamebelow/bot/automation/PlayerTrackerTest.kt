package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.NormalizedPoint
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PlayerTrackerTest {
    @Test
    fun requiresTwoNearbyConfidentFrames() {
        val tracker = PlayerTracker()
        assertNull(tracker.update(candidate(0.50f, 0.60f)))
        assertNotNull(tracker.update(candidate(0.51f, 0.60f)))
    }

    @Test
    fun rejectsSuddenPositionJumpUntilConfirmedAgain() {
        val tracker = PlayerTracker()
        tracker.update(candidate(0.50f, 0.60f))
        assertNull(tracker.update(candidate(0.80f, 0.30f)))
        assertNotNull(tracker.update(candidate(0.805f, 0.305f)))
    }

    @Test
    fun missingDetectionResetsConfirmation() {
        val tracker = PlayerTracker()
        tracker.update(candidate(0.50f, 0.60f))
        assertNull(tracker.update(null))
        assertNull(tracker.update(candidate(0.50f, 0.60f)))
    }

    private fun candidate(x: Float, y: Float) = PlayerCandidate(
        center = NormalizedPoint(x, y),
        confidence = 0.8f,
        boundsLeft = x - 0.02f,
        boundsTop = y - 0.04f,
        boundsRight = x + 0.02f,
        boundsBottom = y + 0.04f,
    )
}
