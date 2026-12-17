package com.nonamebelow.bot.automation

import java.util.ArrayDeque

/** Deterministic four-way shortest path. UNKNOWN and low-confidence cells are impassable. */
object Pathfinder {
    private val neighborOffsets = arrayOf(
        GridPoint(1, 0),
        GridPoint(0, 1),
        GridPoint(-1, 0),
        GridPoint(0, -1),
    )

    fun findPath(
        grid: NavigationGrid,
        start: GridPoint,
        goal: GridPoint,
        minimumConfidence: Float,
    ): List<GridPoint>? {
        require(minimumConfidence.isFinite() && minimumConfidence in 0f..1f)
        if (!grid.isTraversable(start, minimumConfidence) ||
            !grid.isTraversable(goal, minimumConfidence)
        ) return null

        val total = grid.width * grid.height
        val previous = IntArray(total) { -1 }
        val startIndex = index(grid, start)
        val goalIndex = index(grid, goal)
        val queue = ArrayDeque<Int>()
        previous[startIndex] = startIndex
        queue.addLast(startIndex)

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (current == goalIndex) break
            val point = GridPoint(current % grid.width, current / grid.width)
            for (offset in neighborOffsets) {
                val next = GridPoint(point.x + offset.x, point.y + offset.y)
                if (!grid.isTraversable(next, minimumConfidence)) continue
                val nextIndex = index(grid, next)
                if (previous[nextIndex] != -1) continue
                previous[nextIndex] = current
                queue.addLast(nextIndex)
            }
        }

        if (previous[goalIndex] == -1) return null
        val reversed = ArrayList<GridPoint>()
        var cursor = goalIndex
        while (cursor != startIndex) {
            reversed.add(GridPoint(cursor % grid.width, cursor / grid.width))
            cursor = previous[cursor]
        }
        reversed.add(start)
        reversed.reverse()
        return reversed
    }

    private fun index(grid: NavigationGrid, point: GridPoint): Int = point.y * grid.width + point.x
}
