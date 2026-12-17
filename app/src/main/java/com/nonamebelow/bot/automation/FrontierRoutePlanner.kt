package com.nonamebelow.bot.automation

import java.util.ArrayDeque

/**
 * Chooses the nearest confirmed walkable cell on the explored/unknown boundary.
 * Unknown cells are frontier markers only; they are never included in a route.
 */
data class NavigationRouteProposal(
    val goal: GridPoint,
    val path: List<GridPoint>,
    val frontierCell: GridPoint = goal,
    val minimapDestination: GridPoint? = null,
) {
    val nextStep: GridPoint? get() = path.getOrNull(1)
}

object FrontierRoutePlanner {
    private val offsets = arrayOf(
        GridPoint(1, 0), GridPoint(0, 1), GridPoint(-1, 0), GridPoint(0, -1),
    )

    fun propose(
        grid: NavigationGrid,
        start: GridPoint,
        visited: Set<GridPoint>,
        blockedEdges: Set<NavigationEdge> = emptySet(),
        minimumConfidence: Float = 0.85f,
    ): NavigationRouteProposal? {
        require(minimumConfidence.isFinite() && minimumConfidence in 0f..1f)
        if (!grid.isTraversable(start, minimumConfidence)) return null

        val queue = ArrayDeque<GridPoint>()
        val previous = mutableMapOf<GridPoint, GridPoint?>()
        queue.add(start)
        previous[start] = null
        var best: NavigationRouteProposal? = null

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (current != start && current !in visited && isFrontier(grid, current, minimumConfidence)) {
                val knownPath = buildPath(previous, current)
                val destination = straightUnknownContinuation(grid, knownPath)
                val path = if (destination == null) knownPath else knownPath + destination
                val candidate = NavigationRouteProposal(destination ?: current, path, current, destination)
                val candidateHasTarget = candidate.minimapDestination != null
                val bestHasTarget = best?.minimapDestination != null
                if (best == null || (candidateHasTarget && !bestHasTarget) ||
                    (candidateHasTarget == bestHasTarget &&
                        (path.size < best.path.size ||
                            (path.size == best.path.size && comparePoints(candidate.goal, best.goal) < 0)))
                ) best = candidate
            }

            for (offset in offsets) {
                val next = GridPoint(current.x + offset.x, current.y + offset.y)
                if (!grid.isTraversable(next, minimumConfidence)) continue
                if (NavigationEdge(current, next) in blockedEdges) continue
                if (next in previous) continue
                previous[next] = current
                queue.addLast(next)
            }
        }
        return best
    }

    /** A single UNKNOWN terminal is allowed only as a straight continuation of a confirmed corridor. */
    private fun straightUnknownContinuation(grid: NavigationGrid, path: List<GridPoint>): GridPoint? {
        if (path.size < 3) return null
        val previous = path[path.lastIndex - 1]
        val frontier = path.last()
        val dx = frontier.x - previous.x
        val dy = frontier.y - previous.y
        if (kotlin.math.abs(dx) + kotlin.math.abs(dy) != 1) return null
        val destination = GridPoint(frontier.x + dx, frontier.y + dy)
        return destination.takeIf { grid.classAt(it) == MinimapCellClass.UNKNOWN }
    }

    private fun isFrontier(grid: NavigationGrid, point: GridPoint, minimumConfidence: Float): Boolean =
        offsets.any { offset ->
            val neighbor = GridPoint(point.x + offset.x, point.y + offset.y)
            grid.classAt(neighbor) == MinimapCellClass.UNKNOWN ||
                (grid.classAt(neighbor) == MinimapCellClass.WALKABLE &&
                    (grid.confidenceAt(neighbor) ?: 0f) < minimumConfidence)
        }

    private fun buildPath(previous: Map<GridPoint, GridPoint?>, goal: GridPoint): List<GridPoint> {
        val reversed = mutableListOf<GridPoint>()
        var cursor: GridPoint? = goal
        while (cursor != null) {
            reversed += cursor
            cursor = previous[cursor]
        }
        return reversed.asReversed()
    }

    private fun comparePoints(a: GridPoint, b: GridPoint): Int =
        if (a.y != b.y) a.y.compareTo(b.y) else a.x.compareTo(b.x)
}
