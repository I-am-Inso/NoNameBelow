package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.NormalizedPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class GameAutomationPolicyTest {
    private val policy = GameAutomationPolicy()

    @Test
    fun unknownStateAlwaysPauses() {
        val result = policy.decide(observation(GameState.UNKNOWN, 1f))
        assertIs<BotCommand.Pause>(result)
    }

    @Test
    fun homeWithoutDetectedEnterButtonDoesNotTap() {
        val result = policy.decide(observation(GameState.HOME, 0.99f))
        assertIs<BotCommand.Pause>(result)
    }

    @Test
    fun homeWithHighConfidenceTargetProducesOneBoundedCommand() {
        val result = policy.decide(
            observation(
                GameState.HOME,
                0.99f,
                DetectedTarget(GameTarget.ENTER_DUNGEON, NormalizedPoint(0.847f, 0.319f), 0.99f),
            ),
        )
        assertEquals(GameState.DUNGEON_ENTRY, (result as BotCommand.Tap).expectedState)
    }

    @Test
    fun lowConfidenceTargetNeverProducesTap() {
        val result = policy.decide(
            observation(
                GameState.HOME,
                0.99f,
                DetectedTarget(GameTarget.ENTER_DUNGEON, NormalizedPoint(0.847f, 0.319f), 0.50f),
            ),
        )
        assertIs<BotCommand.Pause>(result)
    }

    private fun observation(
        state: GameState,
        confidence: Float,
        vararg targets: DetectedTarget,
    ) = GameObservation(state, confidence, targets.toList(), 100L, 1220, 2712)
}
