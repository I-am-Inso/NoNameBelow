package com.nonamebelow.bot.automation

/** Outcome of comparing the latest player observation with the expected transition. */
enum class NavigationProgressDecision {
    WAITING,
    PROGRESSED,
    NO_PROGRESS,
    PAUSE,
}

/** A directed edge matters: failing A→B does not imply B→A is blocked. */
data class NavigationEdge(val from: GridPoint, val to: GridPoint)

/**
 * Tracks confirmed player cells and failed movement edges for one minimap revision.
 *
 * This class only records evidence. It does not issue input and must be consulted
 * before a caller proposes a movement action.
 */
class NavigationProgressTracker(
    private val maxConsecutiveNoProgressActions: Int = 3,
) {
    private var currentMapRevision: Long? = null
    private var pendingEdge: NavigationEdge? = null
    private val failedEdges = mutableSetOf<NavigationEdge>()
    private val visited = linkedSetOf<GridPoint>()
    private val deferredTerminals = linkedSetOf<GridPoint>()
    private var confirmedCell: GridPoint? = null
    private var noProgressActions = 0

    init {
        require(maxConsecutiveNoProgressActions > 0)
    }

    val lastConfirmedPlayerCell: GridPoint?
        get() = confirmedCell

    val visitedCells: Set<GridPoint>
        get() = visited.toSet()

    /** Immutable snapshot used by the live recognizer and route planner. */
    val failedDirectedEdges: Set<NavigationEdge>
        get() = failedEdges.toSet()

    /** UNKNOWN minimap terminals that timed out safely on this floor; not blocked edges. */
    val deferredMinimapDestinations: Set<GridPoint>
        get() = deferredTerminals.toSet()

    fun deferMinimapDestination(destination: GridPoint) {
        deferredTerminals.add(destination)
    }

    val consecutiveNoProgressActions: Int
        get() = noProgressActions

    /**
     * Records a new expected one-cell transition. The start must match the
     * latest confirmed player cell; failed directed edges cannot be retried.
     */
    fun expectTransition(from: GridPoint, to: GridPoint, mapRevision: Long): Boolean {
        require(mapRevision >= 0L)
        require(from != to)
        synchronizeRevision(mapRevision)
        if (confirmedCell != from || pendingEdge != null) return false
        val edge = NavigationEdge(from, to)
        if (edge in failedEdges) return false
        pendingEdge = edge
        return true
    }

    /**
     * Compares a fresh player location with the pending transition.
     * A missing player or unexpected displacement pauses immediately.
     */
    fun observe(playerCell: GridPoint?, mapRevision: Long): NavigationProgressDecision {
        require(mapRevision >= 0L)
        synchronizeRevision(mapRevision)

        if (playerCell == null) {
            confirmedCell = null
            pendingEdge = null
            return NavigationProgressDecision.PAUSE
        }

        val expected = pendingEdge
        if (expected == null) {
            confirmedCell = playerCell
            visited.add(playerCell)
            return NavigationProgressDecision.WAITING
        }

        pendingEdge = null
        return when (playerCell) {
            expected.to -> {
                confirmedCell = playerCell
                visited.add(playerCell)
                noProgressActions = 0
                NavigationProgressDecision.PROGRESSED
            }
            expected.from -> {
                confirmedCell = playerCell
                visited.add(playerCell)
                failedEdges.add(expected)
                noProgressActions++
                if (noProgressActions >= maxConsecutiveNoProgressActions) {
                    NavigationProgressDecision.PAUSE
                } else {
                    NavigationProgressDecision.NO_PROGRESS
                }
            }
            else -> {
                confirmedCell = null
                NavigationProgressDecision.PAUSE
            }
        }
    }

    /** Cancel an expected transition when input dispatch itself fails; this is not evidence of a blocked edge. */
    fun cancelExpectedTransition(from: GridPoint, to: GridPoint) {
        val edge = NavigationEdge(from, to)
        if (pendingEdge == edge) pendingEdge = null
    }

    /** A later, fresh observation may prove that a previously failed edge works. */
    fun markEdgeTraversable(from: GridPoint, to: GridPoint, mapRevision: Long) {
        require(mapRevision >= 0L)
        synchronizeRevision(mapRevision)
        val edge = NavigationEdge(from, to)
        failedEdges.remove(edge)
        if (pendingEdge == edge) pendingEdge = null
    }

    fun isEdgeBlocked(from: GridPoint, to: GridPoint, mapRevision: Long): Boolean {
        require(mapRevision >= 0L)
        synchronizeRevision(mapRevision)
        return NavigationEdge(from, to) in failedEdges
    }

    /**
     * A map revision is a visual-content version, not a floor identity. New reveals
     * must not erase failed-edge evidence or the no-progress guard. Reset explicitly
     * when a new floor/run is positively recognized.
     */
    fun resetForNewFloor() {
        currentMapRevision = null
        pendingEdge = null
        failedEdges.clear()
        visited.clear()
        deferredTerminals.clear()
        confirmedCell = null
        noProgressActions = 0
    }

    private fun synchronizeRevision(mapRevision: Long) {
        currentMapRevision = mapRevision
    }
}
