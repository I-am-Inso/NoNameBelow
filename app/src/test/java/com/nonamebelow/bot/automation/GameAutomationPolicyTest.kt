package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.NormalizedPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class GameAutomationPolicyTest {
    private val policy = GameAutomationPolicy()

    @Test fun unknownStateWaitsWithoutAuthorizingInput() {
        assertIs<BotCommand.Wait>(policy.decide(observation(GameState.UNKNOWN, 1f)))
    }

    @Test fun homeWithoutDetectedEnterButtonDoesNotTap() {
        assertIs<BotCommand.Pause>(policy.decide(observation(GameState.HOME, 0.99f)))
    }

    @Test fun homeWithHighConfidenceTargetEntersDungeon() {
        val result = policy.decide(
            observation(
                GameState.HOME, 0.99f,
                DetectedTarget(GameTarget.ENTER_DUNGEON, NormalizedPoint(0.847f, 0.319f), 0.99f),
            ),
        )
        val tap = assertIs<BotCommand.Tap>(result)
        assertEquals(GameTarget.ENTER_DUNGEON, tap.target)
        assertEquals(GameState.DUNGEON_ENTRY_MENU, tap.expectedState)
    }

    @Test fun lowConfidenceTargetNeverProducesTap() {
        val result = policy.decide(
            observation(
                GameState.HOME, 0.99f,
                DetectedTarget(GameTarget.ENTER_DUNGEON, NormalizedPoint(0.847f, 0.319f), 0.50f),
            ),
        )
        assertIs<BotCommand.Pause>(result)
    }

    @Test
    fun chestLootButtonUsesItsDedicatedDetectorConfidenceFloor() {
        val point = NormalizedPoint(0.5f, 0.758f)
        val result = policy.decide(observation(GameState.CHEST_REWARD, 0.96f,
            DetectedTarget(GameTarget.REWARD_CONTINUE, point, 0.8142806f)))
        val tap = assertIs<BotCommand.Tap>(result)
        assertEquals(GameTarget.REWARD_CONTINUE, tap.target)
        assertEquals(point, tap.point)
        assertEquals(GameState.FLOOR_MAP, tap.expectedState)
    }

    @Test
    fun chestLootButtonBelowDetectorConfidenceFloorFailsClosed() {
        val result = policy.decide(observation(GameState.CHEST_REWARD, 0.96f,
            DetectedTarget(GameTarget.REWARD_CONTINUE, NormalizedPoint(0.5f, 0.758f), 0.799f)))
        assertIs<BotCommand.Pause>(result)
    }

    @Test
    fun automaticCombatRewardsNeverTriggerChestLootInput() {
        val rewardLikeTarget = DetectedTarget(GameTarget.REWARD_CONTINUE, NormalizedPoint(0.5f, 0.758f), 0.99f)
        for (state in listOf(GameState.COMBAT, GameState.COMBAT_RESULT)) {
            assertIs<BotCommand.Wait>(policy.decide(observation(state, 0.96f, rewardLikeTarget)))
        }
    }

    @Test
    fun confirmedDoorInteractionTakesPriorityOverAnotherFrontierMove() {
        val doorPoint = NormalizedPoint(0.43f, 0.38f)
        val proposal = NavigationProposal(
            start = GridPoint(4, 5),
            nextStep = GridPoint(5, 5),
            goal = GridPoint(7, 5),
            reachable = true,
            mapConfidence = 0.90f,
            playerConfidence = 0.83f,
            targetConfidence = 0.90f,
            mapRevision = 42L,
            targetPoint = NormalizedPoint(0.68f, 0.43f),
        )
        val result = policy.decide(
            observation(
                GameState.FLOOR_MAP,
                0.95f,
                DetectedTarget(GameTarget.DOOR_INTERACT, doorPoint, 0.85f, semanticNodeId = "door:confirmed"),
            ).copy(navigationProposal = proposal),
        )

        val tap = assertIs<BotCommand.Tap>(result)
        assertEquals(GameTarget.DOOR_INTERACT, tap.target)
        assertEquals(doorPoint, tap.point)
        assertEquals(GameState.FLOOR_MAP, tap.expectedState)
        assertEquals(null, tap.expectedPlayerCell)
    }

    @Test fun confirmedFrontierUsesGameFieldDirectionAndVerifiesOneCellStep() {
        val start = GridPoint(4, 5)
        val goal = GridPoint(7, 5)
        val proposal = NavigationProposal(
            start = start,
            nextStep = GridPoint(5, 5),
            goal = goal,
            reachable = true,
            mapConfidence = 0.90f,
            playerConfidence = 0.83f,
            targetConfidence = 0.90f,
            mapRevision = 42L,
            targetPoint = NormalizedPoint(0.68f, 0.43f),
        )
        val tap = assertIs<BotCommand.Tap>(
            policy.decide(observation(GameState.FLOOR_MAP, 0.91f).copy(navigationProposal = proposal)),
        )
        assertEquals(GameTarget.MAP_FRONTIER, tap.target)
        assertEquals(proposal.targetPoint, tap.point)
        assertEquals(GridPoint(5, 5), tap.expectedPlayerCell)
        assertEquals(start, tap.sourcePlayerCell)
    }

    @Test fun longKnownRouteUsesMinimapDestinationAndVerifiesFinalCell() {
        val start = GridPoint(2, 3)
        val goal = GridPoint(12, 3)
        val minimapPoint = NormalizedPoint(0.18f, 0.79f)
        val proposal = NavigationProposal(
            start = start,
            nextStep = GridPoint(3, 3),
            goal = goal,
            reachable = true,
            mapConfidence = 0.95f,
            playerConfidence = 0.90f,
            targetConfidence = 0.92f,
            mapRevision = 7L,
            targetPoint = NormalizedPoint(0.68f, 0.43f),
            routeLength = 10,
            minimapTargetPoint = minimapPoint,
            routeCells = (2..12).map { GridPoint(it, 3) },
            routeCellClasses = List(11) { MinimapCellClass.WALKABLE },
            routeCellConfidences = List(11) { 0.90f },
            minimapDestinationCell = goal,
            sourceFrameTimestampMillis = 100L,
        )

        val tap = assertIs<BotCommand.Tap>(
            policy.decide(observation(GameState.FLOOR_MAP, 0.95f).copy(navigationProposal = proposal)),
        )
        assertEquals(GameTarget.MINIMAP_DESTINATION, tap.target)
        assertEquals(minimapPoint, tap.point)
        assertEquals(goal, tap.expectedPlayerCell)
        assertEquals(start, tap.sourcePlayerCell)
    }

    @Test fun minimapTapIsRejectedWhenAnyRouteCellIsUnknownOrFrameIsStale() {
        val valid = NavigationProposal(
            start = GridPoint(2, 3), nextStep = GridPoint(3, 3), goal = GridPoint(6, 3), reachable = true,
            mapConfidence = 0.95f, playerConfidence = 0.90f, targetConfidence = 0.92f, mapRevision = 7L,
            targetPoint = NormalizedPoint(0.68f, 0.43f), routeLength = 4,
            minimapTargetPoint = NormalizedPoint(0.18f, 0.79f),
            routeCells = (2..6).map { GridPoint(it, 3) },
            routeCellClasses = List(5) { MinimapCellClass.WALKABLE },
            routeCellConfidences = List(5) { 0.90f },
            minimapDestinationCell = GridPoint(6, 3), sourceFrameTimestampMillis = 100L,
        )
        val unknownRoute = valid.copy(routeCellClasses = listOf(
            MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN,
            MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE,
        ))
        assertIs<BotCommand.Pause>(policy.decide(observation(GameState.FLOOR_MAP, 0.95f).copy(navigationProposal = unknownRoute)))
        assertIs<BotCommand.Pause>(policy.decide(observation(GameState.FLOOR_MAP, 0.95f).copy(navigationProposal = valid.copy(sourceFrameTimestampMillis = 99L))))
        assertIs<BotCommand.Pause>(policy.decide(observation(GameState.FLOOR_MAP, 0.95f).copy(navigationProposal = valid.copy(minimapTargetPoint = NormalizedPoint(0.50f, 0.50f)))))
    }

    @Test
    fun shortStraightFrontierUsesMinimapUnknownTerminalInsteadOfGameField() {
        val start = GridPoint(2, 3)
        val frontier = GridPoint(3, 3)
        val destination = GridPoint(4, 3)
        val proposal = NavigationProposal(
            start = start, nextStep = frontier, goal = destination, reachable = true,
            mapConfidence = 0.95f, playerConfidence = 0.90f, targetConfidence = 0.92f, mapRevision = 7L,
            targetPoint = NormalizedPoint(0.68f, 0.43f), routeLength = 2,
            minimapTargetPoint = NormalizedPoint(0.20f, 0.79f),
            routeCells = listOf(start, frontier, destination),
            routeCellClasses = listOf(MinimapCellClass.WALKABLE, MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
            routeCellConfidences = listOf(0.90f, 0.90f, 0f),
            minimapDestinationCell = destination, frontierCell = frontier,
            corridorAnchorCell = start, corridorAnchorClass = MinimapCellClass.WALKABLE,
            corridorAnchorConfidence = 0.90f, sourceFrameTimestampMillis = 100L,
        )
        val withDoor = observation(
            GameState.FLOOR_MAP, 0.95f,
            DetectedTarget(GameTarget.DOOR_INTERACT, NormalizedPoint(0.42f, 0.38f), 0.99f, semanticNodeId = "door:ordinary"),
        ).copy(navigationProposal = proposal)
        val tap = assertIs<BotCommand.Tap>(policy.decide(withDoor))
        assertEquals(GameTarget.MINIMAP_DESTINATION, tap.target)
        assertEquals(destination, tap.expectedPlayerCell)
        assertEquals(frontier, tap.progressAnchorPlayerCell)
    }

    @Test
    fun playerAlreadyAtFrontierRequiresOppositeWalkableAnchorAndNoAlternateArrival() {
        val start = GridPoint(2, 3)
        val anchor = GridPoint(1, 3)
        val destination = GridPoint(3, 3)
        val proposal = NavigationProposal(
            start = start, nextStep = destination, goal = destination, reachable = true,
            mapConfidence = 0.95f, playerConfidence = 0.90f, targetConfidence = 0.92f, mapRevision = 7L,
            targetPoint = NormalizedPoint(0.68f, 0.43f), routeLength = 1,
            minimapTargetPoint = NormalizedPoint(0.20f, 0.79f),
            routeCells = listOf(start, destination),
            routeCellClasses = listOf(MinimapCellClass.WALKABLE, MinimapCellClass.UNKNOWN),
            routeCellConfidences = listOf(0.90f, 0f),
            minimapDestinationCell = destination, frontierCell = start,
            corridorAnchorCell = anchor, corridorAnchorClass = MinimapCellClass.WALKABLE,
            corridorAnchorConfidence = 0.90f, sourceFrameTimestampMillis = 100L,
        )
        val tap = assertIs<BotCommand.Tap>(policy.decide(
            observation(GameState.FLOOR_MAP, 0.95f).copy(navigationProposal = proposal),
        ))
        assertEquals(GameTarget.MINIMAP_DESTINATION, tap.target)
        assertEquals(destination, tap.expectedPlayerCell)
        assertEquals(null, tap.progressAnchorPlayerCell, "the current player cell must not count as arrival")
        assertEquals(start, tap.frontierRevealPlayerCell, "the current frontier may confirm exact terminal reveal without counting as movement progress")
    }

    @Test fun shortRouteKeepsGameFieldExplorationInputEvenWhenMinimapPointExists() {
        val start = GridPoint(2, 3)
        val fieldPoint = NormalizedPoint(0.68f, 0.43f)
        val proposal = NavigationProposal(
            start = start,
            nextStep = GridPoint(3, 3),
            goal = GridPoint(4, 3),
            reachable = true,
            mapConfidence = 0.95f,
            playerConfidence = 0.90f,
            targetConfidence = 0.92f,
            mapRevision = 7L,
            targetPoint = fieldPoint,
            routeLength = 2,
            minimapTargetPoint = null,
        )

        val tap = assertIs<BotCommand.Tap>(
            policy.decide(observation(GameState.FLOOR_MAP, 0.95f).copy(navigationProposal = proposal)),
        )
        assertEquals(GameTarget.MAP_FRONTIER, tap.target)
        assertEquals(fieldPoint, tap.point)
        assertEquals(GridPoint(3, 3), tap.expectedPlayerCell)
    }

    @Test fun longRouteWithoutConfirmedMinimapPointFallsBackToGameFieldStep() {
        val fieldPoint = NormalizedPoint(0.68f, 0.43f)
        val proposal = NavigationProposal(
            start = GridPoint(2, 3),
            nextStep = GridPoint(3, 3),
            goal = GridPoint(12, 3),
            reachable = true,
            mapConfidence = 0.95f,
            playerConfidence = 0.90f,
            targetConfidence = 0.92f,
            mapRevision = 7L,
            targetPoint = fieldPoint,
            routeLength = 10,
            minimapTargetPoint = null,
        )

        val tap = assertIs<BotCommand.Tap>(
            policy.decide(observation(GameState.FLOOR_MAP, 0.95f).copy(navigationProposal = proposal)),
        )
        assertEquals(GameTarget.MAP_FRONTIER, tap.target)
        assertEquals(fieldPoint, tap.point)
        assertEquals(GridPoint(3, 3), tap.expectedPlayerCell)
    }

    @Test fun navigationWithoutStablePlayerOrTargetPointDoesNotTap() {
        val proposal = NavigationProposal(
            start = GridPoint(4, 5),
            nextStep = GridPoint(5, 5),
            goal = GridPoint(7, 5),
            reachable = true,
            mapConfidence = 0.90f,
            playerConfidence = 0.90f,
            targetConfidence = 0.90f,
            mapRevision = 42L,
            targetPoint = null,
        )
        assertIs<BotCommand.Pause>(
            policy.decide(observation(GameState.FLOOR_MAP, 0.91f).copy(navigationProposal = proposal)),
        )
    }

    @Test
    fun entryAndCombatStatesWaitEvenWhenNavigationProposalExists() {
        val proposal = NavigationProposal(
            start = GridPoint(1, 1),
            nextStep = GridPoint(2, 1),
            goal = GridPoint(4, 1),
            reachable = true,
            mapConfidence = 0.95f,
            playerConfidence = 0.95f,
            targetConfidence = 0.95f,
            mapRevision = 1L,
            targetPoint = NormalizedPoint(0.7f, 0.4f),
        )
        for (state in listOf(GameState.DUNGEON_ENTRY, GameState.COMBAT, GameState.COMBAT_RESULT)) {
            val command = policy.decide(
                observation(state, 0.99f).copy(navigationProposal = proposal),
            )
            assertIs<BotCommand.Wait>(command, "$state must never authorize movement")
        }
    }

    private fun observation(state: GameState, confidence: Float, vararg targets: DetectedTarget) =
        GameObservation(state, confidence, targets.toList(), 100L, 1220, 2712)

    @Test
    fun dungeonEntryMenuTapsOnlyTheDetectedDescendButton() {
        val point = NormalizedPoint(0.5f, 0.915f)
        val result = policy.decide(
            observation(
                GameState.DUNGEON_ENTRY_MENU,
                0.99f,
                DetectedTarget(GameTarget.DESCEND_DUNGEON, point, 0.97f),
            ),
        )
        val tap = assertIs<BotCommand.Tap>(result)
        assertEquals(GameTarget.DESCEND_DUNGEON, tap.target)
        assertEquals(point, tap.point)
        assertEquals(GameState.FLOOR_MAP, tap.expectedState)
    }

}
