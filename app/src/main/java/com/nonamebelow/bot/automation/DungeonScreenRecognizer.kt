package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import kotlinx.coroutines.CancellationException

/**
 * Recognizes the dungeon HUD and builds a minimap target only after the player marker
 * remains in the same cell for two consecutive captured frames.
 */
class DungeonScreenRecognizer(
    private val minimapAnalyzer: MinimapFrameAnalyzer = MinimapFrameAnalyzer(),
    private val floorHudReader: FloorHudFrameReader? = null,
    private val combatScreenAnalyzer: CombatScreenAnalyzer = CombatScreenAnalyzer(),
    private val entryMenuTextReader: DungeonEntryTextFrameReader? = null,
    private val doorPassageAnalyzer: DoorPassageAnalyzer = DoorPassageAnalyzer(),
    private val chestAnalyzer: ChestAnalyzer = ChestAnalyzer(),
    private val treasureRewardAnalyzer: TreasureRewardAnalyzer = TreasureRewardAnalyzer(),
) : GameScreenRecognizer, NavigationMemoryAwareRecognizer, SemanticFloorSessionAwareRecognizer {
    private var semanticFloorSessionId: Long = 0L
    private var lastSemanticAnalysisAtMillis: Long = Long.MIN_VALUE

    override fun updateSemanticFloorSession(floorSessionId: Long) {
        require(floorSessionId >= 0L)
        if (semanticFloorSessionId != floorSessionId) {
            lastSemanticAnalysisAtMillis = Long.MIN_VALUE
        }
        semanticFloorSessionId = floorSessionId
    }
    private var externalVisitedCells: Set<GridPoint> = emptySet()
    private var externalFailedEdges: Set<NavigationEdge> = emptySet()
    private var externalDeferredMinimapDestinations: Set<GridPoint> = emptySet()

    override fun updateNavigationMemory(visitedCells: Set<GridPoint>, failedEdges: Set<NavigationEdge>) {
        externalVisitedCells = visitedCells.toSet()
        externalFailedEdges = failedEdges.toSet()
    }

    override fun updateDeferredMinimapDestinations(destinations: Set<GridPoint>) {
        externalDeferredMinimapDestinations = destinations.toSet()
    }

    override fun resetNavigationMemoryForNewFloor() {
        externalVisitedCells = emptySet()
        externalFailedEdges = emptySet()
        externalDeferredMinimapDestinations = emptySet()
        lastSemanticAnalysisAtMillis = Long.MIN_VALUE
        previousPlayerCell = null
        stablePlayerFrames = 0
        playerPositionContinuityGuard.reset()
        visitedCells.clear()
        frontierObjectiveTracker.reset()
    }

    private data class SemanticScanResult(
        val observations: List<SemanticCandidateObservation>,
        val performed: Boolean,
    )

    private fun analyzeSemanticObjects(frame: ScreenFrame): SemanticScanResult {
        val previousScanAt = lastSemanticAnalysisAtMillis
        if (previousScanAt != Long.MIN_VALUE) {
            if (frame.capturedAtMillis <= previousScanAt) return SemanticScanResult(emptyList(), false)
            if (frame.capturedAtMillis - previousScanAt < SEMANTIC_ANALYSIS_INTERVAL_MILLIS) {
                return SemanticScanResult(emptyList(), false)
            }
        }
        lastSemanticAnalysisAtMillis = frame.capturedAtMillis
        return SemanticScanResult(
            // Ordinary doors open automatically when the game pathfinds to a minimap frontier.
            // Keep the detector for future key-lock work, but do not run it in live navigation.
            observations = chestAnalyzer.semanticObservations(frame, semanticFloorSessionId),
            performed = true,
        )
    }

    private var previousPlayerCell: GridPoint? = null
    private var stablePlayerFrames = 0
    private val playerPositionContinuityGuard = PlayerPositionContinuityGuard()
    private val visitedCells = linkedSetOf<GridPoint>()
    private val frontierObjectiveTracker = FrontierObjectiveTracker()

    override suspend fun recognize(frame: ScreenFrame): GameObservation {
        // Structural entry/combat states are evaluated before the weaker HOME heuristic.
        var screen = combatScreenAnalyzer.analyze(frame)
        if (screen.state == CombatVisualState.DUNGEON_ENTRY_MENU_UNCERTAIN && entryMenuTextReader != null) {
            val evidence = try {
                entryMenuTextReader.readEntryMenu(frame)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            val sourceTimestamp = evidence?.sourceFrameTimestampMillis
            val evidenceIsFresh = evidence != null && (
                sourceTimestamp == null ||
                    (frame.capturedAtMillis >= sourceTimestamp &&
                        frame.capturedAtMillis - sourceTimestamp <= MAX_ENTRY_OCR_EVIDENCE_AGE_MILLIS)
                )
            if (evidenceIsFresh && evidence != null) {
                screen = combatScreenAnalyzer.analyze(frame, evidence)
                if (screen.state == CombatVisualState.DUNGEON_ENTRY_MENU_UNCERTAIN) {
                    screen = screen.copy(
                        diagnostics = listOfNotNull(screen.diagnostics, "ocr=geometry-rejected").joinToString(" "),
                    )
                }
            } else {
                screen = screen.copy(
                    diagnostics = listOfNotNull(
                        screen.diagnostics,
                        if (evidence == null) "ocr=no-positive-evidence" else "ocr=stale",
                    ).joinToString(" "),
                )
            }
        }
        when (screen.state) {
            CombatVisualState.DUNGEON_ENTRY_MENU -> {
                previousPlayerCell = null
                stablePlayerFrames = 0
                val descendTarget = screen.descendTarget
                    ?: return observation(frame, GameState.UNKNOWN, UNKNOWN_CONFIDENCE, screen.diagnostics)
                val menuConfidence = when {
                    screen.diagnostics?.contains("entry-menu=open-ocr") == true ->
                        OCR_ASSISTED_ENTRY_MENU_CONFIDENCE
                    screen.diagnostics?.contains("entry-menu=open-degraded") == true ->
                        DEGRADED_ENTRY_MENU_CONFIDENCE
                    else -> 0.96f
                }
                return GameObservation(
                    state = GameState.DUNGEON_ENTRY_MENU,
                    stateConfidence = menuConfidence,
                    targets = listOf(
                        DetectedTarget(
                            kind = GameTarget.DESCEND_DUNGEON,
                            point = descendTarget,
                            confidence = menuConfidence,
                        ),
                    ),
                    capturedAtMillis = frame.capturedAtMillis,
                    frameWidth = frame.width,
                    frameHeight = frame.height,
                    recognitionDiagnostics = screen.diagnostics,
                )
            }
            CombatVisualState.DUNGEON_ENTRY_MENU_CLOSED -> {
                previousPlayerCell = null
                stablePlayerFrames = 0
                return observation(frame, GameState.DUNGEON_ENTRY_LOCKED, ENTRY_LOCKED_CONFIDENCE, screen.diagnostics)
            }
            CombatVisualState.DUNGEON_ENTRY_MENU_UNCERTAIN -> {
                previousPlayerCell = null
                stablePlayerFrames = 0
                return observation(frame, GameState.UNKNOWN, UNKNOWN_CONFIDENCE, screen.diagnostics)
            }
            CombatVisualState.DUNGEON_ENTRY -> {
                previousPlayerCell = null
                stablePlayerFrames = 0
                return observation(frame, GameState.DUNGEON_ENTRY, ENTRY_CONFIDENCE)
            }
            CombatVisualState.COMBAT -> {
                previousPlayerCell = null
                stablePlayerFrames = 0
                return observation(frame, GameState.COMBAT, COMBAT_CONFIDENCE)
            }
            CombatVisualState.COMBAT_RESULT -> {
                previousPlayerCell = null
                stablePlayerFrames = 0
                return observation(frame, GameState.COMBAT_RESULT, COMBAT_RESULT_CONFIDENCE)
            }
            CombatVisualState.NONE -> Unit
        }

        val reward = treasureRewardAnalyzer.analyze(frame)
        if (reward != null) {
            previousPlayerCell = null
            stablePlayerFrames = 0
            return GameObservation(
                state = GameState.CHEST_REWARD,
                stateConfidence = REWARD_CONFIDENCE,
                targets = listOf(
                    DetectedTarget(
                        kind = GameTarget.REWARD_CONTINUE,
                        point = reward.continuePoint,
                        confidence = reward.confidence,
                    ),
                ),
                capturedAtMillis = frame.capturedAtMillis,
                frameWidth = frame.width,
                frameHeight = frame.height,
                recognitionDiagnostics = "treasure-reward confidence=${reward.confidence}",
            )
        }

        val features = extractFeatures(frame)
        val homeCandidate = features.homeEnterTextGoldRatio >= HOME_ENTER_TEXT_MIN &&
            features.homeEnterIconGoldRatio >= HOME_ENTER_ICON_MIN
        val recognized = features.floorBadgeTextLikeRatio >= FLOOR_BADGE_TEXT_MIN &&
            features.minimapGoldRatio >= MINIMAP_GOLD_MIN &&
            features.hudGoldRatio >= HUD_GOLD_MIN &&
            features.fieldVariationRatio >= FIELD_VARIATION_MIN
        // A gold-colored button/decorative patch can occur in a dungeon frame. Any
        // independent dungeon HUD cue vetoes HOME; ambiguous frames then fail closed.
        val hasDungeonHudEvidence =
            features.floorBadgeTextLikeRatio >= FLOOR_BADGE_TEXT_MIN ||
                features.minimapGoldRatio >= MINIMAP_GOLD_MIN ||
                features.hudGoldRatio >= HUD_GOLD_MIN

        if (homeCandidate && !recognized && !hasDungeonHudEvidence) {
            resetNavigationMemoryForNewFloor()
            return GameObservation(
                state = GameState.HOME,
                stateConfidence = HOME_CONFIDENCE,
                targets = listOf(
                    DetectedTarget(
                        kind = GameTarget.ENTER_DUNGEON,
                        point = com.nonamebelow.bot.platform.NormalizedPoint(HOME_ENTER_X, HOME_ENTER_Y),
                        confidence = HOME_TARGET_CONFIDENCE,
                    ),
                ),
                capturedAtMillis = frame.capturedAtMillis,
                frameWidth = frame.width,
                frameHeight = frame.height,
                recognitionDiagnostics = "home-confirmed textGold=${features.homeEnterTextGoldRatio} iconGold=${features.homeEnterIconGoldRatio}",
            )
        }

        if (!recognized) {
            previousPlayerCell = null
            stablePlayerFrames = 0
            return observation(frame, GameState.UNKNOWN, UNKNOWN_CONFIDENCE)
        }

        // mapRevision changes as new territory is revealed. It is not a floor identity:
        // preserve visited cells throughout incremental exploration of the same floor.
        val combinedVisited = visitedCells + externalVisitedCells
        val minimap = try {
            minimapAnalyzer.analyze(
                frame = frame,
                visitedCells = combinedVisited,
                blockedEdges = externalFailedEdges,
                deferredMinimapDestinations = externalDeferredMinimapDestinations,
            )
        } catch (_: IllegalArgumentException) { null }
        val cell = minimap?.playerCell
        val continuity = cell?.let { playerPositionContinuityGuard.evaluate(it, frame.capturedAtMillis) }
        if (cell == null || continuity?.accepted != true) {
            // Keep the last confirmed anchor when a candidate is implausible. A static
            // decorative glyph must not replace the player position after two frames.
            previousPlayerCell = null
            stablePlayerFrames = 0
        } else if (cell == previousPlayerCell) {
            stablePlayerFrames++
        } else {
            previousPlayerCell = cell
            stablePlayerFrames = 1
        }

        if (stablePlayerFrames >= REQUIRED_STABLE_PLAYER_FRAMES && cell != null) {
            if (playerPositionContinuityGuard.confirm(cell, frame.capturedAtMillis)) {
                visitedCells.add(cell)
            } else {
                previousPlayerCell = null
                stablePlayerFrames = 0
            }
        }

        val proposal = if (stablePlayerFrames >= REQUIRED_STABLE_PLAYER_FRAMES &&
            minimap != null && minimap.walkableCellCount >= MINIMUM_WALKABLE_CELLS
        ) {
            val route = minimap.routeProposal
            if (route == null) {
                // Still publish the stable player cell so an in-flight movement can be verified.
                NavigationProposal(
                    start = cell!!,
                    nextStep = null,
                    goal = cell,
                    reachable = false,
                    mapConfidence = MAP_CONFIDENCE,
                    playerConfidence = minimap.playerConfidence,
                    targetConfidence = 0f,
                    mapRevision = minimap.grid.mapRevision,
                    targetPoint = null,
                    sourceFrameTimestampMillis = frame.capturedAtMillis,
                    gridSnapshot = minimap.grid,
                )
            } else {
                NavigationProposal(
                    start = cell!!,
                    nextStep = route.nextStep,
                    goal = route.goal,
                    reachable = route.path.size >= 2,
                    mapConfidence = MAP_CONFIDENCE,
                    playerConfidence = minimap.playerConfidence,
                    targetConfidence = TARGET_CONFIDENCE,
                    mapRevision = minimap.grid.mapRevision,
                    targetPoint = gameFieldDirectionPoint(route.nextStep?.let { it.x - cell!!.x } ?: 0, route.nextStep?.let { it.y - cell!!.y } ?: 0),
                    routeLength = (route.path.size - 1).coerceAtLeast(0),
                    minimapTargetPoint = (route.minimapDestination
                        ?: route.goal.takeIf { route.path.size - 1 >= MINIMAP_TRAVEL_MIN_STEPS })
                        ?.let(::minimapDestinationPoint),
                    routeCells = route.path,
                    routeCellClasses = route.path.map { minimap.grid.classAt(it) ?: MinimapCellClass.UNKNOWN },
                    routeCellConfidences = route.path.map { minimap.grid.confidenceAt(it) ?: 0f },
                    minimapDestinationCell = route.minimapDestination
                        ?: route.goal.takeIf { route.path.size - 1 >= MINIMAP_TRAVEL_MIN_STEPS },
                    frontierCell = route.frontierCell.takeIf { route.minimapDestination != null },
                    corridorAnchorCell = route.corridorAnchorCell,
                    corridorAnchorClass = route.corridorAnchorCell?.let { minimap.grid.classAt(it) },
                    corridorAnchorConfidence = route.corridorAnchorCell?.let { minimap.grid.confidenceAt(it) } ?: 0f,
                    sourceFrameTimestampMillis = frame.capturedAtMillis,
                    gridSnapshot = minimap.grid,
                )
            }
        } else null

        val stableCell = cell?.takeIf { stablePlayerFrames >= REQUIRED_STABLE_PLAYER_FRAMES }
        val selectedFrontier = if (stableCell != null &&
            minimap != null && minimap.walkableCellCount >= MINIMUM_WALKABLE_CELLS
        ) minimap.routeProposal?.frontierCell else null
        val floorEvidence = frontierObjectiveTracker.observe(stableCell, selectedFrontier)

        val floorHudReading = floorHudReader?.read(frame)
        val semanticScan = analyzeSemanticObjects(frame)

        return GameObservation(
            state = GameState.FLOOR_MAP,
            stateConfidence = RECOGNIZED_CONFIDENCE,
            targets = emptyList(),
            capturedAtMillis = frame.capturedAtMillis,
            frameWidth = frame.width,
            frameHeight = frame.height,
            navigationProposal = proposal,
            floorHudReading = floorHudReading,
            floorCoverageEvidence = floorEvidence,
            semanticObservations = semanticScan.observations,
            semanticAnalysisPerformed = semanticScan.performed,
            recognitionDiagnostics = buildString {
                if (homeCandidate) {
                    append("home-candidate-suppressed badge=${features.floorBadgeTextLikeRatio} minimapGold=${features.minimapGoldRatio} hudGold=${features.hudGoldRatio} ")
                }
                append("minimap-player=${minimap?.playerCell} markerCandidates=${minimap?.playerMarkerCandidateCount ?: 0} markerAmbiguous=${minimap?.playerMarkerAmbiguous ?: false}")
                continuity?.takeIf { !it.accepted }?.let { rejected ->
                    append(
                        " player-cell-rejected from=${rejected.previousCell} to=${cell}" +
                            " jump=${rejected.displacementCells} max=${rejected.maximumAllowedCells}" +
                            " ageMs=${rejected.elapsedMillis}"
                    )
                }
            },
        )
    }

    private fun observation(
        frame: ScreenFrame,
        state: GameState,
        confidence: Float,
        diagnostics: String? = null,
    ) = GameObservation(
        state = state,
        stateConfidence = confidence,
        targets = emptyList(),
        capturedAtMillis = frame.capturedAtMillis,
        frameWidth = frame.width,
        frameHeight = frame.height,
        recognitionDiagnostics = diagnostics,
    )

    /** Convert a confirmed open grid cell into a normalized tap inside the minimap. */
    private fun minimapDestinationPoint(point: GridPoint) =
        com.nonamebelow.bot.platform.NormalizedPoint(
            x = MINIMAP_LEFT + ((point.x + 0.5f) / GRID_WIDTH) * (MINIMAP_RIGHT - MINIMAP_LEFT),
            y = MINIMAP_TOP + ((point.y + 0.5f) / GRID_HEIGHT) * (MINIMAP_BOTTOM - MINIMAP_TOP),
        )

    /** Convert a minimap path step into a safe directional point on the game field. */
    private fun gameFieldDirectionPoint(dx: Int, dy: Int) =
        com.nonamebelow.bot.platform.NormalizedPoint(
            x = (0.50f + dx.coerceIn(-1, 1) * FIELD_DIRECTION_OFFSET).coerceIn(0.25f, 0.75f),
            y = (0.43f + dy.coerceIn(-1, 1) * FIELD_DIRECTION_OFFSET).coerceIn(0.24f, 0.64f),
        )

    internal fun extractFeatures(frame: ScreenFrame): DungeonVisualFeatures {
        return DungeonVisualFeatures(
            floorBadgeTextLikeRatio = measure(frame, FLOOR_BADGE_ROI, ::isLightNeutral),
            minimapGoldRatio = measure(frame, MINIMAP_ROI, ::isWarmGold),
            hudGoldRatio = measure(frame, HUD_ROI, ::isWarmGold),
            fieldVariationRatio = measure(frame, FIELD_ROI, ::isVisiblyLit),
            homeEnterTextGoldRatio = measure(frame, HOME_ENTER_TEXT_ROI, ::isWarmGold),
            homeEnterIconGoldRatio = measure(frame, HOME_ENTER_ICON_ROI, ::isWarmGold),
        )
    }

    private fun measure(frame: ScreenFrame, roi: Roi, predicate: (Int, Int, Int) -> Boolean): Float {
        val left = (frame.width * roi.left).toInt().coerceIn(0, frame.width - 1)
        val top = (frame.height * roi.top).toInt().coerceIn(0, frame.height - 1)
        val right = (frame.width * roi.right).toInt().coerceIn(left + 1, frame.width)
        val bottom = (frame.height * roi.bottom).toInt().coerceIn(top + 1, frame.height)
        var matches = 0
        var samples = 0
        var y = top
        while (y < bottom) {
            var x = left
            while (x < right) {
                val offset = (y * frame.width + x) * ScreenFrame.BYTES_PER_PIXEL
                val red = frame.pixels[offset].toInt() and 0xFF
                val green = frame.pixels[offset + 1].toInt() and 0xFF
                val blue = frame.pixels[offset + 2].toInt() and 0xFF
                if (predicate(red, green, blue)) matches++
                samples++
                x += SAMPLE_STEP
            }
            y += SAMPLE_STEP
        }
        return if (samples == 0) 0f else matches.toFloat() / samples
    }

    private fun isLightNeutral(red: Int, green: Int, blue: Int): Boolean {
        val maximum = maxOf(red, green, blue)
        val minimum = minOf(red, green, blue)
        return maximum >= 135 && maximum - minimum <= 105
    }

    private fun isWarmGold(red: Int, green: Int, blue: Int): Boolean =
        red >= 105 && green >= 65 && blue <= 105 &&
            red > green * 1.10f && green > blue * 1.12f

    private fun isVisiblyLit(red: Int, green: Int, blue: Int): Boolean =
        maxOf(red, green, blue) >= 24

    private data class Roi(val left: Float, val top: Float, val right: Float, val bottom: Float)

    private companion object {
        const val SEMANTIC_ANALYSIS_INTERVAL_MILLIS = 400L
        const val SAMPLE_STEP = 4
        const val FLOOR_BADGE_TEXT_MIN = 0.004f
        const val MINIMAP_GOLD_MIN = 0.025f
        const val HUD_GOLD_MIN = 0.015f
        const val FIELD_VARIATION_MIN = 0.12f
        const val RECOGNIZED_CONFIDENCE = 0.91f
        const val ENTRY_CONFIDENCE = 0.93f
        const val OCR_ASSISTED_ENTRY_MENU_CONFIDENCE = 0.93f
        const val DEGRADED_ENTRY_MENU_CONFIDENCE = 0.93f
        const val MAX_ENTRY_OCR_EVIDENCE_AGE_MILLIS = 900L
        const val ENTRY_LOCKED_CONFIDENCE = 0.96f
        const val COMBAT_CONFIDENCE = 0.96f
        const val COMBAT_RESULT_CONFIDENCE = 0.96f
        const val REWARD_CONFIDENCE = 0.96f
        const val HOME_CONFIDENCE = 0.96f
        const val HOME_TARGET_CONFIDENCE = 0.96f
        const val HOME_ENTER_TEXT_MIN = 0.020f
        const val HOME_ENTER_ICON_MIN = 0.015f
        const val HOME_ENTER_X = 0.847f
        const val HOME_ENTER_Y = 0.319f
        const val UNKNOWN_CONFIDENCE = 0.0f
        const val REQUIRED_STABLE_PLAYER_FRAMES = 2
        const val MINIMUM_WALKABLE_CELLS = 12
        const val MAP_CONFIDENCE = 0.90f
        const val TARGET_CONFIDENCE = 0.90f
        const val MINIMAP_LEFT = 0.049f
        const val MINIMAP_TOP = 0.734f
        const val MINIMAP_RIGHT = 0.246f
        const val MINIMAP_BOTTOM = 0.830f
        const val GRID_WIDTH = 60
        const val GRID_HEIGHT = 65
        const val FIELD_DIRECTION_OFFSET = 0.18f
        const val MINIMAP_TRAVEL_MIN_STEPS = 4
        // The floor badge is a separate anchor from the room title; this only confirms
        // that the HUD badge is visually present and does not pretend to OCR its text.
        val FLOOR_BADGE_ROI = Roi(0.015f, 0.015f, 0.19f, 0.13f)
        val MINIMAP_ROI = Roi(0.00f, 0.70f, 0.28f, 0.91f)
        val HUD_ROI = Roi(0.00f, 0.88f, 1.00f, 0.999f)
        val FIELD_ROI = Roi(0.15f, 0.15f, 0.85f, 0.75f)
        // The text and circular door icon were measured on the supplied 691x1536 home screen.
        val HOME_ENTER_TEXT_ROI = Roi(0.22f, 0.24f, 0.75f, 0.30f)
        val HOME_ENTER_ICON_ROI = Roi(0.76f, 0.27f, 0.95f, 0.37f)
    }
}

internal data class DungeonVisualFeatures(
    val floorBadgeTextLikeRatio: Float,
    val minimapGoldRatio: Float,
    val hudGoldRatio: Float,
    val fieldVariationRatio: Float,
    val homeEnterTextGoldRatio: Float,
    val homeEnterIconGoldRatio: Float,
)
