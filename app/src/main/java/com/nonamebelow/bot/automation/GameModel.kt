package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.NormalizedPoint

/** Game states are deliberately explicit; UNKNOWN never authorizes an action. */
enum class GameState {
    HOME, DUNGEON_ENTRY_MENU, DUNGEON_ENTRY_LOCKED, DUNGEON_ENTRY, FLOOR_MAP, MINIMAP_CLOSED, MOVING, COMBAT, COMBAT_RESULT,
    CHEST_APPROACH, CHEST_REWARD, FLOOR_EXIT, ROUTE_SELECTION, RETREAT_CONFIRMATION,
    RUN_RESULT, ERROR_RECOVERY, UNKNOWN,
}

enum class GameTarget {
    ENTER_DUNGEON, DESCEND_DUNGEON, MINIMAP_TOGGLE, MINIMAP_DESTINATION, MAP_FRONTIER, DOOR_INTERACT, CHEST_INTERACT, REWARD_CONTINUE,
    FLOOR_EXIT, CROSSED_SWORDS_ROUTE, RUN_AGAIN, RETURN_TO_SHELTER,
}

data class DetectedTarget(
    val kind: GameTarget,
    val point: NormalizedPoint,
    val confidence: Float,
    /** Stable floor-graph identity; non-null only for a graph-confirmed semantic target. */
    val semanticNodeId: String? = null,
) {
    init { require(confidence.isFinite() && confidence in 0f..1f) }
}

enum class NavigationInputMode { MINIMAP_DESTINATION, GAME_FIELD_DIRECTION }

/** A reachable frontier may be targeted on the minimap; the game field is a conservative fallback. */
data class NavigationProposal(
    val start: GridPoint,
    val nextStep: GridPoint?,
    val goal: GridPoint,
    val reachable: Boolean,
    val mapConfidence: Float,
    val playerConfidence: Float,
    val targetConfidence: Float,
    val mapRevision: Long,
    val targetPoint: NormalizedPoint? = null,
    val routeLength: Int = 0,
    val minimapTargetPoint: NormalizedPoint? = null,
    /** Complete route snapshot from the same accepted minimap frame. */
    val routeCells: List<GridPoint> = emptyList(),
    val routeCellClasses: List<MinimapCellClass> = emptyList(),
    val routeCellConfidences: List<Float> = emptyList(),
    val minimapDestinationCell: GridPoint? = null,
    val frontierCell: GridPoint? = null,
    val corridorAnchorCell: GridPoint? = null,
    val corridorAnchorClass: MinimapCellClass? = null,
    val corridorAnchorConfidence: Float = 0f,
    val sourceFrameTimestampMillis: Long = -1L,
    /** Full cell classification from the same accepted frame; verifies a pending minimap destination. */
    val gridSnapshot: NavigationGrid? = null,
) {
    init {
        require(mapConfidence.isFinite() && mapConfidence in 0f..1f)
        require(playerConfidence.isFinite() && playerConfidence in 0f..1f)
        require(targetConfidence.isFinite() && targetConfidence in 0f..1f)
        require(mapRevision >= 0L)
        require(routeLength >= 0)
        require(sourceFrameTimestampMillis >= -1L)
        require(gridSnapshot == null || gridSnapshot.mapRevision == mapRevision)
        require(routeCellConfidences.all { it.isFinite() && it in 0f..1f })
        require(corridorAnchorConfidence.isFinite() && corridorAnchorConfidence in 0f..1f)
        val hasRouteEvidence = routeCells.isNotEmpty() || routeCellClasses.isNotEmpty() || routeCellConfidences.isNotEmpty()
        if (hasRouteEvidence) {
            require(routeCells.size == routeCellClasses.size && routeCells.size == routeCellConfidences.size)
        }
        require(!reachable || nextStep != null || start == goal)
    }
}

data class FloorCoverageEvidence(
    val objectives: List<FloorObjective>,
    val frontierScanComplete: Boolean,
    val stairsConfirmedReachable: Boolean,
)

data class GameObservation(
    val state: GameState,
    val stateConfidence: Float,
    val targets: List<DetectedTarget>,
    val capturedAtMillis: Long,
    val frameWidth: Int,
    val frameHeight: Int,
    val navigationProposal: NavigationProposal? = null,
    val floorHudReading: FloorHudReading? = null,
    val floorCoverageEvidence: FloorCoverageEvidence? = null,
    val recognitionDiagnostics: String? = null,
    val semanticObservations: List<SemanticCandidateObservation> = emptyList(),
    /** True only when semantic object detection actually ran on this captured frame. */
    val semanticAnalysisPerformed: Boolean = semanticObservations.isNotEmpty(),
) {
    init {
        require(stateConfidence.isFinite() && stateConfidence in 0f..1f)
        require(capturedAtMillis >= 0L)
        require(frameWidth > 0 && frameHeight > 0)
    }

    fun target(kind: GameTarget, minimumConfidence: Float): DetectedTarget? =
        targets.firstOrNull { it.kind == kind && it.confidence >= minimumConfidence }
}

sealed interface BotCommand {
    data class Tap(
        val target: GameTarget,
        val point: NormalizedPoint,
        val expectedState: GameState,
        val expectedPlayerCell: GridPoint? = null,
        val sourcePlayerCell: GridPoint? = null,
        val verifyIntermediateProgress: Boolean = false,
        /** Last known frontier used only to measure intermediate progress, never as successful arrival. */
        val progressAnchorPlayerCell: GridPoint? = null,
        /** Frontier cell used only to confirm exact UNKNOWN-terminal reveal; distinct from movement progress. */
        val frontierRevealPlayerCell: GridPoint? = null,
        val semanticNodeId: String? = null,
    ) : BotCommand

    data class Wait(val reason: String) : BotCommand
    data class Pause(val reason: String) : BotCommand
}
