package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.NormalizedPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class GameAutomationPolicyTest {
    private val policy = GameAutomationPolicy()

    @Test fun unknownStateAlwaysPauses() {
        assertIs<BotCommand.Pause>(policy.decide(observation(GameState.UNKNOWN, 1f)))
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
        assertEquals(GameState.FLOOR_MAP, tap.expectedState)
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
            targetPoint = NormalizedPoint(0.12f, 0.78f),
        )
        val tap = assertIs<BotCommand.Tap>(
            policy.decide(observation(GameState.FLOOR_MAP, 0.91f).copy(navigationProposal = proposal)),
        )
        assertEquals(GameTarget.MAP_FRONTIER, tap.target)
        assertEquals(proposal.targetPoint, tap.point)
        assertEquals(GridPoint(5, 5), tap.expectedPlayerCell)
        assertEquals(start, tap.sourcePlayerCell)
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

    private fun observation(state: GameState, confidence: Float, vararg targets: DetectedTarget) =
        GameObservation(state, confidence, targets.toList(), 100L, 1220, 2712)
}
