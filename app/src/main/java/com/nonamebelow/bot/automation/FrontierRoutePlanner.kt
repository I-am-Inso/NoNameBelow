package com.nonamebelow.bot.automation

import java.util.ArrayDeque

/**
 * Chooses the nearest confirmed walkable cell on the explored/unknown boundary.
 * Unknown cells are frontier markers only; they are never included in a route.
 */
data class NavigationRouteProposal(
    val goal: GridPoint,
    val path: List<GridPoint>,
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
                val path = buildPath(previous, current)
                if (best == null || path.size < best.path.size ||
                    (path.size == best.path.size && comparePoints(current, best.goal) < 0)
                ) {
                    best = NavigationRouteProposal(current, path)
                }
                // BFS order guarantees no later goal can have a shorter path.
                if (best.path.size == 2) break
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
