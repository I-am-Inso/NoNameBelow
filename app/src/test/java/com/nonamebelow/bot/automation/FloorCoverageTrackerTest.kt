package com.nonamebelow.bot.automation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FloorCoverageTrackerTest {
    private fun obstructionEvidence(
        reason: String = "Закрытая дверь подтверждена визуально",
        firstFrame: Long = 100L,
        secondFrame: Long = 101L,
    ) = ConfirmedObstructionEvidence(
        detectorId = "local-closed-door-v1",
        firstSourceFrameId = firstFrame,
        secondSourceFrameId = secondFrame,
        observedAtMillis = 1_010L,
        reason = reason,
    )

    @Test
    fun obstructionEvidenceRequiresTwoDistinctSourceFrames() {
        assertFailsWith<IllegalArgumentException> {
            obstructionEvidence(firstFrame = 100L, secondFrame = 100L)
        }
    }

    @Test
    fun fullClearDoesNotDescendWhileDiscoveredRoomsOrLootRemain() {
        val tracker = FloorCoverageTracker()
        tracker.discover("north-room", FloorObjectiveKind.ROOM, GridPoint(5, 2))
        tracker.discover("chest-1", FloorObjectiveKind.CHEST, GridPoint(4, 3))

        assertFalse(tracker.canDescend(stairsConfirmedReachable = true))
        tracker.complete("north-room")
        assertFalse(tracker.canDescend(stairsConfirmedReachable = true))
        tracker.complete("chest-1")
        assertFalse(tracker.canDescend(stairsConfirmedReachable = true))
        tracker.markFrontierScanComplete()
        assertTrue(tracker.canDescend(stairsConfirmedReachable = true))
        assertTrue(tracker.isPerfectClear)
        assertEquals(100, tracker.coveragePercent)
    }

    @Test
    fun confirmedBlockedFrontierDoesNotPreventFullClearAfterOtherWorkIsDone() {
        val tracker = FloorCoverageTracker()
        tracker.discover("north-room", FloorObjectiveKind.ROOM, GridPoint(5, 2))
        tracker.complete("north-room")
        tracker.discover("locked-door", FloorObjectiveKind.FRONTIER, GridPoint(8, 1))
        tracker.markBlocked("locked-door", obstructionEvidence())
        tracker.markFrontierScanComplete()

        assertTrue(tracker.canDescend(stairsConfirmedReachable = true))
        assertTrue(tracker.isFullClearSatisfied)
        assertEquals(0, tracker.unresolvedCount)
        // Informational completion percentage is not the FULL_CLEAR gate.
        assertEquals(50, tracker.coveragePercent)
    }

    @Test
    fun fullClearRejectsUncertainRequiredObjectiveAndAllowsExplicitOptionalWork() {
        val tracker = FloorCoverageTracker()
        tracker.discover("required-room", FloorObjectiveKind.ROOM, GridPoint(1, 1))
        tracker.markUncertain("required-room", "Occluded")
        tracker.discover("optional-chest", FloorObjectiveKind.CHEST, GridPoint(2, 1), required = false)
        tracker.applyEvidence(
            FloorCoverageEvidence(
                objectives = listOf(
                    FloorObjective(
                        "optional-chest", FloorObjectiveKind.CHEST, GridPoint(2, 1),
                        FloorObjectiveStatus.DISCOVERED, required = false,
                    ),
                ),
                frontierScanComplete = true,
                stairsConfirmedReachable = true,
            ),
        )
        assertFalse(tracker.canDescend(stairsConfirmedReachable = true))
        tracker.complete("required-room")
        assertTrue(tracker.canDescend(stairsConfirmedReachable = true))
        assertEquals(100, tracker.coveragePercent)
        assertEquals(0, tracker.unresolvedCount)
    }

    @Test
    fun everyUncompletedRequiredStatusBlocksFullClear() {
        for (status in listOf(
            FloorObjectiveStatus.DISCOVERED,
            FloorObjectiveStatus.IN_PROGRESS,
            FloorObjectiveStatus.UNCERTAIN,
        )) {
            val tracker = FloorCoverageTracker()
            tracker.applyEvidence(
                FloorCoverageEvidence(
                    objectives = listOf(
                        FloorObjective("required", FloorObjectiveKind.ROOM, null, status),
                    ),
                    frontierScanComplete = true,
                    stairsConfirmedReachable = true,
                ),
            )
            assertFalse(tracker.canDescend(stairsConfirmedReachable = true), "$status must block FULL_CLEAR")
        }
    }

    @Test
    fun blockedRequiredRoomStillPreventsFullClear() {
        val tracker = FloorCoverageTracker()
        tracker.discover("required-room", FloorObjectiveKind.ROOM, GridPoint(4, 4))
        tracker.markBlocked("required-room", obstructionEvidence("Комната недоступна, но это не доказывает закрытый проход"))
        tracker.markFrontierScanComplete()

        assertFalse(tracker.canDescend(stairsConfirmedReachable = true))
        assertEquals(1, tracker.unresolvedCount)
    }

    @Test
    fun uncertainFrontierStillPreventsFullClear() {
        val tracker = FloorCoverageTracker()
        tracker.discover("uncertain-frontier", FloorObjectiveKind.FRONTIER, GridPoint(8, 1))
        tracker.markUncertain("uncertain-frontier", "Результат исследования не подтверждён")
        tracker.markFrontierScanComplete()

        assertFalse(tracker.canDescend(stairsConfirmedReachable = true))
        assertEquals(1, tracker.unresolvedCount)
    }

    @Test
    fun uncertainRequiredObjectiveCanReturnToInProgressWhenExplicitlyRechecked() {
        val tracker = FloorCoverageTracker()
        tracker.applyEvidence(
            FloorCoverageEvidence(
                objectives = listOf(
                    FloorObjective("room-a", FloorObjectiveKind.ROOM, GridPoint(2, 2), FloorObjectiveStatus.UNCERTAIN, "Occluded"),
                ),
                frontierScanComplete = false,
                stairsConfirmedReachable = false,
            ),
        )

        tracker.applyEvidence(
            FloorCoverageEvidence(
                objectives = listOf(
                    FloorObjective("room-a", FloorObjectiveKind.ROOM, GridPoint(2, 2), FloorObjectiveStatus.IN_PROGRESS, "Recheck started"),
                ),
                frontierScanComplete = false,
                stairsConfirmedReachable = false,
            ),
        )

        assertEquals(FloorObjectiveStatus.IN_PROGRESS, tracker.objectives.single().status)
        assertEquals(1, tracker.unresolvedCount)
        assertFalse(tracker.canDescend(stairsConfirmedReachable = true))
    }

    @Test
    fun freeFormBlockedFrontierReasonCannotProveAnActualObstruction() {
        for (reason in listOf(null, "Нет движения после тайм-аута")) {
            val tracker = FloorCoverageTracker()
            tracker.applyEvidence(
                FloorCoverageEvidence(
                    objectives = listOf(
                        FloorObjective(
                            "room:done", FloorObjectiveKind.ROOM, GridPoint(1, 1),
                            FloorObjectiveStatus.COMPLETED,
                        ),
                        FloorObjective(
                            "frontier:unverified", FloorObjectiveKind.FRONTIER, GridPoint(2, 1),
                            FloorObjectiveStatus.BLOCKED, detail = reason,
                        ),
                    ),
                    frontierScanComplete = true,
                    stairsConfirmedReachable = true,
                ),
            )

            assertFalse(
                tracker.canDescend(stairsConfirmedReachable = true),
                "A free-form reason must not turn a frontier into a confirmed obstruction: $reason",
            )
            assertEquals(1, tracker.unresolvedCount)
        }
    }

    @Test
    fun blockedFrontierCanBeReopenedWhenFreshRouteEvidenceSelectsItAgain() {
        val tracker = FloorCoverageTracker()
        tracker.applyEvidence(
            FloorCoverageEvidence(
                objectives = listOf(
                    FloorObjective(
                        "frontier-a", FloorObjectiveKind.FRONTIER, GridPoint(8, 3),
                        FloorObjectiveStatus.BLOCKED, "Closed door",
                        obstructionEvidence = obstructionEvidence("Closed door"),
                    ),
                ),
                frontierScanComplete = true,
                stairsConfirmedReachable = true,
            ),
        )
        assertEquals(0, tracker.unresolvedCount)

        tracker.applyEvidence(
            FloorCoverageEvidence(
                objectives = listOf(
                    FloorObjective("frontier-a", FloorObjectiveKind.FRONTIER, GridPoint(8, 3), FloorObjectiveStatus.IN_PROGRESS, "Route is reachable again"),
                ),
                frontierScanComplete = false,
                stairsConfirmedReachable = true,
            ),
        )

        assertEquals(FloorObjectiveStatus.IN_PROGRESS, tracker.objectives.single().status)
        assertEquals(1, tracker.unresolvedCount)
        assertFalse(tracker.canDescend(stairsConfirmedReachable = true))
    }

    @Test
    fun fastExitCanDescendWithoutClearingEveryRoom() {
        val tracker = FloorCoverageTracker(FloorExplorationMode.FAST_EXIT)
        tracker.discover("side-room", FloorObjectiveKind.ROOM, GridPoint(3, 7))

        assertFalse(tracker.canDescend(stairsConfirmedReachable = false))
        assertTrue(tracker.canDescend(stairsConfirmedReachable = true))
        assertFalse(tracker.isPerfectClear)
    }

    @Test
    fun newlyDiscoveredObjectivesDoNotErasePreviouslyCompletedWork() {
        val tracker = FloorCoverageTracker()
        tracker.discover("room-a", FloorObjectiveKind.ROOM, GridPoint(1, 1))
        tracker.complete("room-a")
        tracker.discover("room-b", FloorObjectiveKind.ROOM, GridPoint(2, 1))

        assertEquals(FloorObjectiveStatus.COMPLETED, tracker.objectives.first { it.id == "room-a" }.status)
        assertEquals(1, tracker.unresolvedCount)
        assertFalse(tracker.canDescend(stairsConfirmedReachable = true))
    }


    @Test
    fun emptyLedgerIsNotEvidenceOfFullClearOrPermissionToDescend() {
        val tracker = FloorCoverageTracker()
        assertFalse(tracker.isPerfectClear)
        assertEquals(0, tracker.coveragePercent)
        assertFalse(tracker.canDescend(stairsConfirmedReachable = true))
    }

    @Test
    fun discoveringNewFrontierInvalidatesPreviousExhaustionEvidence() {
        val tracker = FloorCoverageTracker()
        tracker.markFrontierScanComplete()
        assertTrue(tracker.isFrontierScanComplete)

        tracker.discover("new-frontier", FloorObjectiveKind.FRONTIER, GridPoint(7, 2))
        assertFalse(tracker.isFrontierScanComplete)
        assertFalse(tracker.canDescend(stairsConfirmedReachable = true))
    }

    @Test
    fun observedEvidenceMergesAndUnfinishedFrontierInvalidatesExhaustion() {
        val tracker = FloorCoverageTracker()
        val room = FloorObjective("room-a", FloorObjectiveKind.ROOM, GridPoint(1, 1), FloorObjectiveStatus.COMPLETED)
        tracker.applyEvidence(FloorCoverageEvidence(listOf(room), frontierScanComplete = true, stairsConfirmedReachable = true))
        assertTrue(tracker.canDescend(stairsConfirmedReachable = true))
        assertTrue(tracker.isPerfectClear)

        val frontier = FloorObjective("frontier-b", FloorObjectiveKind.FRONTIER, GridPoint(2, 1), FloorObjectiveStatus.DISCOVERED)
        tracker.applyEvidence(FloorCoverageEvidence(listOf(frontier), frontierScanComplete = true, stairsConfirmedReachable = true))
        assertFalse(tracker.canDescend(stairsConfirmedReachable = true))
        assertFalse(tracker.isPerfectClear)
        assertEquals(1, tracker.unresolvedCount)
    }

    @Test
    fun repeatedEvidenceCannotRegressCompletedOrTerminalObjectiveStates() {
        val tracker = FloorCoverageTracker()
        tracker.applyEvidence(
            FloorCoverageEvidence(
                objectives = listOf(
                    FloorObjective("room-a", FloorObjectiveKind.ROOM, GridPoint(1, 1), FloorObjectiveStatus.COMPLETED),
                    FloorObjective(
                        "door-b", FloorObjectiveKind.FRONTIER, GridPoint(2, 1),
                        FloorObjectiveStatus.BLOCKED, "Key required",
                        obstructionEvidence = obstructionEvidence("Key-locked door"),
                    ),
                    FloorObjective("room-c", FloorObjectiveKind.ROOM, GridPoint(3, 1), FloorObjectiveStatus.IN_PROGRESS),
                ),
                frontierScanComplete = false,
                stairsConfirmedReachable = false,
            ),
        )

        tracker.applyEvidence(
            FloorCoverageEvidence(
                objectives = listOf(
                    FloorObjective("room-a", FloorObjectiveKind.ROOM, GridPoint(1, 1), FloorObjectiveStatus.DISCOVERED),
                    FloorObjective("door-b", FloorObjectiveKind.FRONTIER, GridPoint(2, 1), FloorObjectiveStatus.DISCOVERED),
                    FloorObjective("room-c", FloorObjectiveKind.ROOM, GridPoint(3, 1), FloorObjectiveStatus.DISCOVERED),
                ),
                frontierScanComplete = false,
                stairsConfirmedReachable = false,
            ),
        )

        assertEquals(FloorObjectiveStatus.COMPLETED, tracker.objectives.first { it.id == "room-a" }.status)
        assertEquals(FloorObjectiveStatus.BLOCKED, tracker.objectives.first { it.id == "door-b" }.status)
        assertEquals("Key required", tracker.objectives.first { it.id == "door-b" }.detail)
        assertEquals(FloorObjectiveStatus.IN_PROGRESS, tracker.objectives.first { it.id == "room-c" }.status)

        tracker.applyEvidence(
            FloorCoverageEvidence(
                objectives = listOf(
                    FloorObjective("door-b", FloorObjectiveKind.FRONTIER, GridPoint(2, 1), FloorObjectiveStatus.COMPLETED),
                ),
                frontierScanComplete = true,
                stairsConfirmedReachable = false,
            ),
        )
        assertEquals(FloorObjectiveStatus.COMPLETED, tracker.objectives.first { it.id == "door-b" }.status)
        assertEquals(null, tracker.objectives.first { it.id == "door-b" }.detail)
    }


    @Test
    fun weakLaterFrameCannotRegressConfirmedFrontierExhaustion() {
        val tracker = FloorCoverageTracker()
        tracker.applyEvidence(
            FloorCoverageEvidence(
                objectives = listOf(
                    FloorObjective("room-a", FloorObjectiveKind.ROOM, GridPoint(1, 1), FloorObjectiveStatus.COMPLETED),
                ),
                frontierScanComplete = true,
                stairsConfirmedReachable = true,
            ),
        )
        assertTrue(tracker.isFrontierScanComplete)

        // A transient frame can lose the positive scan cue without discovering
        // any new frontier. It must not reopen the already exhausted floor.
        tracker.applyEvidence(
            FloorCoverageEvidence(
                objectives = listOf(
                    FloorObjective("room-a", FloorObjectiveKind.ROOM, GridPoint(1, 1), FloorObjectiveStatus.DISCOVERED),
                ),
                frontierScanComplete = false,
                stairsConfirmedReachable = false,
            ),
        )

        assertTrue(tracker.isFrontierScanComplete)
        assertTrue(tracker.canDescend(stairsConfirmedReachable = true))
        assertEquals(FloorObjectiveStatus.COMPLETED, tracker.objectives.single().status)
    }

    @Test
    fun emptyLedgerCannotDescendEvenWhenFrontierScanSaysComplete() {
        val tracker = FloorCoverageTracker()
        tracker.markFrontierScanComplete()

        assertFalse(tracker.isPerfectClear)
        assertFalse(tracker.canDescend(stairsConfirmedReachable = true))
    }

    @Test
    fun floorResetClearsOnlyTheCurrentCoverageLedger() {
        val tracker = FloorCoverageTracker()
        tracker.discover("room-a", FloorObjectiveKind.ROOM, GridPoint(1, 1))
        tracker.complete("room-a")
        tracker.resetForNewFloor()

        assertTrue(tracker.objectives.isEmpty())
        assertFalse(tracker.isPerfectClear)
        assertEquals(0, tracker.coveragePercent)
    }
}
