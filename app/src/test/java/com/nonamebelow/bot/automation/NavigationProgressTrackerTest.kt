package com.nonamebelow.bot.automation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NavigationProgressTrackerTest {
    @Test
    fun confirmedExpectedMoveResetsNoProgressAndRemembersVisitedCell() {
        val tracker = NavigationProgressTracker(maxConsecutiveNoProgressActions = 3)
        val start = GridPoint(1, 1)
        val next = GridPoint(2, 1)

        assertEquals(NavigationProgressDecision.WAITING, tracker.observe(start, mapRevision = 4L))
        assertTrue(tracker.expectTransition(start, next, mapRevision = 4L))
        assertEquals(NavigationProgressDecision.PROGRESSED, tracker.observe(next, mapRevision = 4L))
        assertEquals(next, tracker.lastConfirmedPlayerCell)
        assertTrue(next in tracker.visitedCells)
        assertEquals(0, tracker.consecutiveNoProgressActions)
    }

    @Test
    fun failedTransitionRemainsBlockedAcrossIncrementalMapRevisions() {
        val tracker = NavigationProgressTracker()
        val start = GridPoint(1, 1)
        val blocked = GridPoint(2, 1)

        assertEquals(NavigationProgressDecision.WAITING, tracker.observe(start, 7L))
        assertTrue(tracker.expectTransition(start, blocked, 7L))
        assertEquals(NavigationProgressDecision.NO_PROGRESS, tracker.observe(start, 7L))
        assertTrue(tracker.isEdgeBlocked(start, blocked, 7L))
        assertFalse(tracker.expectTransition(start, blocked, 7L))

        assertTrue(tracker.isEdgeBlocked(start, blocked, 8L))
        assertFalse(tracker.expectTransition(start, blocked, 8L))
        // A failed A→B edge does not block the reverse B→A edge.
        assertFalse(tracker.isEdgeBlocked(blocked, start, 8L))
    }

    @Test
    fun freshObservationCanProvePreviouslyFailedEdgeTraversable() {
        val tracker = NavigationProgressTracker()
        val start = GridPoint(0, 0)
        val next = GridPoint(1, 0)

        tracker.observe(start, 2L)
        tracker.expectTransition(start, next, 2L)
        tracker.markEdgeTraversable(start, next, 2L)

        assertFalse(tracker.isEdgeBlocked(start, next, 2L))
        assertTrue(tracker.expectTransition(start, next, 2L))
    }

    @Test
    fun missingPlayerPausesAndNeverReusesStalePosition() {
        val tracker = NavigationProgressTracker()
        val start = GridPoint(0, 0)
        tracker.observe(start, 1L)
        tracker.expectTransition(start, GridPoint(1, 0), 1L)

        assertEquals(NavigationProgressDecision.PAUSE, tracker.observe(null, 1L))
        assertNull(tracker.lastConfirmedPlayerCell)
    }

    @Test
    fun repeatedNoProgressActionsEventuallyPause() {
        val tracker = NavigationProgressTracker(maxConsecutiveNoProgressActions = 2)
        val start = GridPoint(0, 0)

        tracker.observe(start, 1L)
        tracker.expectTransition(start, GridPoint(1, 0), 1L)
        assertEquals(NavigationProgressDecision.NO_PROGRESS, tracker.observe(start, 1L))
        tracker.expectTransition(start, GridPoint(0, 1), 1L)
        assertEquals(NavigationProgressDecision.PAUSE, tracker.observe(start, 1L))
        assertEquals(2, tracker.consecutiveNoProgressActions)
    }

    @Test
    fun incrementalMapRevealPreservesFailedEdgesAndVisitedHistory() {
        val tracker = NavigationProgressTracker()
        val start = GridPoint(0, 0)
        val blocked = GridPoint(1, 0)

        tracker.observe(start, 3L)
        assertTrue(tracker.expectTransition(start, blocked, 3L))
        assertEquals(NavigationProgressDecision.NO_PROGRESS, tracker.observe(start, 3L))
        assertTrue(start in tracker.visitedCells)
        assertTrue(tracker.isEdgeBlocked(start, blocked, 3L))

        // A newly revealed area changes mapRevision but does not mean a new floor.
        tracker.observe(start, 4L)
        assertTrue(tracker.isEdgeBlocked(start, blocked, 4L))
        assertTrue(start in tracker.visitedCells)
        assertFalse(tracker.expectTransition(start, blocked, 4L))
    }

    @Test
    fun explicitNewFloorResetClearsVisitsAndFailedEdges() {
        val tracker = NavigationProgressTracker()
        val start = GridPoint(0, 0)
        val blocked = GridPoint(1, 0)

        tracker.observe(start, 3L)
        tracker.expectTransition(start, blocked, 3L)
        tracker.observe(start, 3L)
        assertTrue(start in tracker.visitedCells)
        assertTrue(tracker.isEdgeBlocked(start, blocked, 3L))

        tracker.resetForNewFloor()

        assertTrue(tracker.visitedCells.isEmpty())
        assertNull(tracker.lastConfirmedPlayerCell)
        assertFalse(tracker.isEdgeBlocked(start, blocked, 3L))
        assertEquals(0, tracker.consecutiveNoProgressActions)
    }

    @Test
    fun deferredMinimapDestinationsPersistAcrossMapRevisionsAndClearOnNewFloor() {
        val tracker = NavigationProgressTracker()
        val player = GridPoint(2, 2)
        val destination = GridPoint(3, 2)

        tracker.observe(player, 10L)
        tracker.deferMinimapDestination(destination)

        assertEquals(setOf(destination), tracker.deferredMinimapDestinations)
        assertFalse(tracker.isEdgeBlocked(player, destination, 10L))

        tracker.observe(player, 11L)
        assertEquals(
            setOf(destination),
            tracker.deferredMinimapDestinations,
            "A map reveal is not a floor transition and must not erase deferred terminals",
        )

        tracker.resetForNewFloor()
        assertTrue(tracker.deferredMinimapDestinations.isEmpty())
    }
}
