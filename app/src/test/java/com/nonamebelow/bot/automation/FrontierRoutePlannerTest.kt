package com.nonamebelow.bot.automation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FrontierRoutePlannerTest {
    private fun grid(rows: List<List<MinimapCellClass>>): NavigationGrid {
        val width = rows.first().size
        return NavigationGrid(
            width = width,
            height = rows.size,
            classes = rows.flatten().toTypedArray(),
            confidences = FloatArray(width * rows.size) { 1f },
            mapRevision = 1L,
        )
    }

    @Test
    fun extendsShortestTwoCellConfirmedCorridorToOneUnknownTerminal() {
        val grid = grid(listOf(
            listOf(MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
            listOf(MinimapCellClass.BLOCKED, MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
            listOf(MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
        ))
        val proposal = FrontierRoutePlanner.propose(
            grid = grid,
            start = GridPoint(0, 0),
            visited = setOf(GridPoint(0, 0)),
        )

        assertEquals(GridPoint(2, 0), proposal?.goal)
        assertEquals(listOf(GridPoint(0, 0), GridPoint(1, 0), GridPoint(2, 0)), proposal?.path)
        assertEquals(GridPoint(1, 0), proposal?.frontierCell)
        assertEquals(GridPoint(2, 0), proposal?.minimapDestination)
        assertEquals(GridPoint(1, 0), proposal?.nextStep)
    }

    @Test
    fun avoidsKnownFailedDirectedEdgeAndFindsDetour() {
        val grid = grid(listOf(
            listOf(MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
            listOf(MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
        ))
        val proposal = FrontierRoutePlanner.propose(
            grid = grid,
            start = GridPoint(0, 0),
            visited = setOf(GridPoint(0, 0)),
            blockedEdges = setOf(NavigationEdge(GridPoint(0, 0), GridPoint(1, 0))),
        )

        assertEquals(
            listOf(GridPoint(0, 0), GridPoint(0, 1), GridPoint(1, 1), GridPoint(2, 1)),
            proposal?.path,
        )
        assertEquals(GridPoint(1, 1), proposal?.frontierCell)
        assertEquals(GridPoint(2, 1), proposal?.minimapDestination)
    }


    @Test
    fun extendsStraightConfirmedCorridorOneUnknownCellOnTheMinimap() {
        val grid = grid(listOf(
            listOf(MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED),
            listOf(MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN, MinimapCellClass.BLOCKED),
            listOf(MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED),
        ))
        val proposal = FrontierRoutePlanner.propose(
            grid = grid,
            start = GridPoint(0, 1),
            visited = setOf(GridPoint(0, 1)),
        )

        assertEquals(GridPoint(3, 1), proposal?.goal)
        assertEquals(
            listOf(GridPoint(0, 1), GridPoint(1, 1), GridPoint(2, 1), GridPoint(3, 1)),
            proposal?.path,
        )
    }

    @Test
    fun doesNotChooseSideOrDiagonalUnknownCellsAsCorridorContinuation() {
        val grid = grid(listOf(
            listOf(MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.UNKNOWN, MinimapCellClass.BLOCKED),
            listOf(MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.BLOCKED),
            listOf(MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED),
        ))
        val proposal = FrontierRoutePlanner.propose(grid, GridPoint(0, 1), setOf(GridPoint(0, 1)))
        assertEquals(GridPoint(2, 1), proposal?.goal)
        assertNull(proposal?.minimapDestination)
    }

    @Test
    fun continuesFromCurrentFrontierOnlyWhenExactlyOneStraightUnknownCellHasKnownAnchor() {
        val grid = grid(listOf(
            listOf(MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
        ))
        val proposal = FrontierRoutePlanner.propose(
            grid = grid,
            start = GridPoint(1, 0),
            visited = setOf(GridPoint(1, 0)),
        )
        assertEquals(GridPoint(2, 0), proposal?.goal)
        assertEquals(listOf(GridPoint(1, 0), GridPoint(2, 0)), proposal?.path)
        assertEquals(GridPoint(1, 0), proposal?.frontierCell)
        assertEquals(GridPoint(0, 0), proposal?.corridorAnchorCell)
    }

    @Test
    fun rejectsCurrentFrontierWhenTwoOppositeUnknownContinuationsAreAmbiguous() {
        val grid = grid(listOf(
            listOf(MinimapCellClass.UNKNOWN, MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
        ))
        val proposal = FrontierRoutePlanner.propose(
            grid = grid,
            start = GridPoint(1, 0),
            visited = setOf(GridPoint(1, 0)),
        )
        assertEquals(null, proposal?.minimapDestination)
    }

    @Test
    fun returnsNullWhenThereIsNoConfirmedWalkableFrontier() {
        val grid = grid(listOf(
            listOf(MinimapCellClass.WALKABLE, MinimapCellClass.BLOCKED),
            listOf(MinimapCellClass.BLOCKED, MinimapCellClass.UNKNOWN),
        ))
        assertNull(
            FrontierRoutePlanner.propose(
                grid = grid,
                start = GridPoint(0, 0),
                visited = setOf(GridPoint(0, 0)),
            ),
        )
    }

    @Test
    fun rejectsUnknownStartingCell() {
        val grid = grid(listOf(
            listOf(MinimapCellClass.UNKNOWN, MinimapCellClass.WALKABLE),
        ))
        assertNull(
            FrontierRoutePlanner.propose(grid, GridPoint(0, 0), emptySet()),
        )
    }

    @Test
    fun skipsDeferredUnknownTerminalAndChoosesAnotherStraightCorridor() {
        val grid = grid(listOf(
            listOf(MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED),
            listOf(MinimapCellClass.BLOCKED, MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
            listOf(MinimapCellClass.BLOCKED, MinimapCellClass.WALKABLE, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED),
            listOf(MinimapCellClass.BLOCKED, MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
            listOf(MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED, MinimapCellClass.BLOCKED),
        ))
        val deferred = GridPoint(4, 1)
        val alternative = GridPoint(4, 3)

        val proposal = FrontierRoutePlanner.propose(
            grid = grid,
            start = GridPoint(1, 1),
            visited = setOf(GridPoint(1, 1)),
            deferredMinimapDestinations = setOf(deferred),
        )

        assertEquals(alternative, proposal?.minimapDestination)
        assertEquals(GridPoint(3, 3), proposal?.frontierCell)
        assertEquals(MinimapCellClass.UNKNOWN, grid.classAt(deferred))
        assertEquals(MinimapCellClass.UNKNOWN, grid.classAt(alternative))
    }

    @Test
    fun doesNotReproposeDeferredUnknownTerminalWhenPlayerIsAlreadyAtFrontier() {
        val grid = grid(listOf(
            listOf(MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
        ))

        val proposal = FrontierRoutePlanner.propose(
            grid = grid,
            start = GridPoint(1, 0),
            visited = setOf(GridPoint(1, 0)),
            deferredMinimapDestinations = setOf(GridPoint(2, 0)),
        )

        assertNull(proposal)
        assertEquals(MinimapCellClass.UNKNOWN, grid.classAt(GridPoint(2, 0)))
    }
}
