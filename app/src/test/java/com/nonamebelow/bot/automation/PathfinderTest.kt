package com.nonamebelow.bot.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class PathfinderTest {
    @Test fun findsDirectShortestRoute() {
        val grid = grid(4, 3) { _, _ -> MinimapCellClass.WALKABLE }
        val path = Pathfinder.findPath(grid, GridPoint(0, 1), GridPoint(3, 1), 0.8f)
        assertEquals(listOf(GridPoint(0, 1), GridPoint(1, 1), GridPoint(2, 1), GridPoint(3, 1)), path)
    }

    @Test fun detoursAroundBlockedCells() {
        val grid = grid(3, 3) { x, y ->
            if (x == 1 && y == 1) MinimapCellClass.BLOCKED else MinimapCellClass.WALKABLE
        }
        val path = Pathfinder.findPath(grid, GridPoint(0, 1), GridPoint(2, 1), 0.8f)
        assertNotNull(path)
        assertEquals(5, path!!.size)
        assertEquals(GridPoint(0, 1), path.first())
        assertEquals(GridPoint(2, 1), path.last())
        assertEquals(false, path.contains(GridPoint(1, 1)))
    }

    @Test fun unknownCellsAreNotTraversable() {
        val grid = grid(3, 1) { x, _ ->
            if (x == 1) MinimapCellClass.UNKNOWN else MinimapCellClass.WALKABLE
        }
        assertNull(Pathfinder.findPath(grid, GridPoint(0, 0), GridPoint(2, 0), 0.8f))
    }

    @Test fun disconnectedGoalReturnsNull() {
        val grid = grid(3, 3) { x, y ->
            if (x == 1) MinimapCellClass.BLOCKED else MinimapCellClass.WALKABLE
        }
        assertNull(Pathfinder.findPath(grid, GridPoint(0, 1), GridPoint(2, 1), 0.8f))
    }

    @Test fun rejectsOutOfBoundsAndLowConfidenceEndpoints() {
        val grid = grid(2, 2) { _, _ -> MinimapCellClass.WALKABLE }
        assertNull(Pathfinder.findPath(grid, GridPoint(-1, 0), GridPoint(1, 1), 0.8f))
        val uncertain = grid(2, 2, confidence = 0.4f) { _, _ -> MinimapCellClass.WALKABLE }
        assertNull(Pathfinder.findPath(uncertain, GridPoint(0, 0), GridPoint(1, 1), 0.8f))
    }

    private fun grid(
        width: Int,
        height: Int,
        confidence: Float = 0.95f,
        classify: (Int, Int) -> MinimapCellClass,
    ): NavigationGrid {
        val classes = Array(width * height) { index -> classify(index % width, index / width) }
        return NavigationGrid(width, height, classes, FloatArray(width * height) { confidence }, mapRevision = 1L)
    }
}
