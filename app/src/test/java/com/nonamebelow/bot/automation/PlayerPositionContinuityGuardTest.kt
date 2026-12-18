package com.nonamebelow.bot.automation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPositionContinuityGuardTest {
    @Test
    fun rejectsFalseMinimapMarkerTeleportSeenInDiagnosticRun() {
        val guard = PlayerPositionContinuityGuard()
        val confirmed = GridPoint(16, 36)
        assertTrue(guard.evaluate(confirmed, 1_000L).accepted)
        guard.confirm(confirmed, 1_000L)

        val falseMarker = guard.evaluate(GridPoint(58, 59), 1_650L)

        assertFalse("A 65-cell jump in 650 ms cannot be the player", falseMarker.accepted)
        assertTrue(requireNotNull(falseMarker.displacementCells) > requireNotNull(falseMarker.maximumAllowedCells))
    }

    @Test
    fun rejectsLargeJumpWithinOneSecond() {
        val guard = PlayerPositionContinuityGuard()
        guard.confirm(GridPoint(16, 36), 5_000L)

        assertFalse(guard.evaluate(GridPoint(33, 36), 5_940L).accepted)
    }

    @Test
    fun allowsPlausibleMovementAfterSufficientElapsedTime() {
        val guard = PlayerPositionContinuityGuard()
        guard.confirm(GridPoint(16, 36), 1_000L)

        assertTrue(guard.evaluate(GridPoint(23, 36), 2_200L).accepted)
    }

    @Test
    fun rejectsOutOfOrderCapturedFrames() {
        val guard = PlayerPositionContinuityGuard()
        guard.confirm(GridPoint(16, 36), 2_000L)

        assertFalse(guard.evaluate(GridPoint(16, 36), 1_999L).accepted)
    }

    @Test
    fun rejectedCandidateDoesNotMoveTheConfirmedAnchor() {
        val guard = PlayerPositionContinuityGuard()
        val confirmed = GridPoint(16, 36)
        guard.confirm(confirmed, 1_000L)

        guard.evaluate(GridPoint(58, 59), 1_650L)

        assertEquals(confirmed, guard.confirmedCell)
        assertEquals(1_000L, guard.confirmedAtMillis)
    }

    @Test
    fun longCaptureGapDoesNotAllowUnboundedPlayerTeleport() {
        val guard = PlayerPositionContinuityGuard()
        guard.confirm(GridPoint(24, 27), 1_000L)

        assertFalse(guard.evaluate(GridPoint(21, 2), 54_633L).accepted)
    }

    private fun assertEquals(expected: Any?, actual: Any?) {
        org.junit.Assert.assertEquals(expected, actual)
    }
}
