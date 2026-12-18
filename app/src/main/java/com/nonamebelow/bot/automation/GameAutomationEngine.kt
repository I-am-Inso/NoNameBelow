package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.InputController
import com.nonamebelow.bot.platform.DisplayCoordinateMapper
import com.nonamebelow.bot.platform.InputResult
import com.nonamebelow.bot.platform.ScreenFrame

fun interface GameScreenRecognizer {
    suspend fun recognize(frame: ScreenFrame): GameObservation
}

interface SemanticFloorSessionAwareRecognizer {
    fun updateSemanticFloorSession(floorSessionId: Long)
}

interface NavigationMemoryAwareRecognizer {
    fun updateNavigationMemory(visitedCells: Set<GridPoint>, failedEdges: Set<NavigationEdge>)
    /** UNKNOWN minimap terminals suppressed after an attempted tap; they are not blocked. */
    fun updateDeferredMinimapDestinations(destinations: Set<GridPoint>) = Unit
    /** Clear recognizer-local cell/frontier state only after a confirmed new floor or run. */
    fun resetNavigationMemoryForNewFloor() = Unit
}

fun interface AutomationEventSink {
    fun record(event: AutomationEvent)
}

data class AutomationEvent(val name: String, val detail: String, val atMillis: Long)

data class AutomationResult(
    val observation: GameObservation?,
    val command: BotCommand,
    val inputResult: InputResult? = null,
)

/** One bounded observe-decide-act pass with visual postcondition checks. */
class GameAutomationEngine(
    private val recognizer: GameScreenRecognizer,
    private val policy: GameAutomationPolicy,
    private val input: InputController,
    private val events: AutomationEventSink,
    private val clockMillis: () -> Long,
    private val maximumFrameAgeMillis: Long = 1_500L,
    private val minimumActionIntervalMillis: Long = 1_200L,
    private val postconditionTimeoutMillis: Long = 15_000L,
    private val navigationTracker: NavigationProgressTracker = NavigationProgressTracker(),
    private val floorIdentityTracker: FloorHudIdentityTracker = FloorHudIdentityTracker(),
    private val floorCoverageTracker: FloorCoverageTracker = FloorCoverageTracker(),
    private val semanticGraph: FloorSemanticGraph = FloorSemanticGraph(0L),
    private val unknownStateTimeoutMillis: Long = 30_000L,
) {
    init {
        require(unknownStateTimeoutMillis > 0L) { "Unknown-state timeout must be positive" }
    }
    private var lastActionAtMillis: Long? = null
    private var pendingExpectedState: GameState? = null
    private var pendingPlayerCell: GridPoint? = null
    private var pendingProgressAnchorCell: GridPoint? = null
    private var pendingFrontierRevealCell: GridPoint? = null
    private var pendingSourcePlayerCell: GridPoint? = null
    private var pendingSourceMapRevision: Long? = null
    private var pendingVerifyIntermediateProgress = false
    private var pendingActionStartedAtMillis: Long? = null
    private var pendingSinceMillis: Long? = null
    private var lastTarget: GameTarget? = null
    private var lastTargetPoint: com.nonamebelow.bot.platform.NormalizedPoint? = null
    private var lastTargetActionAtMillis: Long? = null
    private var lastSourcePlayerCell: GridPoint? = null
    private var stopped: Boolean = true
    private var halted: Boolean = false
    private var unknownSinceMillis: Long? = null
    private var initialScreenClassified = false
    private var initialTapCandidateState: GameState? = null
    private var pendingSourceState: GameState? = null
    private var postconditionRetryTarget: GameTarget? = null
    private var postconditionRetryExpectedState: GameState? = null
    private var postconditionRetryCount = 0
    private var semanticFloorSessionSequence = 0L
    private val attemptedDoorInteractions = linkedSetOf<String>()
    private val attemptedDoorRegions = linkedMapOf<String, MutableList<com.nonamebelow.bot.platform.NormalizedPoint>>()
    private val doorInteractionAttemptCounts = linkedMapOf<String, Int>()
    private var pendingDoorInteractionNodeId: String? = null
    private var pendingDoorInteractionStartedAtMillis: Long? = null
    private var pendingDoorTapFrameAtMillis: Long? = null
    private var pendingDoorPreexistingPassageIds: Set<String> = emptySet()
    private var pendingDoorLastSemanticScanFrameAtMillis: Long? = null
    private var pendingDoorClosedScanCount: Int = 0
    private var pendingDoorMissingScanCount: Int = 0
    private var lastSemanticTargetId: String? = null
    private var lastObservedState: GameState? = null

    fun semanticGraphSnapshot(): FloorSemanticGraphSnapshot = semanticGraph.snapshot()

    private fun resetSemanticFloorSession() {
        semanticFloorSessionSequence++
        attemptedDoorInteractions.clear()
        attemptedDoorRegions.clear()
        doorInteractionAttemptCounts.clear()
        clearPendingDoorInteraction()
        semanticGraph.resetForNewFloor(semanticFloorSessionSequence)
        (recognizer as? SemanticFloorSessionAwareRecognizer)
            ?.updateSemanticFloorSession(semanticFloorSessionSequence)
        events.record(AutomationEvent("SEMANTIC_FLOOR_SESSION_RESET", "floorSessionId=$semanticFloorSessionSequence", clockMillis()))
    }

    fun start() {
        stopped = false
        halted = false
        unknownSinceMillis = null
        initialScreenClassified = false
        initialTapCandidateState = null
        pendingSourceState = null
        resetPostconditionRetries()
        lastActionAtMillis = null
        pendingExpectedState = null
        pendingPlayerCell = null
            pendingProgressAnchorCell = null
            pendingFrontierRevealCell = null
        pendingSourcePlayerCell = null
        pendingSourceMapRevision = null
        pendingVerifyIntermediateProgress = false
        pendingActionStartedAtMillis = null
        pendingSinceMillis = null
        resetFloorSession(resetHudIdentity = true)
        semanticFloorSessionSequence = semanticGraph.floorSessionId
        resetSemanticFloorSession()
        lastObservedState = null
        events.record(AutomationEvent("BOT_STARTED", "Автономный цикл запущен", clockMillis()))
    }

    /** Resume after a user pause without discarding the current floor's exploration memory. */
    fun resume() {
        stopped = false
        halted = false
        val now = clockMillis()
        unknownSinceMillis = null
        if (pendingPlayerCell != null || pendingExpectedState != null) {
            // Time spent paused must not count against the movement/postcondition timeout.
            pendingSinceMillis = now
            pendingActionStartedAtMillis = now
        }
        if (pendingDoorInteractionNodeId != null) {
            pendingDoorInteractionStartedAtMillis = now
        }
        events.record(AutomationEvent("BOT_RESUMED", "Продолжение текущего этажа", now))
    }

    private fun resetFloorSession(resetHudIdentity: Boolean) {
        navigationTracker.resetForNewFloor()
        floorCoverageTracker.resetForNewFloor()
        (recognizer as? NavigationMemoryAwareRecognizer)?.resetNavigationMemoryForNewFloor()
        if (resetHudIdentity) floorIdentityTracker.reset()
        lastTarget = null
        lastTargetPoint = null
        lastTargetActionAtMillis = null
        lastSourcePlayerCell = null
        lastSemanticTargetId = null
    }

    suspend fun stop(reason: String = "Остановлен пользователем") {
        stopped = true
        halted = true
        pendingExpectedState = null
        pendingPlayerCell = null
            pendingProgressAnchorCell = null
            pendingFrontierRevealCell = null
        pendingSourcePlayerCell = null
        pendingSourceMapRevision = null
        pendingVerifyIntermediateProgress = false
        pendingActionStartedAtMillis = null
        pendingSinceMillis = null
        pendingSourceState = null
        clearPendingDoorInteraction()
        initialTapCandidateState = null
        resetPostconditionRetries()
        input.stop()
        events.record(AutomationEvent("BOT_STOPPED", reason, clockMillis()))
    }

    private fun clearPendingDoorInteraction() {
        pendingDoorInteractionNodeId = null
        pendingDoorInteractionStartedAtMillis = null
        pendingDoorTapFrameAtMillis = null
        pendingDoorPreexistingPassageIds = emptySet()
        pendingDoorLastSemanticScanFrameAtMillis = null
        pendingDoorClosedScanCount = 0
        pendingDoorMissingScanCount = 0
    }

    private fun sameSemanticRegion(
        first: com.nonamebelow.bot.platform.NormalizedPoint?,
        second: com.nonamebelow.bot.platform.NormalizedPoint?,
    ): Boolean = first != null && second != null &&
        kotlin.math.abs(first.x - second.x) <= DOOR_PASSAGE_MATCH_TOLERANCE &&
        kotlin.math.abs(first.y - second.y) <= DOOR_PASSAGE_MATCH_TOLERANCE

    private fun sameDoorRegion(
        first: com.nonamebelow.bot.platform.NormalizedPoint?,
        second: com.nonamebelow.bot.platform.NormalizedPoint?,
    ): Boolean = first != null && second != null &&
        kotlin.math.abs(first.x - second.x) <= DOOR_DUPLICATE_REGION_TOLERANCE &&
        kotlin.math.abs(first.y - second.y) <= DOOR_DUPLICATE_REGION_TOLERANCE

    private fun resetPostconditionRetries() {
        postconditionRetryTarget = null
        postconditionRetryExpectedState = null
        postconditionRetryCount = 0
    }

    private fun clearPendingMovement() {
        pendingExpectedState = null
        pendingPlayerCell = null
        pendingProgressAnchorCell = null
        pendingFrontierRevealCell = null
        pendingSourcePlayerCell = null
        pendingSourceMapRevision = null
        pendingVerifyIntermediateProgress = false
        pendingActionStartedAtMillis = null
        pendingSinceMillis = null
        pendingSourceState = null
    }

    private fun manhattanDistance(a: GridPoint, b: GridPoint): Int =
        kotlin.math.abs(a.x - b.x) + kotlin.math.abs(a.y - b.y)

    suspend fun process(frame: ScreenFrame): AutomationResult {
        if (stopped || halted) return AutomationResult(null, BotCommand.Pause("Бот остановлен или приостановлен защитой"))
        val now = clockMillis()
        val age = now - frame.capturedAtMillis
        if (age < 0L || age > maximumFrameAgeMillis) {
            val command = BotCommand.Pause("Кадр устарел или имеет некорректную временную метку")
            events.record(AutomationEvent("STALE_FRAME", "Возраст кадра: $age мс", now))
            return AutomationResult(null, command)
        }

        (recognizer as? NavigationMemoryAwareRecognizer)?.let { memoryAware ->
            memoryAware.updateNavigationMemory(
                navigationTracker.visitedCells,
                navigationTracker.failedDirectedEdges,
            )
            memoryAware.updateDeferredMinimapDestinations(
                navigationTracker.deferredMinimapDestinations,
            )
        }
        val observation = recognizer.recognize(frame)
        if (observation.state == GameState.HOME) {
            if (lastObservedState != GameState.HOME) resetSemanticFloorSession()
            resetFloorSession(resetHudIdentity = true)
        } else if (observation.state == GameState.FLOOR_MAP) {
            when (floorIdentityTracker.observe(observation.floorHudReading)) {
                FloorIdentityUpdate.INITIALIZED -> events.record(AutomationEvent("FLOOR_IDENTITY_INITIALIZED", floorIdentityTracker.currentIdentity.toString(), now))
                FloorIdentityUpdate.TRANSITION_CONFIRMED -> {
                    if (pendingPlayerCell != null || pendingExpectedState != null || pendingDoorInteractionNodeId != null) {
                        input.cancelPendingAction()
                        pendingPlayerCell = null
            pendingProgressAnchorCell = null
            pendingFrontierRevealCell = null
                        pendingSourcePlayerCell = null
        pendingSourceMapRevision = null
                        pendingVerifyIntermediateProgress = false
                        pendingActionStartedAtMillis = null
                        pendingSinceMillis = null
                        pendingExpectedState = null
                        pendingSourceState = null
                        resetPostconditionRetries()
                        events.record(AutomationEvent("FLOOR_CHANGE_INTERRUPTED_ACTION", "Остановлено ожидающее действие перед началом нового этажа", now))
                    }
                    resetFloorSession(resetHudIdentity = false)
                    resetSemanticFloorSession()
                    events.record(AutomationEvent("FLOOR_CHANGED", floorIdentityTracker.currentIdentity.toString(), now))
                    lastObservedState = observation.state
                    return AutomationResult(
                        observation,
                        BotCommand.Wait("Новый этаж подтверждён; ожидаю свежую мини-карту"),
                    )
                }
                FloorIdentityUpdate.UNKNOWN, FloorIdentityUpdate.UNCHANGED -> Unit
            }
        } else {
            // A candidate floor change must be supported by consecutive map frames.
            // Combat/loading/menu observations break that sequence without changing
            // the currently confirmed floor identity.
            floorIdentityTracker.observe(null)
        }
        lastObservedState = observation.state
        // Only a positively classified dungeon map frame may mutate floor-local
        // objectives or semantic memory. Other screens can carry stale recognizer output.
        val actionableDoorTargets = linkedMapOf<String, DetectedTarget>()
        if (observation.state == GameState.FLOOR_MAP) {
            observation.floorCoverageEvidence?.let(floorCoverageTracker::applyEvidence)
            observation.semanticObservations.forEach { semanticObservation ->
                if (semanticObservation.floorSessionId != semanticGraph.floorSessionId) {
                    events.record(AutomationEvent(
                        "SEMANTIC_EVIDENCE_REJECTED",
                        "staleFloorSession=${semanticObservation.floorSessionId} currentFloorSession=${semanticGraph.floorSessionId} kind=${semanticObservation.kind} frame=${semanticObservation.evidence.sourceFrameId}",
                        now,
                    ))
                } else {
                    val alreadyPresent = semanticGraph.snapshot().nodes.any {
                        it.kind == semanticObservation.kind && it.associationKey == semanticObservation.associationKey
                    }
                    val node = semanticGraph.observe(semanticObservation)
                    val targetPoint = semanticObservation.targetPoint
                    val nearAttemptedDoor = targetPoint != null && attemptedDoorRegions.values.any { regions ->
                        regions.any { attemptedPoint -> sameDoorRegion(attemptedPoint, targetPoint) }
                    }
                    if (node?.kind == SemanticNodeKind.DOOR &&
                        semanticObservation.evidence.state == SemanticEvidenceState.CONFIRMED &&
                        targetPoint != null &&
                        node.id !in attemptedDoorInteractions &&
                        !nearAttemptedDoor
                    ) {
                        actionableDoorTargets[node.id] = DetectedTarget(
                            kind = GameTarget.DOOR_INTERACT,
                            point = semanticObservation.targetPoint,
                            confidence = semanticObservation.evidence.quality,
                            semanticNodeId = node.id,
                        )
                    }
                    if (node != null && !alreadyPresent) {
                        when (node.kind) {
                            SemanticNodeKind.ROOM -> floorCoverageTracker.discover(node.id, FloorObjectiveKind.ROOM, node.cell)
                            SemanticNodeKind.CHEST -> floorCoverageTracker.discover(node.id, FloorObjectiveKind.CHEST, node.cell)
                            SemanticNodeKind.STAIRS -> floorCoverageTracker.discover(node.id, FloorObjectiveKind.STAIRS, node.cell)
                            SemanticNodeKind.PASSAGE, SemanticNodeKind.DOOR, SemanticNodeKind.POINT_OF_INTEREST -> Unit
                        }
                        events.record(AutomationEvent(
                            "SEMANTIC_NODE_CONFIRMED",
                            "id=${node.id} kind=${node.kind} cell=${node.cell} frames=${node.evidence.joinToString(",") { it.sourceFrameId.toString() }}",
                            now,
                        ))
                    }
                }
            }
        }
        if (observation.state == GameState.FLOOR_EXIT) {
            observation.floorCoverageEvidence?.let { evidence ->
                // A recognized exit may corroborate only current stair reachability.
                // The objective ledger and frontier exhaustion are accepted from map
                // frames only and cannot be rewritten by an exit overlay.
                events.record(AutomationEvent(
                    "FLOOR_EXIT_STAIRS_EVIDENCE",
                    "stairsReachable=${evidence.stairsConfirmedReachable}; ignoredObjectives=${evidence.objectives.size}; ignoredFrontierScanComplete=${evidence.frontierScanComplete}",
                    now,
                ))
            }
            if (observation.semanticObservations.isNotEmpty()) {
                events.record(AutomationEvent(
                    "FLOOR_EVIDENCE_REJECTED",
                    "state=FLOOR_EXIT coverage=false semantic=${observation.semanticObservations.size}",
                    now,
                ))
            }
        } else if (observation.floorCoverageEvidence != null || observation.semanticObservations.isNotEmpty()) {
            events.record(AutomationEvent(
                "FLOOR_EVIDENCE_REJECTED",
                "state=${observation.state} coverage=${observation.floorCoverageEvidence != null} semantic=${observation.semanticObservations.size}",
                now,
            ))
        }
        if (observation.state == GameState.FLOOR_MAP &&
            observation.semanticAnalysisPerformed &&
            pendingDoorInteractionNodeId != null
        ) {
            val pendingNode = semanticGraph.snapshot().nodes.firstOrNull {
                it.id == pendingDoorInteractionNodeId
            }
            val scanFrameAt = observation.capturedAtMillis
            if (scanFrameAt > (pendingDoorTapFrameAtMillis ?: Long.MAX_VALUE) &&
                scanFrameAt > (pendingDoorLastSemanticScanFrameAtMillis ?: Long.MIN_VALUE)
            ) {
                pendingDoorLastSemanticScanFrameAtMillis = scanFrameAt
                val stillClosed = observation.semanticObservations.any {
                    it.kind == SemanticNodeKind.DOOR &&
                        it.associationKey == pendingNode?.associationKey &&
                        it.evidence.state == SemanticEvidenceState.CONFIRMED &&
                        it.evidence.sourceFrameId == scanFrameAt &&
                        it.evidence.observedAtMillis > (pendingDoorInteractionStartedAtMillis ?: Long.MAX_VALUE)
                }
                if (stillClosed) {
                    pendingDoorClosedScanCount++
                    pendingDoorMissingScanCount = 0
                } else {
                    pendingDoorClosedScanCount = 0
                    pendingDoorMissingScanCount++
                }
                events.record(AutomationEvent(
                    "DOOR_PRESENCE_SCAN",
                    "door=$pendingDoorInteractionNodeId frame=$scanFrameAt present=$stillClosed closedScans=$pendingDoorClosedScanCount missingScans=$pendingDoorMissingScanCount",
                    now,
                ))
            }
        }
        val decisionObservation = if (actionableDoorTargets.isEmpty()) {
            observation
        } else {
            observation.copy(targets = observation.targets + actionableDoorTargets.values)
        }
        val observationDetail = buildString {
            append("state=${observation.state} confidence=${observation.stateConfidence}")
            append(" frame=${observation.frameWidth}x${observation.frameHeight} ageMs=${age}")
            append(" targets=").append(decisionObservation.targets.joinToString(prefix = "[", postfix = "]") {
                "${it.kind}@${it.point}#${it.confidence}"
            })
            observation.navigationProposal?.let { proposal ->
                append(" nav={start:${proposal.start},next:${proposal.nextStep},goal:${proposal.goal}")
                append(",reachable:${proposal.reachable},mapConfidence:${proposal.mapConfidence}")
                append(",playerConfidence:${proposal.playerConfidence},targetConfidence:${proposal.targetConfidence}")
                append(",mapRevision:${proposal.mapRevision},routeLength:${proposal.routeLength}")
                append(",sourceFrame:${proposal.sourceFrameTimestampMillis},destinationCell:${proposal.minimapDestinationCell}")
                append(",routeCells:${proposal.routeCells.joinToString(";")}")
                append(",routeClasses:${proposal.routeCellClasses.joinToString(",")}")
                append(",routeConfidences:${proposal.routeCellConfidences.joinToString(",")}")
                append(",minimapPoint:${proposal.minimapTargetPoint},fieldPoint:${proposal.targetPoint}}")
            }
            observation.floorCoverageEvidence?.let { evidence ->
                append(" objectives=").append(evidence.objectives.joinToString(prefix = "[", postfix = "]") {
                    "${it.id}:${it.kind}:${it.status}:required=${it.required}:cell=${it.cell}"
                })
                append(" frontierComplete=${evidence.frontierScanComplete} stairsReachable=${evidence.stairsConfirmedReachable}")
            }
            observation.floorHudReading?.let { append(" floorHud=").append(it) }
            if (observation.semanticObservations.isNotEmpty()) {
                append(" semanticEvidence=").append(observation.semanticObservations.joinToString(prefix = "[", postfix = "]") {
                    "${it.kind}:${it.associationKey}:${it.evidence.state}:frame=${it.evidence.sourceFrameId}:quality=${it.evidence.quality}:floor=${it.floorSessionId}"
                })
            }
            val semanticSnapshot = semanticGraph.snapshot()
            append(" semanticNodes=${semanticSnapshot.nodes.size} semanticEdges=${semanticSnapshot.edges.size}")
            observation.recognitionDiagnostics?.let { append(" diagnostics=").append(it) }
        }
        events.record(AutomationEvent("OBSERVATION", observationDetail, now))

        if (observation.state == GameState.UNKNOWN) {
            if (initialTapCandidateState != null) {
                initialTapCandidateState = null
                initialScreenClassified = false
            }
            val since = unknownSinceMillis ?: now.also { unknownSinceMillis = it }
            if (now - since >= unknownStateTimeoutMillis) {
                halted = true
                val reason = "Экран не распознан дольше ${unknownStateTimeoutMillis / 1_000L} с; бот остановлен без касаний"
                events.record(AutomationEvent("UNKNOWN_STATE_TIMEOUT", reason, now))
                return AutomationResult(observation, BotCommand.Pause(reason))
            }
            return AutomationResult(
                observation,
                BotCommand.Wait("Экран загружается или не распознан; жду без касаний"),
            )
        }
        unknownSinceMillis = null
        val isInitialObservation = !initialScreenClassified
        if (isInitialObservation) {
            initialScreenClassified = true
            events.record(
                AutomationEvent(
                    "INITIAL_SCREEN_CLASSIFIED",
                    "${observation.state} confidence=${observation.stateConfidence}",
                    now,
                ),
            )
        }

        if (observation.state == GameState.COMBAT || observation.state == GameState.COMBAT_RESULT) {
            val interruptedDoorId = pendingDoorInteractionNodeId
            val hasPendingAction = pendingPlayerCell != null || pendingExpectedState != null || interruptedDoorId != null
            if (hasPendingAction) {
                val source = pendingSourcePlayerCell
                val destination = pendingPlayerCell
                if (lastTarget == GameTarget.MAP_FRONTIER && source != null && destination != null) {
                    // Combat interrupts the gesture; it is not evidence that this corridor is blocked.
                    navigationTracker.cancelExpectedTransition(source, destination)
                }
                input.cancelPendingAction()
                if (interruptedDoorId != null) {
                    attemptedDoorInteractions.remove(interruptedDoorId)
                    attemptedDoorRegions.remove(interruptedDoorId)
                }
                clearPendingDoorInteraction()
                pendingExpectedState = null
                pendingSourceState = null
                resetPostconditionRetries()
                pendingPlayerCell = null
            pendingProgressAnchorCell = null
            pendingFrontierRevealCell = null
                pendingSourcePlayerCell = null
        pendingSourceMapRevision = null
                pendingVerifyIntermediateProgress = false
                pendingActionStartedAtMillis = null
                pendingSinceMillis = null
                lastTarget = null
                lastTargetPoint = null
                lastTargetActionAtMillis = null
                lastSourcePlayerCell = null
                lastSemanticTargetId = null
                events.record(
                    AutomationEvent(
                        "COMBAT_INTERRUPTED_ACTION",
                        "Ожидающее перемещение отменено; навигационная память этажа сохранена",
                        now,
                    ),
                )
            }
            val reason = if (observation.state == GameState.COMBAT) {
                "Идёт автоматический бой; бот ждёт и не отправляет касания"
            } else {
                "Бой завершён; ожидаю возврата карты подземелья"
            }
            return AutomationResult(observation, BotCommand.Wait(reason))
        }

        if (observation.state == GameState.DUNGEON_ENTRY) {
            val started = pendingSinceMillis
            if (pendingExpectedState != null && started != null &&
                now - started >= MAX_DUNGEON_ENTRY_WAIT_MILLIS
            ) {
                halted = true
                val reason = "Вход в подземелье не подтвердился за отведённое время; бот остановлен"
                events.record(AutomationEvent("DUNGEON_ENTRY_TIMEOUT", reason, now))
                return AutomationResult(observation, BotCommand.Pause(reason))
            }
            return AutomationResult(
                observation,
                BotCommand.Wait("Ожидание завершения загрузки подземелья"),
            )
        }

        val pendingDoorId = pendingDoorInteractionNodeId
        if (pendingDoorId != null) {
            val startedAt = pendingDoorInteractionStartedAtMillis
            val snapshot = semanticGraph.snapshot()
            val doorNode = snapshot.nodes.firstOrNull { it.id == pendingDoorId }
            val openedPassage = snapshot.nodes.firstOrNull { passage ->
                passage.kind == SemanticNodeKind.PASSAGE &&
                    passage.id !in pendingDoorPreexistingPassageIds &&
                    sameSemanticRegion(doorNode?.targetPoint, passage.targetPoint) &&
                    startedAt != null &&
                    passage.evidence.size >= 2 && passage.evidence.all { it.observedAtMillis > startedAt }
            }
            if (openedPassage != null) {
                openedPassage.targetPoint?.let { passagePoint ->
                    val attemptedRegions = attemptedDoorRegions.getOrPut(pendingDoorId) { mutableListOf() }
                    if (attemptedRegions.none { sameDoorRegion(it, passagePoint) }) attemptedRegions += passagePoint
                }
                semanticGraph.connect(
                    SemanticEdge(
                        fromId = pendingDoorId,
                        toId = openedPassage.id,
                        kind = SemanticRelationKind.LEADS_TO,
                    ),
                )
                events.record(AutomationEvent(
                    "DOOR_OPEN_CONFIRMED",
                    "door=$pendingDoorId passage=${openedPassage.id} frames=${openedPassage.evidence.map { it.sourceFrameId }.distinct()}",
                    now,
                ))
                clearPendingDoorInteraction()
            } else if (startedAt != null && now - startedAt >= postconditionTimeoutMillis) {
                val freshClosedDoorFrames = pendingDoorClosedScanCount
                val missingDoorFrames = pendingDoorMissingScanCount
                val attempts = doorInteractionAttemptCounts[pendingDoorId] ?: 0
                if (freshClosedDoorFrames >= REQUIRED_POST_TAP_CLOSED_DOOR_FRAMES &&
                    attempts < MAX_DOOR_INTERACTION_ATTEMPTS
                ) {
                    // The door is still positively present after the previous tap.
                    // Release only this door's attempt lock; the next cycle must
                    // reconfirm it and obtain a new current-frame tap point.
                    attemptedDoorInteractions.remove(pendingDoorId)
                    attemptedDoorRegions.remove(pendingDoorId)
                    events.record(AutomationEvent(
                        "DOOR_RETRY_READY",
                        "door=$pendingDoorId attempts=$attempts freshClosedFrames=$freshClosedDoorFrames; waiting for a new current-frame target",
                        now,
                    ))
                    clearPendingDoorInteraction()
                    return AutomationResult(observation, BotCommand.Wait("Дверь всё ещё закрыта; повторно подтверждаю её перед ограниченной попыткой"))
                }
                halted = true
                val reason = if (attempts >= MAX_DOOR_INTERACTION_ATTEMPTS) {
                    "Дверь $pendingDoorId не открылась после $attempts попыток; бот остановлен"
                } else {
                    "Дверь $pendingDoorId не подтвердила открытие и не была надёжно распознана повторно; бот остановлен"
                }
                events.record(AutomationEvent(
                    "DOOR_INTERACTION_UNCONFIRMED",
                    "$reason freshClosedFrames=$freshClosedDoorFrames missingFrames=$missingDoorFrames attempts=$attempts",
                    now,
                ))
                clearPendingDoorInteraction()
                return AutomationResult(observation, BotCommand.Pause(reason))
            } else {
                return AutomationResult(
                    observation,
                    BotCommand.Wait("Ожидание визуального подтверждения открытия выбранной двери"),
                )
            }
        }

        val pendingTransitionExpectedState = pendingExpectedState
        val pendingTransitionSourceState = pendingSourceState
        if (pendingTransitionExpectedState != null &&
            observation.state != pendingTransitionExpectedState &&
            observation.state != pendingTransitionSourceState &&
            observation.state != GameState.DUNGEON_ENTRY
        ) {
            events.record(
                AutomationEvent(
                    "POSTCONDITION_SUPERSEDED",
                    "Экран изменился: ${pendingTransitionSourceState} → ${observation.state}; выбираю действие по новому экрану",
                    now,
                ),
            )
            pendingExpectedState = null
            pendingSourceState = null
            pendingSinceMillis = null
            resetPostconditionRetries()
        }

        var failedEdgeThisFrame = false

        val expectedCell = pendingPlayerCell
        if (expectedCell != null) {
            val currentCell = observation.navigationProposal?.start
            val progressAnchorCell = pendingProgressAnchorCell
            val frontierRevealCell = pendingFrontierRevealCell
            val currentProposal = observation.navigationProposal
            val currentMapRevision = currentProposal?.mapRevision
            val currentGrid = currentProposal?.gridSnapshot
            val destinationRevealed = currentGrid?.isTraversable(
                expectedCell,
                MinimapFrameAnalyzer.MINIMUM_GRID_CONFIDENCE,
            ) == true
            val frontierRevealConfirmed =
                lastTarget == GameTarget.MINIMAP_DESTINATION &&
                    observation.state == GameState.FLOOR_MAP &&
                    currentCell != null &&
                    frontierRevealCell != null &&
                    currentCell == frontierRevealCell &&
                    pendingSourceMapRevision != null &&
                    currentMapRevision != null &&
                    currentMapRevision != pendingSourceMapRevision &&
                    currentProposal?.sourceFrameTimestampMillis == observation.capturedAtMillis &&
                    destinationRevealed &&
                    currentProposal.mapConfidence >= 0.85f &&
                    currentProposal.playerConfidence >= 0.80f
            if (frontierRevealConfirmed) {
                val sourceRevision = requireNotNull(pendingSourceMapRevision)
                val revision = requireNotNull(currentMapRevision)
                pendingPlayerCell = null
                pendingProgressAnchorCell = null
            pendingFrontierRevealCell = null
                pendingSourcePlayerCell = null
                pendingSourceMapRevision = null
                pendingVerifyIntermediateProgress = false
                pendingActionStartedAtMillis = null
                pendingSinceMillis = null
                val decision = navigationTracker.observe(currentCell, revision)
                if (decision == NavigationProgressDecision.PAUSE) {
                    halted = true
                    return AutomationResult(
                        observation,
                        BotCommand.Pause("Не удалось подтвердить безопасное положение после раскрытия мини-карты"),
                    )
                }
                events.record(
                    AutomationEvent(
                        "MOVEMENT_CONFIRMED",
                        "Игрок достиг известной границы коридора $currentCell; мини-карта раскрыла новую область (revision $sourceRevision→$revision)",
                        now,
                    ),
                )
            } else if (currentCell == expectedCell) {
                pendingPlayerCell = null
            pendingProgressAnchorCell = null
            pendingFrontierRevealCell = null
                pendingSourcePlayerCell = null
        pendingSourceMapRevision = null
                pendingVerifyIntermediateProgress = false
                pendingActionStartedAtMillis = null
                pendingSinceMillis = null
                if (lastTarget == GameTarget.MAP_FRONTIER) {
                    val revision = observation.navigationProposal?.mapRevision ?: 0L
                    val decision = navigationTracker.observe(currentCell, revision)
                    if (decision == NavigationProgressDecision.PAUSE) {
                        halted = true
                        return AutomationResult(observation, BotCommand.Pause("Не удалось подтвердить безопасное положение после движения"))
                    }
                }
                events.record(AutomationEvent("MOVEMENT_CONFIRMED", "Игрок достиг ячейки $currentCell (цель $expectedCell)", now))
            } else {
                val sourceCell = pendingSourcePlayerCell
                val madeProgress = pendingVerifyIntermediateProgress &&
                    currentCell != null && sourceCell != null &&
                    minOf(
                        manhattanDistance(currentCell, expectedCell),
                        progressAnchorCell?.let { manhattanDistance(currentCell, it) } ?: Int.MAX_VALUE,
                    ) <
                    minOf(
                        manhattanDistance(sourceCell, expectedCell),
                        progressAnchorCell?.let { manhattanDistance(sourceCell, it) } ?: Int.MAX_VALUE,
                    )
                if (madeProgress) {
                    pendingSourcePlayerCell = currentCell
                    pendingSinceMillis = now
                    events.record(AutomationEvent("MOVEMENT_PROGRESS", "Игрок приближается к $expectedCell: $currentCell", now))
                }
                val started = pendingSinceMillis ?: now
                val actionStarted = pendingActionStartedAtMillis ?: started
                if (now - started >= postconditionTimeoutMillis ||
                    now - actionStarted >= MAXIMUM_PROGRESS_ACTION_DURATION_MILLIS
                ) {
                    if (lastTarget == GameTarget.MINIMAP_DESTINATION) {
                        // A minimap terminal is UNKNOWN by design. A timeout is not proof
                        // that the cell is blocked; replan only when a fresh frame confirms
                        // that the player is still safely at the known corridor frontier.
                        val canSafelyReplan =
                            observation.state == GameState.FLOOR_MAP &&
                                observation.stateConfidence >= 0.90f &&
                                currentCell != null &&
                                frontierRevealCell != null &&
                                currentCell == frontierRevealCell &&
                                currentProposal != null &&
                                currentGrid != null &&
                                currentProposal.sourceFrameTimestampMillis == observation.capturedAtMillis &&
                                observation.capturedAtMillis > actionStarted &&
                                currentProposal.mapConfidence >= 0.85f &&
                                currentProposal.playerConfidence >= 0.80f &&
                                currentGrid.isTraversable(
                                    frontierRevealCell,
                                    MinimapFrameAnalyzer.MINIMUM_GRID_CONFIDENCE,
                                ) &&
                                currentGrid.classAt(expectedCell) == MinimapCellClass.UNKNOWN
                        if (!canSafelyReplan) {
                            // The exact UNKNOWN terminal was already tapped. Suppress it for
                            // this floor even though the player's position is uncertain: this
                            // prevents resume from blindly replaying the same destination.
                            // It remains UNKNOWN (not BLOCKED), and no failed edge is inferred.
                            navigationTracker.deferMinimapDestination(expectedCell)
                            events.record(
                                AutomationEvent(
                                    "MINIMAP_DESTINATION_SUPPRESSED",
                                    "destination=$expectedCell remains UNKNOWN; suppressed after an unverified attempt; player position is not confirmed",
                                    now,
                                ),
                            )
                            clearPendingMovement()
                            halted = true
                            val reason = "Цель мини-карты не подтверждена, а безопасная позиция игрока не доказана; бот остановлен"
                            events.record(AutomationEvent("MOVEMENT_TIMEOUT", reason, now))
                            return AutomationResult(observation, BotCommand.Pause(reason))
                        }

                        val confirmedCell = requireNotNull(currentCell)
                        val revision = requireNotNull(currentMapRevision)
                        val decision = navigationTracker.observe(confirmedCell, revision)
                        if (decision == NavigationProgressDecision.PAUSE) {
                            halted = true
                            val reason = "После тайм-аута мини-карты не удалось подтвердить безопасную позицию; бот остановлен"
                            events.record(AutomationEvent("MOVEMENT_TIMEOUT", reason, now))
                            return AutomationResult(observation, BotCommand.Pause(reason))
                        }

                        navigationTracker.deferMinimapDestination(expectedCell)
                        events.record(
                            AutomationEvent(
                                "MINIMAP_DESTINATION_DEFERRED",
                                "destination=$expectedCell remains UNKNOWN; excluded from future minimap terminal candidates on this floor",
                                now,
                            ),
                        )

                        pendingExpectedState = null
                        pendingPlayerCell = null
                        pendingProgressAnchorCell = null
                        pendingFrontierRevealCell = null
                        pendingSourcePlayerCell = null
                        pendingSourceMapRevision = null
                        pendingVerifyIntermediateProgress = false
                        pendingActionStartedAtMillis = null
                        pendingSinceMillis = null
                        pendingSourceState = null
                        events.record(
                            AutomationEvent(
                                "MINIMAP_DESTINATION_TIMEOUT",
                                "destination=$expectedCell remains UNKNOWN; player confirmed at frontier=$confirmedCell; no blocked edge inferred",
                                now,
                            ),
                        )
                        return AutomationResult(
                            observation,
                            BotCommand.Wait("Путь по мини-карте не подтвердился; ожидаю новый маршрут по свежему кадру"),
                        )
                    } else if (lastTarget == GameTarget.MAP_FRONTIER && currentCell != null) {
                        val revision = observation.navigationProposal?.mapRevision ?: 0L
                        val failedSource = pendingSourcePlayerCell
                        val decision = navigationTracker.observe(currentCell, revision)
                        pendingPlayerCell = null
            pendingProgressAnchorCell = null
            pendingFrontierRevealCell = null
                        pendingSourcePlayerCell = null
        pendingSourceMapRevision = null
                        pendingVerifyIntermediateProgress = false
                        pendingActionStartedAtMillis = null
                        pendingSinceMillis = null
                        if (decision == NavigationProgressDecision.NO_PROGRESS) {
                            failedEdgeThisFrame = true
                            events.record(AutomationEvent("NAVIGATION_EDGE_FAILED", "Переход ${failedSource}→${expectedCell} исключён; перестраиваю маршрут", now))
                        } else {
                            halted = true
                            val reason = "Нет безопасного подтверждения движения ($decision); бот остановлен"
                            events.record(AutomationEvent("MOVEMENT_TIMEOUT", reason, now))
                            return AutomationResult(observation, BotCommand.Pause(reason))
                        }
                    } else {
                        halted = true
                        val reason = "Перемещение к $expectedCell не подтверждено; бот остановлен"
                        events.record(AutomationEvent("MOVEMENT_TIMEOUT", reason, now))
                        return AutomationResult(observation, BotCommand.Pause(reason))
                    }
                } else {
                    return AutomationResult(observation, BotCommand.Wait("Ожидание перемещения к $expectedCell"))
                }
            }
        }

        val expectedState = pendingExpectedState
        if (expectedState != null) {
            if (observation.state == expectedState && observation.stateConfidence >= 0.90f) {
                pendingExpectedState = null
                pendingSourceState = null
                pendingSinceMillis = null
                resetPostconditionRetries()
                events.record(AutomationEvent("POSTCONDITION_CONFIRMED", expectedState.name, now))
            } else {
                val started = pendingSinceMillis ?: now
                if (now - started >= postconditionTimeoutMillis) {
                    val sourceState = pendingSourceState
                    val retryKeyMatches = postconditionRetryTarget != null &&
                        postconditionRetryExpectedState == expectedState
                    // Continue closes a modal. If its postcondition is delayed or missed,
                    // repeating the tap can act on a different screen; require one attempt only.
                    val retryAllowed = postconditionRetryTarget != GameTarget.REWARD_CONTINUE
                    if (sourceState != null &&
                        observation.state == sourceState &&
                        retryKeyMatches &&
                        retryAllowed &&
                        postconditionRetryCount < MAX_POSTCONDITION_RETRIES
                    ) {
                        postconditionRetryCount++
                        pendingExpectedState = null
                        pendingSourceState = null
                        pendingSinceMillis = null
                        val detail = "Постусловие $expectedState не подтверждено; экран $sourceState распознан повторно, попытка ${postconditionRetryCount}/$MAX_POSTCONDITION_RETRIES"
                        events.record(AutomationEvent("POSTCONDITION_RETRY", detail, now))
                        return AutomationResult(
                            observation,
                            BotCommand.Wait("Экран $sourceState не изменился; повторно распознаю его перед новой попыткой"),
                        )
                    }
                    halted = true
                    val reason = "Не подтвержден переход в состояние $expectedState после ${postconditionRetryCount + 1} попыток; бот остановлен"
                    events.record(AutomationEvent("POSTCONDITION_TIMEOUT", reason, now))
                    return AutomationResult(observation, BotCommand.Pause(reason))
                }
                return AutomationResult(observation, BotCommand.Wait("Ожидание визуального подтверждения: $expectedState"))
            }
        }

        if (failedEdgeThisFrame) {
            return AutomationResult(observation, BotCommand.Wait("Неудачный переход записан; перестраиваю маршрут по следующему кадру"))
        }

        val stableProposal = observation.navigationProposal
        if (stableProposal != null && pendingPlayerCell == null) {
            navigationTracker.observe(stableProposal.start, stableProposal.mapRevision)
        }
        val command = policy.decide(decisionObservation)
        events.record(AutomationEvent("POLICY_DECISION", when (command) {
            is BotCommand.Tap -> "TAP target=${command.target} point=${command.point} expected=${command.expectedState} source=${command.sourcePlayerCell} destination=${command.expectedPlayerCell}"
            is BotCommand.Wait -> "WAIT reason=${command.reason}"
            is BotCommand.Pause -> "PAUSE reason=${command.reason}"
        }, now))
        if (command is BotCommand.Tap && command.target == GameTarget.FLOOR_EXIT) {
            val stairsConfirmed = observation.floorCoverageEvidence?.stairsConfirmedReachable == true
            if (!floorCoverageTracker.canDescend(stairsConfirmed)) {
                val reason = if (!stairsConfirmed) {
                    "Спуск запрещён: достижимость лестницы не подтверждена распознаванием"
                } else {
                    "Спуск отложен: в режиме ${floorCoverageTracker.mode} остаются неисследованные цели этажа"
                }
                events.record(AutomationEvent("FLOOR_EXIT_BLOCKED", reason, now))
                return AutomationResult(observation, BotCommand.Wait(reason))
            }
        }
        if (isInitialObservation && command is BotCommand.Tap && command.target.isEntryTransitionTarget()) {
            initialTapCandidateState = observation.state
            return AutomationResult(
                observation,
                BotCommand.Wait("Экран ${observation.state} распознан; подтверждаю его следующим кадром перед первым касанием"),
            )
        }
        val candidateState = initialTapCandidateState
        if (candidateState != null) {
            if (observation.state == candidateState) {
                initialTapCandidateState = null
            } else if (command is BotCommand.Tap && command.target.isEntryTransitionTarget()) {
                initialTapCandidateState = observation.state
                return AutomationResult(
                    observation,
                    BotCommand.Wait("Экран изменился на ${observation.state}; подтверждаю новое состояние перед касанием"),
                )
            } else {
                initialTapCandidateState = null
            }
        }

        if (command !is BotCommand.Tap) {
            if (command is BotCommand.Pause) events.record(AutomationEvent("SAFE_PAUSE", command.reason, now))
            return AutomationResult(observation, command)
        }

        val previousActionAt = lastActionAtMillis
        if (previousActionAt != null && now - previousActionAt < minimumActionIntervalMillis) {
            return AutomationResult(observation, BotCommand.Wait("Защита от слишком частых действий"))
        }
        val previousTargetAt = lastTargetActionAtMillis
        if (command.target == lastTarget && command.point == lastTargetPoint &&
            command.sourcePlayerCell == lastSourcePlayerCell &&
            command.semanticNodeId == lastSemanticTargetId &&
            previousTargetAt != null && now - previousTargetAt < 5_000L
        ) {
            halted = true
            return AutomationResult(observation, BotCommand.Pause("Повтор той же точки заблокирован"))
        }

        if (command.target == GameTarget.MAP_FRONTIER) {
            val source = command.sourcePlayerCell
            val destination = command.expectedPlayerCell
            val revision = observation.navigationProposal?.mapRevision ?: 0L
            if (source == null || destination == null || !navigationTracker.expectTransition(source, destination, revision)) {
                halted = true
                return AutomationResult(observation, BotCommand.Pause("Переход уже не разрешён навигационной памятью; бот остановлен"))
            }
        }
        val framePoint = try {
            DisplayCoordinateMapper.toFramePixels(
                command.point,
                observation.frameWidth,
                observation.frameHeight,
            )
        } catch (error: IllegalArgumentException) {
            halted = true
            val reason = "Не удалось привязать цель к текущему кадру: ${error.message}"
            events.record(AutomationEvent("ACTION_FAILED", reason, now))
            return AutomationResult(observation, BotCommand.Pause(reason))
        }
        // Both movement surfaces are discrete taps: the game field directs local frontier
        // exploration; the minimap selects a destination on already revealed terrain.
        val result = input.tapFramePixel(framePoint)
        if (result == InputResult.Dispatched) {
            lastActionAtMillis = now
            lastTarget = command.target
            lastTargetPoint = command.point
            lastTargetActionAtMillis = now
            lastSourcePlayerCell = command.sourcePlayerCell
            lastSemanticTargetId = command.semanticNodeId
            if (command.target == GameTarget.DOOR_INTERACT) {
                val semanticNodeId = command.semanticNodeId
                if (semanticNodeId == null) {
                    halted = true
                    return AutomationResult(observation, BotCommand.Pause("Нельзя нажать дверь без подтверждённого узла графа"))
                }
                pendingDoorInteractionNodeId = semanticNodeId
                pendingDoorInteractionStartedAtMillis = now
                pendingDoorTapFrameAtMillis = frame.capturedAtMillis
                val attemptCount = (doorInteractionAttemptCounts[semanticNodeId] ?: 0) + 1
                doorInteractionAttemptCounts[semanticNodeId] = attemptCount
                pendingDoorPreexistingPassageIds = semanticGraph.snapshot().nodes
                    .filter { it.kind == SemanticNodeKind.PASSAGE }
                    .map { it.id }
                    .toSet()
                attemptedDoorInteractions += semanticNodeId
                attemptedDoorRegions.getOrPut(semanticNodeId) { mutableListOf() }.add(command.point)
                pendingExpectedState = null
                pendingSourceState = null
                pendingSinceMillis = now
                resetPostconditionRetries()
                events.record(AutomationEvent(
                    "DOOR_INTERACTION_DISPATCHED",
                    "door=$semanticNodeId attempt=$attemptCount/$MAX_DOOR_INTERACTION_ATTEMPTS point=${command.point} frame=${observation.frameWidth}x${observation.frameHeight}",
                    now,
                ))
            } else {
                pendingExpectedState = if (command.expectedPlayerCell == null) command.expectedState else null
                if (command.expectedPlayerCell == null) {
                val sameRetryTransition = postconditionRetryTarget == command.target &&
                    postconditionRetryExpectedState == command.expectedState
                if (!sameRetryTransition) {
                    postconditionRetryTarget = command.target
                    postconditionRetryExpectedState = command.expectedState
                    postconditionRetryCount = 0
                }
                pendingSourceState = observation.state
                } else {
                    pendingSourceState = null
                }
            }
            pendingPlayerCell = command.expectedPlayerCell
            pendingProgressAnchorCell = command.progressAnchorPlayerCell
            pendingFrontierRevealCell = command.frontierRevealPlayerCell
            pendingSourcePlayerCell = command.sourcePlayerCell
            pendingSourceMapRevision = if (command.target == GameTarget.MINIMAP_DESTINATION) {
                observation.navigationProposal?.mapRevision
            } else {
                null
            }
            pendingVerifyIntermediateProgress = command.verifyIntermediateProgress
            pendingActionStartedAtMillis = now
            pendingSinceMillis = now
            val inputMode = when (command.target) {
                GameTarget.MAP_FRONTIER -> "GAME_FIELD_TAP"
                GameTarget.MINIMAP_DESTINATION -> "MINIMAP_TAP"
                GameTarget.DOOR_INTERACT -> "DOOR_INTERACTION"
                else -> "TAP"
            }
            events.record(AutomationEvent("ACTION_DISPATCHED", "mode=$inputMode target=${command.target} semanticNode=${command.semanticNodeId} framePixels=(${framePoint.x},${framePoint.y}) frame=${framePoint.frameWidth}x${framePoint.frameHeight} normalized=${command.point} expectedState=${command.expectedState} sourceCell=${command.sourcePlayerCell} expectedCell=${command.expectedPlayerCell} progressAnchorCell=${command.progressAnchorPlayerCell} verifyIntermediate=${command.verifyIntermediateProgress} mapRevision=${observation.navigationProposal?.mapRevision}", now))
        } else {
            if (command.target == GameTarget.MAP_FRONTIER && command.sourcePlayerCell != null && command.expectedPlayerCell != null) {
                navigationTracker.cancelExpectedTransition(command.sourcePlayerCell, command.expectedPlayerCell)
            }
            halted = true
            events.record(AutomationEvent("ACTION_FAILED", result.toString(), now))
        }
        return AutomationResult(observation, command, result)
    }

    private fun GameTarget.isEntryTransitionTarget(): Boolean =
        this == GameTarget.ENTER_DUNGEON || this == GameTarget.DESCEND_DUNGEON

    private companion object {
        const val MAXIMUM_PROGRESS_ACTION_DURATION_MILLIS = 60_000L
        const val MAX_DUNGEON_ENTRY_WAIT_MILLIS = 45_000L
        const val MAX_POSTCONDITION_RETRIES = 2
        const val DOOR_PASSAGE_MATCH_TOLERANCE = 0.035f
        const val DOOR_DUPLICATE_REGION_TOLERANCE = 0.06f
        const val REQUIRED_POST_TAP_CLOSED_DOOR_FRAMES = 2
        const val MAX_DOOR_INTERACTION_ATTEMPTS = 3
    }
}
