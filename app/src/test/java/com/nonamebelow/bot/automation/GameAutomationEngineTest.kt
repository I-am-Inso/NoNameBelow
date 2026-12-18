package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.InputController
import com.nonamebelow.bot.platform.InputResult
import com.nonamebelow.bot.platform.FramePixelPoint
import com.nonamebelow.bot.platform.NormalizedPoint
import com.nonamebelow.bot.platform.ScreenFrame
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class GameAutomationEngineTest {

    @Test
    fun floorMapFramesMayApplyTheirCoverageEvidence() = runBlocking {
        val now = 1_000L
        val coverage = FloorCoverageTracker()
        val evidence = FloorCoverageEvidence(
            objectives = listOf(
                FloorObjective("room:valid-map", FloorObjectiveKind.ROOM, GridPoint(4, 5), FloorObjectiveStatus.COMPLETED),
            ),
            frontierScanComplete = true,
            stairsConfirmedReachable = true,
        )
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer {
                GameObservation(
                    state = GameState.FLOOR_MAP,
                    stateConfidence = 0.95f,
                    targets = emptyList(),
                    capturedAtMillis = it.capturedAtMillis,
                    frameWidth = 100,
                    frameHeight = 100,
                    floorCoverageEvidence = evidence,
                )
            },
            policy = GameAutomationPolicy(),
            input = RecordingInput(),
            events = AutomationEventSink {},
            clockMillis = { now },
            floorCoverageTracker = coverage,
        )
        engine.start()
        engine.process(frame(now))

        assertEquals(1, coverage.objectives.size)
        assertTrue(coverage.isFullClearSatisfied, "Fresh FLOOR_MAP evidence should still be accepted")
    }

    @Test
    fun unknownFramesCannotMutateFloorCoverageOrSemanticGraph() = runBlocking {
        var now = 1_000L
        var currentFloorSessionId = 0L
        val coverage = FloorCoverageTracker()
        val untrustedEvidence = FloorCoverageEvidence(
            objectives = listOf(FloorObjective("room:unknown-frame", FloorObjectiveKind.ROOM, GridPoint(4, 5), FloorObjectiveStatus.COMPLETED)),
            frontierScanComplete = true,
            stairsConfirmedReachable = true,
        )
        val recognizer = object : GameScreenRecognizer, SemanticFloorSessionAwareRecognizer {
            override fun updateSemanticFloorSession(floorSessionId: Long) { currentFloorSessionId = floorSessionId }
            override suspend fun recognize(frame: ScreenFrame) = GameObservation(
                state = GameState.UNKNOWN, stateConfidence = 0f, targets = emptyList(),
                capturedAtMillis = frame.capturedAtMillis, frameWidth = 100, frameHeight = 100,
                floorCoverageEvidence = untrustedEvidence,
                semanticObservations = listOf(SemanticCandidateObservation(
                    currentFloorSessionId, SemanticNodeKind.ROOM, "room:unknown-frame", GridPoint(4, 5),
                    SemanticEvidence(frame.capturedAtMillis, SemanticEvidenceState.CONFIRMED, 1f, frame.capturedAtMillis, "test-detector"),
                )),
            )
        }
        val engine = GameAutomationEngine(
            recognizer, GameAutomationPolicy(), RecordingInput(), AutomationEventSink {}, { now },
            floorCoverageTracker = coverage,
        )
        engine.start()
        engine.process(frame(now))
        now += 1_000L
        engine.process(frame(now))
        assertTrue(coverage.objectives.isEmpty(), "UNKNOWN evidence must not enter the floor ledger")
        assertTrue(!coverage.isFullClearSatisfied, "UNKNOWN evidence must not authorize FULL_CLEAR")
        assertTrue(engine.semanticGraphSnapshot().nodes.isEmpty(), "UNKNOWN evidence must not create semantic nodes")
    }

    @Test
    fun combatFramesCannotAddNewFloorObjectivesOrSemanticNodes() = runBlocking {
        var now = 1_000L
        var currentFloorSessionId = 0L
        val coverage = FloorCoverageTracker()
        val untrustedEvidence = FloorCoverageEvidence(
            objectives = listOf(FloorObjective("room:combat-frame", FloorObjectiveKind.ROOM, GridPoint(7, 8), FloorObjectiveStatus.COMPLETED)),
            frontierScanComplete = true,
            stairsConfirmedReachable = true,
        )
        val recognizer = object : GameScreenRecognizer, SemanticFloorSessionAwareRecognizer {
            override fun updateSemanticFloorSession(floorSessionId: Long) { currentFloorSessionId = floorSessionId }
            override suspend fun recognize(frame: ScreenFrame) = GameObservation(
                state = GameState.COMBAT, stateConfidence = 0.96f, targets = emptyList(),
                capturedAtMillis = frame.capturedAtMillis, frameWidth = 100, frameHeight = 100,
                floorCoverageEvidence = untrustedEvidence,
                semanticObservations = listOf(SemanticCandidateObservation(
                    currentFloorSessionId, SemanticNodeKind.ROOM, "room:combat-frame", GridPoint(7, 8),
                    SemanticEvidence(frame.capturedAtMillis, SemanticEvidenceState.CONFIRMED, 1f, frame.capturedAtMillis, "test-detector"),
                )),
            )
        }
        val engine = GameAutomationEngine(
            recognizer, GameAutomationPolicy(), RecordingInput(), AutomationEventSink {}, { now },
            floorCoverageTracker = coverage,
        )
        engine.start()
        engine.process(frame(now))
        now += 1_000L
        engine.process(frame(now))
        assertTrue(coverage.objectives.isEmpty(), "COMBAT evidence must not enter the floor ledger")
        assertTrue(!coverage.isFullClearSatisfied, "COMBAT evidence must not authorize FULL_CLEAR")
        assertTrue(engine.semanticGraphSnapshot().nodes.isEmpty(), "COMBAT evidence must not create semantic nodes")
    }

    @Test
    fun combatHudReadingsCannotConfirmFloorTransitionOrResetCoverage() = runBlocking {
        var now = 1_000L
        var state = GameState.FLOOR_MAP
        var reading = requireNotNull(FloorHudTextParser.parse("T2", "I", "/10", 0.95f))
        val coverage = FloorCoverageTracker()
        val events = mutableListOf<AutomationEvent>()
        val recognizer = GameScreenRecognizer { frame ->
            GameObservation(
                state = state,
                stateConfidence = if (state == GameState.COMBAT) 0.96f else 0.95f,
                targets = emptyList(),
                capturedAtMillis = frame.capturedAtMillis,
                frameWidth = 100,
                frameHeight = 100,
                floorHudReading = reading.copy(confidence = 0.99f, sourceFrameTimestampMillis = frame.capturedAtMillis),
            )
        }
        val engine = GameAutomationEngine(
            recognizer = recognizer,
            policy = GameAutomationPolicy(),
            input = RecordingInput(),
            events = AutomationEventSink { events += it },
            clockMillis = { now },
            floorCoverageTracker = coverage,
        )
        engine.start()
        engine.process(frame(now))
        now += 1_000L
        engine.process(frame(now))
        coverage.discover("room:keep", FloorObjectiveKind.ROOM, GridPoint(4, 5))

        reading = requireNotNull(FloorHudTextParser.parse("T2", "II", "/10", 0.95f))
        state = GameState.COMBAT
        now += 1_000L
        engine.process(frame(now))
        now += 1_000L
        engine.process(frame(now))

        assertEquals("room:keep", coverage.objectives.single().id)
        assertTrue(events.none { it.name == "FLOOR_CHANGED" }, "Combat HUD pixels must not reset floor state")

        state = GameState.FLOOR_MAP
        now += 1_000L
        engine.process(frame(now))
        assertEquals("room:keep", coverage.objectives.single().id, "One map frame after combat is not enough")
        now += 1_000L
        engine.process(frame(now))
        assertTrue(coverage.objectives.isEmpty(), "Two consecutive map frames may confirm the actual floor change")
        assertTrue(events.any { it.name == "FLOOR_CHANGED" })
    }

    @Test
    fun semanticGraphConfirmsOnTwoFramesSurvivesCombatAndResetsOnlyOnConfirmedFloorChange() = runBlocking {
        var now = 1_000L
        var identity = requireNotNull(FloorHudTextParser.parse("T2", "I", "/10", 0.95f))
        var sessionId = 0L
        var state = GameState.FLOOR_MAP
        var emitSemantic = true
        val recognizer = object : GameScreenRecognizer, SemanticFloorSessionAwareRecognizer {
            override fun updateSemanticFloorSession(floorSessionId: Long) { sessionId = floorSessionId }
            override suspend fun recognize(frame: ScreenFrame): GameObservation {
                val evidence = if (emitSemantic && state == GameState.FLOOR_MAP) listOf(
                    SemanticCandidateObservation(
                        floorSessionId = sessionId,
                        kind = SemanticNodeKind.ROOM,
                        associationKey = "room:north",
                        cell = GridPoint(4, 5),
                        evidence = SemanticEvidence(
                            sourceFrameId = frame.capturedAtMillis,
                            state = SemanticEvidenceState.CONFIRMED,
                            quality = 0.95f,
                            observedAtMillis = frame.capturedAtMillis,
                            detectorId = "test-room-detector",
                        ),
                    ),
                ) else emptyList()
                return GameObservation(
                    state = state,
                    stateConfidence = if (state == GameState.COMBAT) 0.96f else 0.95f,
                    targets = emptyList(),
                    capturedAtMillis = frame.capturedAtMillis,
                    frameWidth = 100,
                    frameHeight = 100,
                    floorHudReading = identity,
                    semanticObservations = evidence,
                )
            }
        }
        val engine = GameAutomationEngine(
            recognizer = recognizer,
            policy = GameAutomationPolicy(),
            input = RecordingInput(),
            events = AutomationEventSink {},
            clockMillis = { now },
        )
        engine.start()
        engine.process(frame(now))
        now += 1_000L
        engine.process(frame(now))
        assertEquals(1, engine.semanticGraphSnapshot().nodes.size)

        emitSemantic = false
        state = GameState.COMBAT
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertEquals(1, engine.semanticGraphSnapshot().nodes.size, "combat must preserve floor-local semantic state")

        state = GameState.FLOOR_MAP
        identity = requireNotNull(FloorHudTextParser.parse("T2", "II", "/10", 0.95f))
        now += 1_000L
        engine.process(frame(now))
        now += 1_000L
        engine.process(frame(now))
        assertTrue(engine.semanticGraphSnapshot().nodes.isEmpty(), "only a confirmed floor identity transition resets the graph")
        assertTrue(sessionId > 0L)
    }

    @Test
    fun incrementalMapRevisionPreservesSemanticGraphCoverageAndNavigationMemory() = runBlocking {
        var now = 1_000L
        var mapRevision = 1L
        var sessionId = 0L
        var emitSemanticEvidence = true
        val start = GridPoint(3, 4)
        val failedDestination = GridPoint(4, 4)
        val navigation = NavigationProgressTracker()
        val coverage = FloorCoverageTracker()
        val recognizer = object : GameScreenRecognizer, SemanticFloorSessionAwareRecognizer {
            override fun updateSemanticFloorSession(floorSessionId: Long) {
                sessionId = floorSessionId
            }

            override suspend fun recognize(frame: ScreenFrame): GameObservation {
                val semantic = if (emitSemanticEvidence) listOf(
                    SemanticCandidateObservation(
                        floorSessionId = sessionId,
                        kind = SemanticNodeKind.ROOM,
                        associationKey = "room:north",
                        cell = start,
                        evidence = SemanticEvidence(
                            sourceFrameId = frame.capturedAtMillis,
                            state = SemanticEvidenceState.CONFIRMED,
                            quality = 0.95f,
                            observedAtMillis = frame.capturedAtMillis,
                            detectorId = "test-room-detector",
                        ),
                    ),
                ) else emptyList()
                return GameObservation(
                    state = GameState.FLOOR_MAP,
                    stateConfidence = 0.95f,
                    targets = emptyList(),
                    capturedAtMillis = frame.capturedAtMillis,
                    frameWidth = 100,
                    frameHeight = 100,
                    navigationProposal = NavigationProposal(
                        start = start,
                        nextStep = start,
                        goal = start,
                        reachable = true,
                        mapConfidence = 0.95f,
                        playerConfidence = 0.95f,
                        targetConfidence = 0.95f,
                        mapRevision = mapRevision,
                        sourceFrameTimestampMillis = frame.capturedAtMillis,
                    ),
                    semanticObservations = semantic,
                )
            }
        }
        val engine = GameAutomationEngine(
            recognizer = recognizer,
            policy = GameAutomationPolicy(),
            input = RecordingInput(),
            events = AutomationEventSink {},
            clockMillis = { now },
            navigationTracker = navigation,
            floorCoverageTracker = coverage,
        )
        engine.start()

        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertEquals(1, engine.semanticGraphSnapshot().nodes.size)
        assertEquals(FloorObjectiveKind.ROOM, coverage.objectives.single().kind)

        assertTrue(navigation.expectTransition(start, failedDestination, mapRevision))
        assertEquals(NavigationProgressDecision.NO_PROGRESS, navigation.observe(start, mapRevision))
        assertTrue(NavigationEdge(start, failedDestination) in navigation.failedDirectedEdges)

        emitSemanticEvidence = false
        mapRevision++
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)

        assertEquals(1, engine.semanticGraphSnapshot().nodes.size, "Incremental reveal is not a new floor")
        assertEquals(FloorObjectiveKind.ROOM, coverage.objectives.single().kind)
        assertTrue(start in navigation.visitedCells)
        assertTrue(
            NavigationEdge(start, failedDestination) in navigation.failedDirectedEdges,
            "A new map revision must not erase a previously failed directed edge",
        )
    }

    @Test
    fun resumePreservesVisitedCellsAndFailedDirectedEdges() = runBlocking {
        val tracker = NavigationProgressTracker()
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer { observation(GridPoint(1, 1), GridPoint(2, 1), NormalizedPoint(0.2f, 0.7f)) },
            policy = GameAutomationPolicy(),
            input = RecordingInput(),
            events = AutomationEventSink {},
            clockMillis = { 1_000L },
            navigationTracker = tracker,
        )
        engine.start()
        val deferredDestination = GridPoint(3, 3)
        tracker.deferMinimapDestination(deferredDestination)
        val start = GridPoint(1, 1)
        val blocked = GridPoint(2, 1)
        tracker.observe(start, 1L)
        assertTrue(tracker.expectTransition(start, blocked, 1L))
        assertEquals(NavigationProgressDecision.NO_PROGRESS, tracker.observe(start, 1L))

        engine.resume()

        assertTrue(start in tracker.visitedCells)
        assertTrue(NavigationEdge(start, blocked) in tracker.failedDirectedEdges)
        assertTrue(deferredDestination in tracker.deferredMinimapDestinations)
    }

    @Test
    fun confirmedFloorChangeClearsAllFloorMemoryAndWaitsForFreshMap() = runBlocking {
        var now = 1_000L
        var reading = requireNotNull(FloorHudTextParser.parse("T2", "I", "/10", 0.95f))
        var recognizerResets = 0
        val tracker = NavigationProgressTracker()
        val recognizer = object : GameScreenRecognizer, NavigationMemoryAwareRecognizer {
            override fun updateNavigationMemory(visitedCells: Set<GridPoint>, failedEdges: Set<NavigationEdge>) = Unit
            override fun resetNavigationMemoryForNewFloor() { recognizerResets++ }
            override suspend fun recognize(frame: ScreenFrame) = GameObservation(
                state = GameState.FLOOR_MAP,
                stateConfidence = 0.95f,
                targets = emptyList(),
                capturedAtMillis = frame.capturedAtMillis,
                frameWidth = 100,
                frameHeight = 100,
                floorHudReading = reading,
            )
        }
        val input = RecordingInput()
        val engine = GameAutomationEngine(
            recognizer = recognizer,
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink {},
            clockMillis = { now },
            navigationTracker = tracker,
        )
        engine.start()
        tracker.observe(GridPoint(8, 8), 1L)
        assertEquals(1, recognizerResets)

        engine.process(frame(now))
        now += 1_000L
        engine.process(frame(now)) // initializes T2 / I / 10 after two stable readings
        reading = requireNotNull(FloorHudTextParser.parse("T2", "II", "/10", 0.95f))
        now += 1_000L
        engine.process(frame(now)) // first candidate for the next floor
        now += 1_000L
        val transition = engine.process(frame(now))

        assertIs<BotCommand.Wait>(transition.command)
        assertTrue((transition.command as BotCommand.Wait).reason.contains("свежую мини-карту"))
        assertEquals(2, recognizerResets)
        assertTrue(tracker.visitedCells.isEmpty())
        assertTrue(input.points.isEmpty())
    }

    @Test
    fun reachingOneFrontierAllowsASecondDifferentFrontierTap() = runBlocking {
        var now = 1_000L
        var current = observation(start = GridPoint(1, 1), goal = GridPoint(2, 1), point = NormalizedPoint(0.20f, 0.70f))
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer { current },
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
        )
        engine.start()

        val first = engine.process(frame(now))
        assertIs<BotCommand.Tap>(first.command)
        assertEquals(1, input.points.size)
        assertEquals(1, input.tapCount, "A frontier direction must use tapFramePixel")
        assertTrue(events.last { it.name == "ACTION_DISPATCHED" }.detail.contains("mode=GAME_FIELD_TAP"))

        now = 3_000L
        current = observation(start = GridPoint(2, 1), goal = GridPoint(3, 1), point = NormalizedPoint(0.30f, 0.70f))
        val second = engine.process(frame(now))
        assertIs<BotCommand.Tap>(second.command)
        assertEquals(2, input.points.size)
        assertEquals(2, input.tapCount, "Each frontier direction must be a separate frame-bound tap")
        assertTrue(events.last { it.name == "ACTION_DISPATCHED" }.detail.contains("mode=GAME_FIELD_TAP"))
        assertEquals(FramePixelPoint(30, 69, 100, 100), input.points.last())
    }

    @Test
    fun movementTimeoutHaltsFurtherInput() = runBlocking {
        var now = 1_000L
        var current = observation(start = GridPoint(1, 1), goal = GridPoint(2, 1), point = NormalizedPoint(0.20f, 0.70f))
        val input = RecordingInput()
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer { current },
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink {},
            clockMillis = { now },
        )
        engine.start()
        assertIs<BotCommand.Tap>(engine.process(frame(now)).command)

        now = 16_000L
        current = current.copy(capturedAtMillis = now)
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)

        now = 18_000L
        current = current.copy(capturedAtMillis = now)
        assertIs<BotCommand.Pause>(engine.process(frame(now)).command)
        assertEquals(1, input.points.size)
    }

    @Test
    fun minimapTravelAcceptsIntermediateProgressButStopsAfterNoProgressTimeout() = runBlocking {
        var now = 1_000L
        var current = minimapObservation(GridPoint(1, 1), GridPoint(5, 1), now)
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer { current },
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
        )
        engine.start()

        val first = engine.process(frame(now))
        val tap = assertIs<BotCommand.Tap>(first.command)
        assertEquals(GameTarget.MINIMAP_DESTINATION, tap.target)
        assertEquals(1, input.points.size)

        now = 5_000L
        current = minimapObservation(GridPoint(3, 1), GridPoint(5, 1), now)
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertEquals("MOVEMENT_PROGRESS", events.last { it.name == "MOVEMENT_PROGRESS" }.name)

        now = 19_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)

        now = 21_000L
        assertIs<BotCommand.Pause>(engine.process(frame(now)).command)
        assertEquals(1, input.points.size)
    }


    @Test
    fun failedGameFieldEdgeIsRememberedAndNextFrameReplansAroundIt() = runBlocking {
        var now = 1_000L
        val start = GridPoint(1, 1)
        val blocked = GridPoint(2, 1)
        val alternate = GridPoint(1, 2)
        val input = RecordingInput()
        var receivedFailedEdges = emptySet<NavigationEdge>()
        val recognizer = object : GameScreenRecognizer, NavigationMemoryAwareRecognizer {
            override fun updateNavigationMemory(visitedCells: Set<GridPoint>, failedEdges: Set<NavigationEdge>) {
                receivedFailedEdges = failedEdges
            }

            override suspend fun recognize(frame: ScreenFrame): GameObservation {
                val target = if (NavigationEdge(start, blocked) in receivedFailedEdges) alternate else blocked
                val targetPoint = if (target == blocked) NormalizedPoint(0.20f, 0.70f) else NormalizedPoint(0.30f, 0.70f)
                return observation(start, target, targetPoint).copy(
                    navigationProposal = NavigationProposal(
                        start = start,
                        nextStep = target,
                        goal = target,
                        reachable = true,
                        mapConfidence = 0.95f,
                        playerConfidence = 0.95f,
                        targetConfidence = 0.95f,
                        mapRevision = 1L,
                        targetPoint = targetPoint,
                    ),
                )
            }
        }
        val engine = GameAutomationEngine(
            recognizer = recognizer,
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink {},
            clockMillis = { now },
        )
        engine.start()

        val first = engine.process(frame(now))
        assertIs<BotCommand.Tap>(first.command)
        assertEquals(FramePixelPoint(20, 69, 100, 100), input.points.single())

        now = 17_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertEquals(1, input.points.size)

        now = 19_000L
        val replanned = engine.process(frame(now))
        assertIs<BotCommand.Tap>(replanned.command)
        assertEquals(FramePixelPoint(30, 69, 100, 100), input.points.last())
        assertEquals(2, input.points.size)
        assertTrue(NavigationEdge(start, blocked) in receivedFailedEdges)
    }

    @Test
    fun combatInterruptsPendingMovementAndWaitsWithoutMovementTimeout() = runBlocking {
        var now = 1_000L
        var current = observation(
            start = GridPoint(1, 1),
            goal = GridPoint(2, 1),
            point = NormalizedPoint(0.20f, 0.70f),
        )
        val input = RecordingInput()
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer { current },
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink {},
            clockMillis = { now },
            postconditionTimeoutMillis = 2_000L,
        )
        engine.start()

        assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(1, input.points.size)

        now = 2_000L
        current = GameObservation(
            state = GameState.COMBAT,
            stateConfidence = 0.96f,
            targets = emptyList(),
            capturedAtMillis = now,
            frameWidth = 100,
            frameHeight = 100,
        )
        val combat = engine.process(frame(now))
        assertIs<BotCommand.Wait>(combat.command)
        assertTrue((combat.command as BotCommand.Wait).reason.contains("бой", ignoreCase = true))
        assertEquals(0, input.stopCalls)
        assertEquals(1, input.cancelCalls)

        now = 20_000L
        current = current.copy(
            state = GameState.COMBAT_RESULT,
            capturedAtMillis = now,
        )
        val combatResult = engine.process(frame(now))
        assertIs<BotCommand.Wait>(combatResult.command)
        assertTrue((combatResult.command as BotCommand.Wait).reason.contains("бой", ignoreCase = true))
        assertEquals(1, input.points.size)
    }

    @Test
    fun combatStatesNeverProduceNavigationTapsFromPolicy() {
        val start = GridPoint(1, 1)
        val goal = GridPoint(2, 1)
        val base = observation(start, goal, NormalizedPoint(0.2f, 0.7f))
        for (state in listOf(GameState.COMBAT, GameState.COMBAT_RESULT)) {
            val command = GameAutomationPolicy().decide(base.copy(state = state))
            assertIs<BotCommand.Wait>(command, "$state must wait for automatic combat")
        }
    }

    @Test
    fun floorExitIsBlockedWithoutCoverageEvidenceOrConfirmedStairs() = runBlocking {
        var now = 1_000L
        val input = RecordingInput()
        val current = GameObservation(
            state = GameState.FLOOR_EXIT,
            stateConfidence = 0.99f,
            targets = listOf(DetectedTarget(GameTarget.FLOOR_EXIT, NormalizedPoint(0.5f, 0.5f), 0.99f)),
            capturedAtMillis = now,
            frameWidth = 100,
            frameHeight = 100,
        )
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer { current.copy(capturedAtMillis = now) },
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink {},
            clockMillis = { now },
        )
        engine.start()
        val result = engine.process(frame(now))
        assertIs<BotCommand.Wait>(result.command)
        assertEquals(0, input.points.size)
    }

    @Test
    fun fullClearAllowsExitOnlyAfterExplicitCompleteEvidence() = runBlocking {
        var now = 1_000L
        val input = RecordingInput()
        val mapEvidence = FloorCoverageEvidence(
            objectives = listOf(FloorObjective("room-a", FloorObjectiveKind.ROOM, GridPoint(1, 1), FloorObjectiveStatus.COMPLETED)),
            frontierScanComplete = true,
            stairsConfirmedReachable = false,
        )
        val exitEvidence = FloorCoverageEvidence(
            objectives = listOf(FloorObjective("fake-room", FloorObjectiveKind.ROOM, GridPoint(9, 9), FloorObjectiveStatus.COMPLETED)),
            frontierScanComplete = true,
            stairsConfirmedReachable = true,
        )
        val coverage = FloorCoverageTracker()
        var state = GameState.FLOOR_MAP
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer {
                GameObservation(
                    state = state,
                    stateConfidence = 0.99f,
                    targets = if (state == GameState.FLOOR_EXIT) {
                        listOf(DetectedTarget(GameTarget.FLOOR_EXIT, NormalizedPoint(0.5f, 0.5f), 0.99f))
                    } else emptyList(),
                    capturedAtMillis = now,
                    frameWidth = 100,
                    frameHeight = 100,
                    floorCoverageEvidence = if (state == GameState.FLOOR_MAP) mapEvidence else exitEvidence,
                )
            },
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink {},
            clockMillis = { now },
            floorCoverageTracker = coverage,
        )
        engine.start()
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertEquals(listOf("room-a"), coverage.objectives.map { it.id })
        state = GameState.FLOOR_EXIT
        now += 1_000L
        val result = engine.process(frame(now))
        assertEquals(listOf("room-a"), coverage.objectives.map { it.id }, "Exit overlay cannot inject or complete objectives")
        val tap = assertIs<BotCommand.Tap>(result.command)
        assertEquals(GameTarget.FLOOR_EXIT, tap.target)
        assertEquals(1, input.points.size)
    }

    @Test
    fun confirmedCombatCancelsPendingMovementWithoutMarkingTheCorridorBlocked() = runBlocking {
        var now = 1_000L
        val start = GridPoint(1, 1)
        val destination = GridPoint(2, 1)
        var current = observation(start, destination, NormalizedPoint(0.2f, 0.7f))
        val tracker = NavigationProgressTracker()
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer { current.copy(capturedAtMillis = now) },
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
            navigationTracker = tracker,
        )
        engine.start()

        assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(1, input.points.size)

        now = 1_500L
        current = GameObservation(
            state = GameState.COMBAT,
            stateConfidence = 0.96f,
            targets = emptyList(),
            capturedAtMillis = now,
            frameWidth = 100,
            frameHeight = 100,
        )
        val combat = engine.process(frame(now))

        assertIs<BotCommand.Wait>(combat.command)
        assertEquals(1, input.points.size)
        assertEquals(0, input.stopCalls)
        assertEquals(1, input.cancelCalls)
        assertTrue(events.any { it.name == "COMBAT_INTERRUPTED_ACTION" })
        assertTrue(
            tracker.expectTransition(start, GridPoint(1, 2), 1L),
            "Combat interruption must cancel, not fail, the pending directed edge",
        )
    }

    @Test
    fun confirmedDoorIsTappedOnceAndRequiresNearbyNewOpenPassageEvidence() = runBlocking {
        var now = 1_000L
        var passageVisible = false
        var shiftedDoorVisible = false
        val doorPoint = NormalizedPoint(0.43f, 0.38f)
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val recognizer = GameScreenRecognizer { captured ->
            val isPassage = passageVisible
            val currentDoorPoint = if (shiftedDoorVisible) NormalizedPoint(0.45f, 0.38f) else doorPoint
            GameObservation(
                state = GameState.FLOOR_MAP,
                stateConfidence = 0.96f,
                targets = emptyList(),
                capturedAtMillis = captured.capturedAtMillis,
                frameWidth = 100,
                frameHeight = 100,
                semanticAnalysisPerformed = true,
                semanticObservations = listOf(
                    SemanticCandidateObservation(
                        floorSessionId = 1L,
                        kind = if (isPassage) SemanticNodeKind.PASSAGE else SemanticNodeKind.DOOR,
                        associationKey = when {
                            isPassage -> "open-passage:10:9"
                            shiftedDoorVisible -> "closed-door:11:9"
                            else -> "closed-door:10:9"
                        },
                        cell = null,
                        targetPoint = currentDoorPoint,
                        evidence = SemanticEvidence(
                            sourceFrameId = captured.capturedAtMillis,
                            state = SemanticEvidenceState.CONFIRMED,
                            quality = 0.96f,
                            observedAtMillis = captured.capturedAtMillis,
                            detectorId = if (isPassage) "passage-test" else "door-test",
                        ),
                    ),
                ),
            )
        }
        val engine = GameAutomationEngine(
            recognizer = recognizer,
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
        )
        engine.start()

        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertEquals(0, input.tapCount, "one frame is not enough to authorize a door interaction")

        now += 1_000L
        val doorTap = assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(GameTarget.DOOR_INTERACT, doorTap.target)
        assertEquals(doorPoint, doorTap.point)
        assertTrue(!doorTap.semanticNodeId.isNullOrBlank())
        assertEquals(1, input.tapCount)

        passageVisible = true
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)

        assertTrue(events.any { it.name == "DOOR_OPEN_CONFIRMED" })
        val graph = engine.semanticGraphSnapshot()
        assertEquals(setOf(SemanticNodeKind.DOOR, SemanticNodeKind.PASSAGE), graph.nodes.map { it.kind }.toSet())
        assertEquals(1, graph.edges.size)
        assertEquals(SemanticRelationKind.LEADS_TO, graph.edges.single().kind)
        assertEquals(1, input.tapCount, "the same door must not be tapped again after confirmation")

        passageVisible = false
        shiftedDoorVisible = true
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertEquals(1, input.tapCount, "a small screen-space shift must not create a second identity for the same door")
    }

    @Test
    fun independentlyConfirmedSideDoorsAreTappedSequentially() = runBlocking {
        var now = 1_000L
        var passageVisible = false
        val westDoor = NormalizedPoint(0.18f, 0.49f)
        val eastDoor = NormalizedPoint(0.78f, 0.49f)
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val recognizer = GameScreenRecognizer { captured ->
            val evidence = mutableListOf(
                SemanticCandidateObservation(
                    floorSessionId = 1L,
                    kind = SemanticNodeKind.DOOR,
                    associationKey = "closed-west:4:12",
                    cell = null,
                    targetPoint = westDoor,
                    evidence = SemanticEvidence(
                        sourceFrameId = captured.capturedAtMillis,
                        state = SemanticEvidenceState.CONFIRMED,
                        quality = 0.96f,
                        observedAtMillis = captured.capturedAtMillis,
                        detectorId = "door-test",
                    ),
                ),
                SemanticCandidateObservation(
                    floorSessionId = 1L,
                    kind = SemanticNodeKind.DOOR,
                    associationKey = "closed-east:19:12",
                    cell = null,
                    targetPoint = eastDoor,
                    evidence = SemanticEvidence(
                        sourceFrameId = captured.capturedAtMillis,
                        state = SemanticEvidenceState.CONFIRMED,
                        quality = 0.96f,
                        observedAtMillis = captured.capturedAtMillis,
                        detectorId = "door-test",
                    ),
                ),
            )
            if (passageVisible) {
                evidence += SemanticCandidateObservation(
                    floorSessionId = 1L,
                    kind = SemanticNodeKind.PASSAGE,
                    associationKey = "open-west:4:12",
                    cell = null,
                    targetPoint = westDoor,
                    evidence = SemanticEvidence(
                        sourceFrameId = captured.capturedAtMillis,
                        state = SemanticEvidenceState.CONFIRMED,
                        quality = 0.96f,
                        observedAtMillis = captured.capturedAtMillis,
                        detectorId = "passage-test",
                    ),
                )
            }
            GameObservation(
                state = GameState.FLOOR_MAP,
                stateConfidence = 0.96f,
                targets = emptyList(),
                capturedAtMillis = captured.capturedAtMillis,
                frameWidth = 100,
                frameHeight = 100,
                semanticObservations = evidence,
            )
        }
        val engine = GameAutomationEngine(
            recognizer = recognizer,
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
        )
        engine.start()

        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertEquals(0, input.tapCount, "one frame must not authorize either door")

        now += 1_000L
        val firstTap = assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(GameTarget.DOOR_INTERACT, firstTap.target)
        assertEquals(westDoor, firstTap.point)
        assertEquals(1, input.tapCount)

        passageVisible = true
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now += 1_000L
        val secondTap = assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(GameTarget.DOOR_INTERACT, secondTap.target)
        assertEquals(eastDoor, secondTap.point)
        assertEquals(2, input.tapCount, "the second distinct side door must get its own interaction")
        assertTrue(events.any { it.name == "DOOR_OPEN_CONFIRMED" })
        assertEquals(2, events.count { it.name == "DOOR_INTERACTION_DISPATCHED" })
    }

    @Test
    fun passageEvidencePartlyObservedBeforeDoorTapCannotConfirmOpening() = runBlocking {
        var now = 1_000L
        var includePassage = false
        val doorPoint = NormalizedPoint(0.43f, 0.38f)
        val events = mutableListOf<AutomationEvent>()
        val input = RecordingInput()
        val recognizer = GameScreenRecognizer { captured ->
            val evidence = mutableListOf(
                SemanticCandidateObservation(
                    floorSessionId = 1L,
                    kind = SemanticNodeKind.DOOR,
                    associationKey = "closed-door:10:9",
                    cell = null,
                    targetPoint = doorPoint,
                    evidence = SemanticEvidence(
                        sourceFrameId = captured.capturedAtMillis,
                        state = SemanticEvidenceState.CONFIRMED,
                        quality = 0.96f,
                        observedAtMillis = captured.capturedAtMillis,
                        detectorId = "door-test",
                    ),
                ),
            )
            if (includePassage) {
                evidence += SemanticCandidateObservation(
                    floorSessionId = 1L,
                    kind = SemanticNodeKind.PASSAGE,
                    associationKey = "open-passage:10:9",
                    cell = null,
                    targetPoint = doorPoint,
                    evidence = SemanticEvidence(
                        sourceFrameId = captured.capturedAtMillis,
                        state = SemanticEvidenceState.CONFIRMED,
                        quality = 0.96f,
                        observedAtMillis = captured.capturedAtMillis,
                        detectorId = "passage-test",
                    ),
                )
            }
            GameObservation(
                state = GameState.FLOOR_MAP,
                stateConfidence = 0.96f,
                targets = emptyList(),
                capturedAtMillis = captured.capturedAtMillis,
                frameWidth = 100,
                frameHeight = 100,
                semanticObservations = evidence,
            )
        }
        val engine = GameAutomationEngine(
            recognizer = recognizer,
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
        )
        engine.start()

        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        includePassage = true
        now += 1_000L
        assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertTrue(events.none { it.name == "DOOR_OPEN_CONFIRMED" }, "one pre-tap frame cannot count toward an opening postcondition")

        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertTrue(events.none { it.name == "DOOR_OPEN_CONFIRMED" })

        now += 14_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertTrue(events.none { it.name == "DOOR_OPEN_CONFIRMED" })
        assertTrue(events.any { it.name == "DOOR_RETRY_READY" })
        assertEquals(1, input.tapCount)

        now += 1_300L
        val retry = assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(GameTarget.DOOR_INTERACT, retry.target)
        assertEquals(2, input.tapCount)
        assertTrue(events.none { it.name == "DOOR_OPEN_CONFIRMED" }, "a passage with pre-tap evidence must never confirm opening")
    }

    @Test
    fun stillClosedDoorIsReconfirmedAndRetriedWithTheLatestFramePoint() = runBlocking {
        var now = 1_000L
        var doorPoint = NormalizedPoint(0.43f, 0.38f)
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val recognizer = GameScreenRecognizer { captured ->
            GameObservation(
                state = GameState.FLOOR_MAP,
                stateConfidence = 0.96f,
                targets = emptyList(),
                capturedAtMillis = captured.capturedAtMillis,
                frameWidth = 100,
                frameHeight = 100,
                semanticObservations = listOf(
                    SemanticCandidateObservation(
                        floorSessionId = 1L,
                        kind = SemanticNodeKind.DOOR,
                        associationKey = "closed-door:10:9",
                        cell = null,
                        targetPoint = doorPoint,
                        evidence = SemanticEvidence(
                            sourceFrameId = captured.capturedAtMillis,
                            state = SemanticEvidenceState.CONFIRMED,
                            quality = 0.96f,
                            observedAtMillis = captured.capturedAtMillis,
                            detectorId = "door-test",
                        ),
                    ),
                ),
            )
        }
        val engine = GameAutomationEngine(
            recognizer = recognizer,
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
        )
        engine.start()

        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now += 1_000L
        val firstTap = assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(NormalizedPoint(0.43f, 0.38f), firstTap.point)
        assertEquals(1, input.tapCount)

        // The game did not react. The door is still present, but its current-frame
        // center has shifted slightly with the camera; this must not create a new ID.
        doorPoint = NormalizedPoint(0.45f, 0.39f)
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertEquals(1, input.tapCount, "retry must wait for the postcondition deadline")

        now += 13_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now += 1_300L
        val retry = assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(GameTarget.DOOR_INTERACT, retry.target)
        assertEquals(doorPoint, retry.point, "retry must use the latest detected point")
        assertEquals(2, input.tapCount)
        assertEquals(2, events.count { it.name == "DOOR_INTERACTION_DISPATCHED" })

        // A third attempt is the hard ceiling. The engine must stop rather than
        // loop forever if the game keeps showing the same closed door.
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now += 13_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now += 1_300L
        assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(3, input.tapCount)
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now += 13_000L
        assertIs<BotCommand.Pause>(engine.process(frame(now)).command)
        assertEquals(3, input.tapCount, "the third attempt must be the final attempt")
        assertTrue(events.any { it.name == "DOOR_INTERACTION_UNCONFIRMED" })
    }

    @Test
    fun doorDisappearingBeforeRetryDeadlineIsNotTappedAgain() = runBlocking {
        var now = 1_000L
        var doorVisible = true
        val doorPoint = NormalizedPoint(0.43f, 0.38f)
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val recognizer = GameScreenRecognizer { captured ->
            val semantic = if (doorVisible) listOf(
                SemanticCandidateObservation(
                    floorSessionId = 1L,
                    kind = SemanticNodeKind.DOOR,
                    associationKey = "closed-door:10:9",
                    cell = null,
                    targetPoint = doorPoint,
                    evidence = SemanticEvidence(
                        sourceFrameId = captured.capturedAtMillis,
                        state = SemanticEvidenceState.CONFIRMED,
                        quality = 0.96f,
                        observedAtMillis = captured.capturedAtMillis,
                        detectorId = "door-test",
                    ),
                ),
            ) else emptyList()
            GameObservation(
                state = GameState.FLOOR_MAP,
                stateConfidence = 0.96f,
                targets = emptyList(),
                capturedAtMillis = captured.capturedAtMillis,
                frameWidth = 100,
                frameHeight = 100,
                semanticObservations = semantic,
                semanticAnalysisPerformed = true,
            )
        }
        val engine = GameAutomationEngine(
            recognizer = recognizer,
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
        )
        engine.start()

        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now += 1_000L
        assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(1, input.tapCount)

        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)

        // The detector no longer sees the door before the retry deadline.
        doorVisible = false
        now += 1_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now += 13_000L
        assertIs<BotCommand.Pause>(engine.process(frame(now)).command)
        assertEquals(1, input.tapCount, "a disappeared door must never be retried from stale graph evidence")
        assertTrue(events.any { it.name == "DOOR_INTERACTION_UNCONFIRMED" })
    }

    @Test
    fun minimapFrontierRevealIsConfirmedWhenPlayerStartsOnFrontier() = runBlocking {
        var now = 1_000L
        val anchor = GridPoint(2, 1)
        val frontier = GridPoint(3, 1)
        val destination = GridPoint(4, 1)

        fun grid(revision: Long, destinationWalkable: Boolean): NavigationGrid {
            val width = 6
            val height = 3
            val classes = Array(width * height) { MinimapCellClass.UNKNOWN }
            val confidences = FloatArray(width * height)
            listOf(anchor, frontier).plus(if (destinationWalkable) listOf(destination) else emptyList()).forEach { cell ->
                val index = cell.y * width + cell.x
                classes[index] = MinimapCellClass.WALKABLE
                confidences[index] = 0.90f
            }
            return NavigationGrid(width, height, classes, confidences, revision)
        }

        val initialProposal = NavigationProposal(
            start = frontier,
            nextStep = destination,
            goal = destination,
            reachable = true,
            mapConfidence = 0.95f,
            playerConfidence = 0.95f,
            targetConfidence = 0.95f,
            mapRevision = 1L,
            targetPoint = NormalizedPoint(0.68f, 0.43f),
            routeLength = 1,
            minimapTargetPoint = NormalizedPoint(0.20f, 0.79f),
            routeCells = listOf(frontier, destination),
            routeCellClasses = listOf(MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
            routeCellConfidences = listOf(0.90f, 0f),
            minimapDestinationCell = destination,
            frontierCell = frontier,
            corridorAnchorCell = anchor,
            corridorAnchorClass = MinimapCellClass.WALKABLE,
            corridorAnchorConfidence = 0.90f,
            sourceFrameTimestampMillis = now,
            gridSnapshot = grid(1L, destinationWalkable = false),
        )
        var current = GameObservation(
            state = GameState.FLOOR_MAP,
            stateConfidence = 0.95f,
            targets = emptyList(),
            capturedAtMillis = now,
            frameWidth = 1220,
            frameHeight = 2712,
            navigationProposal = initialProposal,
        )
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val tracker = NavigationProgressTracker()
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer { current },
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
            navigationTracker = tracker,
        )
        engine.start()

        val dispatch = assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(GameTarget.MINIMAP_DESTINATION, dispatch.target)
        assertEquals(1, input.tapCount)

        // The game reveals the requested terminal while the player remains on the
        // known frontier. This is a valid success postcondition and must not require
        // the player marker to enter the newly revealed cell.
        now += 2_000L
        current = current.copy(
            capturedAtMillis = now,
            navigationProposal = NavigationProposal(
                start = frontier,
                nextStep = null,
                goal = frontier,
                reachable = false,
                mapConfidence = 0.95f,
                playerConfidence = 0.95f,
                targetConfidence = 0f,
                mapRevision = 2L,
                sourceFrameTimestampMillis = now,
                gridSnapshot = grid(2L, destinationWalkable = true),
            ),
        )
        engine.process(frame(now))

        assertTrue(
            events.any { it.name == "MOVEMENT_CONFIRMED" },
            "Revealing the exact requested terminal at the already-reached frontier must confirm movement",
        )
        assertEquals(frontier, tracker.lastConfirmedPlayerCell)
        assertEquals(1, input.tapCount, "Reveal confirmation must not dispatch a second minimap tap")
    }

    @Test
    fun minimapFrontierArrivalRequiresMapRevealBeforeMovementIsConfirmed() = runBlocking {
        var now = 1_000L
        val start = GridPoint(1, 1)
        val middle = GridPoint(2, 1)
        val frontier = GridPoint(3, 1)
        val destination = GridPoint(4, 1)

        fun minimapGrid(revision: Long, vararg walkableCells: GridPoint): NavigationGrid {
            val width = 6
            val height = 3
            val classes = Array(width * height) { MinimapCellClass.UNKNOWN }
            val confidences = FloatArray(width * height)
            walkableCells.forEach { cell ->
                val index = cell.y * width + cell.x
                classes[index] = MinimapCellClass.WALKABLE
                confidences[index] = 0.90f
            }
            return NavigationGrid(width, height, classes, confidences, revision)
        }

        var current = GameObservation(
            state = GameState.FLOOR_MAP, stateConfidence = 0.95f, targets = emptyList(),
            capturedAtMillis = now, frameWidth = 1220, frameHeight = 2712,
            navigationProposal = NavigationProposal(
                start = start, nextStep = middle, goal = destination, reachable = true,
                mapConfidence = 0.95f, playerConfidence = 0.95f, targetConfidence = 0.95f, mapRevision = 1L,
                targetPoint = NormalizedPoint(0.68f, 0.43f), routeLength = 3,
                minimapTargetPoint = NormalizedPoint(0.20f, 0.79f),
                routeCells = listOf(start, middle, frontier, destination),
                routeCellClasses = listOf(MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
                routeCellConfidences = listOf(0.90f, 0.90f, 0.90f, 0f),
                minimapDestinationCell = destination,
                frontierCell = frontier,
                corridorAnchorCell = middle,
                corridorAnchorClass = MinimapCellClass.WALKABLE,
                corridorAnchorConfidence = 0.90f,
                sourceFrameTimestampMillis = now,
                gridSnapshot = minimapGrid(1L, start, middle, frontier),
            ),
        )
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val navigationTracker = NavigationProgressTracker()
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer { current }, policy = GameAutomationPolicy(), input = input,
            events = AutomationEventSink { events += it }, clockMillis = { now },
            navigationTracker = navigationTracker,
        )
        engine.start()
        assertEquals(GameTarget.MINIMAP_DESTINATION, assertIs<BotCommand.Tap>(engine.process(frame(now)).command).target)
        assertEquals(1, input.tapCount)
        assertEquals(start, navigationTracker.lastConfirmedPlayerCell)

        // Reaching the last known frontier without a changed map is progress, not success.
        now += 2_000L
        current = current.copy(
            capturedAtMillis = now,
            navigationProposal = NavigationProposal(
                start = frontier, nextStep = null, goal = frontier, reachable = false,
                mapConfidence = 0.95f, playerConfidence = 0.95f, targetConfidence = 0f, mapRevision = 1L,
                sourceFrameTimestampMillis = now,
                gridSnapshot = minimapGrid(1L, start, middle, frontier),
            ),
        )
        engine.process(frame(now))
        assertTrue(events.any { it.name == "MOVEMENT_PROGRESS" })
        assertTrue(events.none { it.name == "MOVEMENT_CONFIRMED" })
        assertEquals(1, input.tapCount)
        assertEquals(start, navigationTracker.lastConfirmedPlayerCell, "A frontier without a reveal must not advance confirmed navigation memory")

        // An unrelated map change must not confirm the pending destination while that exact cell stays UNKNOWN.
        now += 2_000L
        current = current.copy(
            capturedAtMillis = now,
            navigationProposal = current.navigationProposal!!.copy(
                mapRevision = 2L,
                sourceFrameTimestampMillis = now,
                gridSnapshot = minimapGrid(2L, start, middle, frontier, GridPoint(5, 1)),
            ),
        )
        engine.process(frame(now))
        assertTrue(events.none { it.name == "MOVEMENT_CONFIRMED" }, "An unrelated minimap revision is not proof that the requested cell was revealed")
        assertEquals(start, navigationTracker.lastConfirmedPlayerCell, "The pending destination must remain unconfirmed")
        assertEquals(1, input.tapCount)

        // Only the exact destination becoming WALKABLE may confirm frontier arrival.
        now += 2_000L
        current = current.copy(
            capturedAtMillis = now,
            navigationProposal = current.navigationProposal!!.copy(
                mapRevision = 3L,
                sourceFrameTimestampMillis = now,
                gridSnapshot = minimapGrid(3L, start, middle, frontier, destination),
            ),
        )
        engine.process(frame(now))
        assertTrue(events.any { it.name == "MOVEMENT_CONFIRMED" })
        assertEquals(frontier, navigationTracker.lastConfirmedPlayerCell, "A revealed frontier must become the confirmed player cell")
        assertEquals(1, input.tapCount, "Map reveal must confirm the existing action, not dispatch a second tap")
    }

    private fun minimapObservation(start: GridPoint, goal: GridPoint, timestamp: Long): GameObservation {
        val routeCells = (start.x..goal.x).map { GridPoint(it, start.y) }
        return GameObservation(
            state = GameState.FLOOR_MAP,
            stateConfidence = 0.95f,
            targets = emptyList(),
            capturedAtMillis = timestamp,
            frameWidth = 1220,
            frameHeight = 2712,
            navigationProposal = NavigationProposal(
                start = start,
                nextStep = GridPoint(start.x + 1, start.y),
                goal = goal,
                reachable = true,
                mapConfidence = 0.95f,
                playerConfidence = 0.95f,
                targetConfidence = 0.95f,
                mapRevision = 1L,
                targetPoint = NormalizedPoint(0.68f, 0.43f),
                routeLength = routeCells.size - 1,
                minimapTargetPoint = NormalizedPoint(0.18f, 0.79f),
                routeCells = routeCells,
                routeCellClasses = List(routeCells.size) { MinimapCellClass.WALKABLE },
                routeCellConfidences = List(routeCells.size) { 0.90f },
                minimapDestinationCell = goal,
                sourceFrameTimestampMillis = timestamp,
            ),
        )
    }

    private fun observation(start: GridPoint, goal: GridPoint, point: NormalizedPoint) = GameObservation(
        state = GameState.FLOOR_MAP,
        stateConfidence = 0.95f,
        targets = emptyList(),
        capturedAtMillis = 1_000L,
        frameWidth = 100,
        frameHeight = 100,
        navigationProposal = NavigationProposal(
            start = start,
            nextStep = goal,
            goal = goal,
            reachable = true,
            mapConfidence = 0.95f,
            playerConfidence = 0.95f,
            targetConfidence = 0.95f,
            mapRevision = 1L,
            targetPoint = point,
        ),
    )

    private fun frame(timestamp: Long) = ScreenFrame(2, 2, timestamp, ByteArray(16))

    private class RecordingInput : InputController {
        val points = mutableListOf<FramePixelPoint>()
        var tapCount = 0
        var stopCalls = 0
        var cancelCalls = 0
        override suspend fun cancelPendingAction() { cancelCalls++ }
        override suspend fun tap(normalizedX: Float, normalizedY: Float): InputResult =
            error("Automation must dispatch using captured-frame pixel coordinates")

        override suspend fun tapFramePixel(point: FramePixelPoint): InputResult {
            points += point
            tapCount++
            return InputResult.Dispatched
        }
        override suspend fun stop() { stopCalls++ }
    }

    @Test
    fun homeMenuLoadingAndFloorMapFormOneConfirmedDungeonEntrySequence() = runBlocking {
        var now = 1_000L
        var current = GameObservation(
            state = GameState.HOME,
            stateConfidence = 0.99f,
            targets = listOf(
                DetectedTarget(GameTarget.ENTER_DUNGEON, NormalizedPoint(0.847f, 0.319f), 0.99f),
            ),
            capturedAtMillis = now,
            frameWidth = 1220,
            frameHeight = 2712,
        )
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer { current.copy(capturedAtMillis = it.capturedAtMillis) },
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
        )
        engine.start()

        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertEquals(0, input.points.size)
        now = 2_500L
        val enter = assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(GameTarget.ENTER_DUNGEON, enter.target)
        assertEquals(1, input.points.size)

        now = 3_000L
        current = GameObservation(
            state = GameState.DUNGEON_ENTRY_MENU,
            stateConfidence = 0.96f,
            targets = listOf(
                DetectedTarget(GameTarget.DESCEND_DUNGEON, NormalizedPoint(0.50f, 0.928f), 0.96f),
            ),
            capturedAtMillis = now,
            frameWidth = 1220,
            frameHeight = 2712,
        )
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertEquals(1, input.points.size)
        now = 4_500L
        val descend = assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(GameTarget.DESCEND_DUNGEON, descend.target)
        assertEquals(2, input.points.size)
        assertEquals(FramePixelPoint(610, 2516, 1220, 2712), input.points.last())

        now = 5_000L
        current = GameObservation(
            state = GameState.DUNGEON_ENTRY,
            stateConfidence = 0.96f,
            targets = emptyList(),
            capturedAtMillis = now,
            frameWidth = 1220,
            frameHeight = 2712,
        )
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertEquals(2, input.points.size)

        now = 7_000L
        current = GameObservation(
            state = GameState.FLOOR_MAP,
            stateConfidence = 0.96f,
            targets = emptyList(),
            capturedAtMillis = now,
            frameWidth = 1220,
            frameHeight = 2712,
        )
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertEquals(2, input.points.size)
        assertTrue(events.any {
            it.name == "POSTCONDITION_CONFIRMED" && it.detail == GameState.DUNGEON_ENTRY_MENU.name
        })
        assertTrue(events.any {
            it.name == "POSTCONDITION_CONFIRMED" && it.detail == GameState.FLOOR_MAP.name
        })
    }

    @Test
    fun unknownTransitionWaitsForMapAndOnlyPausesAfterGracePeriod() = runBlocking {
        var now = 1_000L
        var state = GameState.UNKNOWN
        val input = RecordingInput()
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer {
                GameObservation(state, if (state == GameState.UNKNOWN) 0f else 0.95f, emptyList(),
                    it.capturedAtMillis, 100, 100)
            },
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink {},
            clockMillis = { now },
            unknownStateTimeoutMillis = 2_000L,
        )
        engine.start()

        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now = 2_500L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now = 3_100L
        assertIs<BotCommand.Pause>(engine.process(frame(now)).command)

        engine.resume()
        state = GameState.DUNGEON_ENTRY
        now = 4_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        state = GameState.FLOOR_MAP
        now = 5_000L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertTrue(input.points.isEmpty())
    }


    @Test
    fun initialScreenIsClassifiedBeforeFirstTap() = runBlocking {
        var now = 1_000L
        val current = GameObservation(
            state = GameState.HOME,
            stateConfidence = 0.99f,
            targets = listOf(
                DetectedTarget(GameTarget.ENTER_DUNGEON, NormalizedPoint(0.847f, 0.319f), 0.99f),
            ),
            capturedAtMillis = now,
            frameWidth = 1220,
            frameHeight = 2712,
        )
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer { current.copy(capturedAtMillis = now) },
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
        )
        engine.start()

        val first = engine.process(frame(now))
        assertIs<BotCommand.Wait>(first.command)
        assertEquals(0, input.points.size)
        assertTrue(events.any { it.name == "INITIAL_SCREEN_CLASSIFIED" })

        now = 2_500L
        val confirmed = engine.process(frame(now))
        assertIs<BotCommand.Tap>(confirmed.command)
        assertEquals(GameTarget.ENTER_DUNGEON, (confirmed.command as BotCommand.Tap).target)
        assertEquals(1, input.points.size)
    }

    @Test
    fun failedTransitionIsReobservedAndRetriedAtMostTwice() = runBlocking {
        var now = 1_000L
        val current = GameObservation(
            state = GameState.HOME,
            stateConfidence = 0.99f,
            targets = listOf(
                DetectedTarget(GameTarget.ENTER_DUNGEON, NormalizedPoint(0.847f, 0.319f), 0.99f),
            ),
            capturedAtMillis = now,
            frameWidth = 1220,
            frameHeight = 2712,
        )
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer { current.copy(capturedAtMillis = now) },
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
            postconditionTimeoutMillis = 2_000L,
        )
        engine.start()

        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now = 2_500L
        assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(1, input.points.size)

        now = 4_500L
        val firstRetry = engine.process(frame(now))
        assertIs<BotCommand.Wait>(firstRetry.command)
        assertTrue((firstRetry.command as BotCommand.Wait).reason.contains("повторно", ignoreCase = true))
        assertEquals(1, input.points.size)

        now = 7_600L
        assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(2, input.points.size)

        now = 9_600L
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now = 12_701L
        assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(3, input.points.size)

        now = 14_701L
        val exhausted = engine.process(frame(now))
        assertIs<BotCommand.Pause>(exhausted.command)
        assertEquals(3, input.points.size)
        assertEquals(2, events.count { it.name == "POSTCONDITION_RETRY" })
    }

    @Test
    fun differentRecognizedScreenSupersedesPendingTransition() = runBlocking {
        var now = 1_000L
        var current = GameObservation(
            state = GameState.HOME,
            stateConfidence = 0.99f,
            targets = listOf(
                DetectedTarget(GameTarget.ENTER_DUNGEON, NormalizedPoint(0.847f, 0.319f), 0.99f),
            ),
            capturedAtMillis = now,
            frameWidth = 1220,
            frameHeight = 2712,
        )
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer { current.copy(capturedAtMillis = now) },
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
        )
        engine.start()

        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        now = 2_500L
        assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(1, input.points.size)

        now = 3_500L
        current = GameObservation(
            state = GameState.FLOOR_MAP,
            stateConfidence = 0.95f,
            targets = emptyList(),
            capturedAtMillis = now,
            frameWidth = 1220,
            frameHeight = 2712,
        )
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertTrue(events.any { it.name == "POSTCONDITION_SUPERSEDED" })
        assertEquals(1, input.points.size)
    }

    @Test
    fun chestRewardContinueIsNotRetriedWhenModalRemainsVisible() = runBlocking {
        var now = 1_000L
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val recognizer = GameScreenRecognizer { captured ->
            GameObservation(
                state = GameState.CHEST_REWARD,
                stateConfidence = 0.96f,
                targets = listOf(
                    DetectedTarget(
                        GameTarget.REWARD_CONTINUE,
                        NormalizedPoint(0.5f, 0.78f),
                        0.8142806f,
                    ),
                ),
                capturedAtMillis = captured.capturedAtMillis,
                frameWidth = 100,
                frameHeight = 100,
            )
        }
        val engine = GameAutomationEngine(
            recognizer = recognizer,
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
            postconditionTimeoutMillis = 2_000L,
        )
        engine.start()

        val first = engine.process(frame(now))
        assertIs<BotCommand.Tap>(first.command)
        assertEquals(GameTarget.REWARD_CONTINUE, (first.command as BotCommand.Tap).target)
        assertEquals(1, input.points.size)

        now = 3_100L
        val timeout = engine.process(frame(now))
        assertIs<BotCommand.Pause>(timeout.command)
        assertEquals(1, input.points.size, "a chest Continue button must be tapped at most once per modal")
        assertTrue(events.any { it.name == "POSTCONDITION_TIMEOUT" })
        assertTrue(events.none { it.name == "POSTCONDITION_RETRY" })
    }


    @Test
    fun minimapTimeoutClearsPendingActionAndAllowsFreshReplanWithoutResume() = runBlocking {
        var now = 1_000L
        val frontier = GridPoint(2, 2)
        val firstDestination = GridPoint(3, 2)
        val alternativeDestination = GridPoint(2, 3)

        fun proposal(destination: GridPoint, anchor: GridPoint, timestamp: Long): NavigationProposal {
            val width = 5
            val height = 5
            val classes = Array(width * height) { MinimapCellClass.UNKNOWN }
            val confidences = FloatArray(width * height)
            listOf(frontier, anchor).forEach { cell ->
                val index = cell.y * width + cell.x
                classes[index] = MinimapCellClass.WALKABLE
                confidences[index] = 0.90f
            }
            val snapshot = NavigationGrid(width, height, classes, confidences, 1L)
            return NavigationProposal(
                start = frontier,
                nextStep = destination,
                goal = destination,
                reachable = true,
                mapConfidence = 0.95f,
                playerConfidence = 0.95f,
                targetConfidence = 0.95f,
                mapRevision = 1L,
                targetPoint = NormalizedPoint(0.68f, 0.43f),
                routeLength = 1,
                minimapTargetPoint = NormalizedPoint(
                    0.20f + destination.x * 0.01f,
                    0.79f + destination.y * 0.01f,
                ),
                routeCells = listOf(frontier, destination),
                routeCellClasses = listOf(MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
                routeCellConfidences = listOf(0.90f, 0f),
                minimapDestinationCell = destination,
                frontierCell = frontier,
                corridorAnchorCell = anchor,
                corridorAnchorClass = MinimapCellClass.WALKABLE,
                corridorAnchorConfidence = 0.90f,
                sourceFrameTimestampMillis = timestamp,
                gridSnapshot = snapshot,
            )
        }

        var current = GameObservation(
            state = GameState.FLOOR_MAP,
            stateConfidence = 0.95f,
            targets = emptyList(),
            capturedAtMillis = now,
            frameWidth = 1220,
            frameHeight = 2712,
            navigationProposal = proposal(firstDestination, GridPoint(1, 2), now),
        )
        val input = RecordingInput()
        val recordedEvents = mutableListOf<AutomationEvent>()
        var deferredDestinationsSeenByRecognizer = emptySet<GridPoint>()
        val recognizer = object : GameScreenRecognizer, NavigationMemoryAwareRecognizer {
            override fun updateNavigationMemory(visitedCells: Set<GridPoint>, failedEdges: Set<NavigationEdge>) = Unit

            override fun updateDeferredMinimapDestinations(destinations: Set<GridPoint>) {
                deferredDestinationsSeenByRecognizer = destinations
            }

            override suspend fun recognize(frame: ScreenFrame): GameObservation =
                current.copy(capturedAtMillis = frame.capturedAtMillis)
        }
        val engine = GameAutomationEngine(
            recognizer = recognizer,
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { recordedEvents += it },
            clockMillis = { now },
            postconditionTimeoutMillis = 1_000L,
        )
        engine.start()

        val first = assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(GameTarget.MINIMAP_DESTINATION, first.target)
        assertEquals(1, input.tapCount)

        now = 2_501L
        current = current.copy(
            capturedAtMillis = now,
            navigationProposal = proposal(firstDestination, GridPoint(1, 2), now),
        )
        assertIs<BotCommand.Wait>(
            engine.process(frame(now)).command,
            "A timed-out minimap request with fresh player/map evidence should be cleared for replanning, not halt on stale state",
        )
        assertTrue(recordedEvents.any { it.name == "MINIMAP_DESTINATION_TIMEOUT" })
        assertTrue(recordedEvents.none { it.name == "NAVIGATION_EDGE_FAILED" })

        now = 4_000L
        current = current.copy(
            capturedAtMillis = now,
            navigationProposal = proposal(alternativeDestination, GridPoint(2, 1), now),
        )
        val alternative = assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(GameTarget.MINIMAP_DESTINATION, alternative.target)
        assertEquals(alternativeDestination, alternative.expectedPlayerCell)
        assertEquals(2, input.tapCount, "The fresh alternative may be tapped once; the expired destination must not be resent")
        assertTrue(firstDestination in deferredDestinationsSeenByRecognizer)
        assertTrue(recordedEvents.any { it.name == "MINIMAP_DESTINATION_DEFERRED" })
    }



    @Test
    fun minimapTimeoutAfterPartialProgressReplansFromCurrentWalkableCell() = runBlocking {
        var now = 1_000L
        val source = GridPoint(2, 2)
        val intermediate = GridPoint(3, 2)
        val oldFrontier = GridPoint(4, 2)
        val oldDestination = GridPoint(5, 2)
        val alternativeDestination = GridPoint(3, 3)

        fun proposal(
            start: GridPoint,
            frontier: GridPoint,
            anchor: GridPoint,
            destination: GridPoint,
            timestamp: Long,
            revision: Long,
        ): NavigationProposal {
            val width = 7
            val height = 7
            val walkable = setOf(source, intermediate, oldFrontier, frontier, anchor, start)
            val classes = Array(width * height) { MinimapCellClass.UNKNOWN }
            val confidences = FloatArray(width * height)
            walkable.forEach { cell ->
                val index = cell.y * width + cell.x
                classes[index] = MinimapCellClass.WALKABLE
                confidences[index] = 0.90f
            }
            val snapshot = NavigationGrid(width, height, classes, confidences, revision)
            val route = if (destination == oldDestination) {
                listOf(start, intermediate, frontier, destination).distinct()
            } else {
                listOf(start, destination)
            }
            val routeClasses = route.map { snapshot.classAt(it) ?: MinimapCellClass.UNKNOWN }
            val routeConfidences = route.map { snapshot.confidenceAt(it) ?: 0f }
            return NavigationProposal(
                start = start,
                nextStep = route.getOrNull(1),
                goal = destination,
                reachable = true,
                mapConfidence = 0.95f,
                playerConfidence = 0.95f,
                targetConfidence = 0.95f,
                mapRevision = revision,
                targetPoint = NormalizedPoint(0.68f, 0.43f),
                routeLength = route.size - 1,
                minimapTargetPoint = NormalizedPoint(
                    0.049f + (destination.x + 0.5f) / 60f * (0.246f - 0.049f),
                    0.734f + (destination.y + 0.5f) / 65f * (0.830f - 0.734f),
                ),
                routeCells = route,
                routeCellClasses = routeClasses,
                routeCellConfidences = routeConfidences,
                minimapDestinationCell = destination,
                frontierCell = frontier,
                corridorAnchorCell = anchor,
                corridorAnchorClass = MinimapCellClass.WALKABLE,
                corridorAnchorConfidence = 0.90f,
                sourceFrameTimestampMillis = timestamp,
                gridSnapshot = snapshot,
            )
        }

        var current = GameObservation(
            state = GameState.FLOOR_MAP,
            stateConfidence = 0.95f,
            targets = emptyList(),
            capturedAtMillis = now,
            frameWidth = 1220,
            frameHeight = 2712,
            navigationProposal = proposal(
                start = source,
                frontier = oldFrontier,
                anchor = intermediate,
                destination = oldDestination,
                timestamp = now,
                revision = 1L,
            ),
        )
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val tracker = NavigationProgressTracker()
        var deferred = emptySet<GridPoint>()
        val recognizer = object : GameScreenRecognizer, NavigationMemoryAwareRecognizer {
            override fun updateNavigationMemory(visitedCells: Set<GridPoint>, failedEdges: Set<NavigationEdge>) = Unit
            override fun updateDeferredMinimapDestinations(destinations: Set<GridPoint>) {
                deferred = destinations
            }
            override suspend fun recognize(frame: ScreenFrame): GameObservation =
                current.copy(capturedAtMillis = frame.capturedAtMillis)
        }
        val engine = GameAutomationEngine(
            recognizer = recognizer,
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
            postconditionTimeoutMillis = 1_000L,
            navigationTracker = tracker,
        )
        engine.start()

        val first = assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(oldDestination, first.expectedPlayerCell)
        assertEquals(1, input.tapCount)

        now = 1_500L
        current = current.copy(
            capturedAtMillis = now,
            navigationProposal = proposal(
                start = intermediate,
                frontier = oldFrontier,
                anchor = intermediate,
                destination = oldDestination,
                timestamp = now,
                revision = 2L,
            ),
        )
        assertIs<BotCommand.Wait>(engine.process(frame(now)).command)
        assertTrue(events.any { it.name == "MOVEMENT_PROGRESS" })

        now = 2_700L
        current = current.copy(
            capturedAtMillis = now,
            navigationProposal = proposal(
                start = intermediate,
                frontier = oldFrontier,
                anchor = intermediate,
                destination = oldDestination,
                timestamp = now,
                revision = 2L,
            ),
        )
        assertIs<BotCommand.Wait>(
            engine.process(frame(now)).command,
            "A fresh WALKABLE player cell after partial progress is a safe replanning origin",
        )
        assertTrue(events.any { it.name == "MINIMAP_DESTINATION_DEFERRED" })
        assertTrue(oldDestination in tracker.deferredMinimapDestinations)
        assertTrue(tracker.failedDirectedEdges.isEmpty())

        now = 3_000L
        current = current.copy(
            capturedAtMillis = now,
            navigationProposal = proposal(
                start = intermediate,
                frontier = intermediate,
                anchor = GridPoint(3, 1),
                destination = alternativeDestination,
                timestamp = now,
                revision = 2L,
            ),
        )
        val alternative = assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(alternativeDestination, alternative.expectedPlayerCell)
        assertEquals(2, input.tapCount, "The alternative may be tapped once; the old destination must not be retried")
        assertTrue(oldDestination in deferred)
    }

    @Test
    fun unsafeMinimapTimeoutClearsPendingActionAndSuppressesOldDestinationAfterResume() = runBlocking {
        var now = 1_000L
        val frontier = GridPoint(2, 2)
        val firstDestination = GridPoint(3, 2)
        val alternativeDestination = GridPoint(2, 3)

        fun proposal(destination: GridPoint, anchor: GridPoint, timestamp: Long): NavigationProposal {
            val width = 5
            val height = 5
            val classes = Array(width * height) { MinimapCellClass.UNKNOWN }
            val confidences = FloatArray(width * height)
            listOf(frontier, anchor).forEach { cell ->
                val index = cell.y * width + cell.x
                classes[index] = MinimapCellClass.WALKABLE
                confidences[index] = 0.90f
            }
            return NavigationProposal(
                start = frontier,
                nextStep = destination,
                goal = destination,
                reachable = true,
                mapConfidence = 0.95f,
                playerConfidence = 0.95f,
                targetConfidence = 0.95f,
                mapRevision = 1L,
                targetPoint = NormalizedPoint(0.68f, 0.43f),
                routeLength = 1,
                minimapTargetPoint = NormalizedPoint(
                    0.20f + destination.x * 0.01f,
                    0.79f + destination.y * 0.01f,
                ),
                routeCells = listOf(frontier, destination),
                routeCellClasses = listOf(MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
                routeCellConfidences = listOf(0.90f, 0f),
                minimapDestinationCell = destination,
                frontierCell = frontier,
                corridorAnchorCell = anchor,
                corridorAnchorClass = MinimapCellClass.WALKABLE,
                corridorAnchorConfidence = 0.90f,
                sourceFrameTimestampMillis = timestamp,
                gridSnapshot = NavigationGrid(width, height, classes, confidences, 1L),
            )
        }

        val initial = GameObservation(
            state = GameState.FLOOR_MAP,
            stateConfidence = 0.95f,
            targets = emptyList(),
            capturedAtMillis = now,
            frameWidth = 1220,
            frameHeight = 2712,
            navigationProposal = proposal(firstDestination, GridPoint(1, 2), now),
        )
        var rawObservation = initial
        var deferredDestinations = emptySet<GridPoint>()
        val recognizer = object : GameScreenRecognizer, NavigationMemoryAwareRecognizer {
            override fun updateNavigationMemory(visitedCells: Set<GridPoint>, failedEdges: Set<NavigationEdge>) = Unit

            override fun updateDeferredMinimapDestinations(destinations: Set<GridPoint>) {
                deferredDestinations = destinations
            }

            override suspend fun recognize(frame: ScreenFrame): GameObservation {
                val selectedProposal = if (rawObservation.navigationProposal == null &&
                    firstDestination in deferredDestinations
                ) {
                    proposal(alternativeDestination, GridPoint(2, 1), frame.capturedAtMillis)
                } else {
                    rawObservation.navigationProposal
                }
                return rawObservation.copy(
                    capturedAtMillis = frame.capturedAtMillis,
                    navigationProposal = selectedProposal,
                )
            }
        }
        val input = RecordingInput()
        val events = mutableListOf<AutomationEvent>()
        val tracker = NavigationProgressTracker()
        val engine = GameAutomationEngine(
            recognizer = recognizer,
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink { events += it },
            clockMillis = { now },
            postconditionTimeoutMillis = 1_000L,
            navigationTracker = tracker,
        )
        engine.start()

        val first = assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(firstDestination, first.expectedPlayerCell)
        assertEquals(1, input.tapCount)

        now = 2_501L
        rawObservation = initial.copy(capturedAtMillis = now, navigationProposal = null)
        val timeout = engine.process(frame(now))
        assertIs<BotCommand.Pause>(timeout.command)
        assertEquals(1, input.tapCount)
        assertTrue(events.any { it.name == "MOVEMENT_TIMEOUT" })

        now = 4_000L
        engine.resume()
        val alternative = assertIs<BotCommand.Tap>(engine.process(frame(now)).command)
        assertEquals(GameTarget.MINIMAP_DESTINATION, alternative.target)
        assertEquals(alternativeDestination, alternative.expectedPlayerCell)
        assertEquals(2, input.tapCount, "Resume must replan from a fresh proposal, not wait on the expired destination")
        assertTrue(firstDestination in deferredDestinations)
        assertTrue(firstDestination in tracker.deferredMinimapDestinations)
        assertTrue(tracker.failedDirectedEdges.isEmpty())
        assertTrue(events.any { it.name == "MINIMAP_DESTINATION_SUPPRESSED" })
        assertTrue(events.any { it.name == "BOT_RESUMED" })
    }

}
