package com.nonamebelow.bot.automation

/** Conservative first policy: only actions with a recognized target are allowed. */
class GameAutomationPolicy(
    private val minimumStateConfidence: Float = 0.90f,
    private val minimumTargetConfidence: Float = 0.92f,
) {
    fun decide(observation: GameObservation): BotCommand {
        if (observation.state == GameState.UNKNOWN ||
            observation.stateConfidence < minimumStateConfidence
        ) {
            return BotCommand.Pause("Состояние игры не распознано с достаточной уверенностью")
        }

        return when (observation.state) {
            GameState.HOME -> tap(observation, GameTarget.ENTER_DUNGEON, GameState.DUNGEON_ENTRY)
            GameState.MINIMAP_CLOSED -> tap(observation, GameTarget.MINIMAP_TOGGLE, GameState.FLOOR_MAP)
            GameState.CHEST_REWARD -> tap(observation, GameTarget.REWARD_CONTINUE, GameState.FLOOR_MAP)
            GameState.FLOOR_EXIT -> tap(observation, GameTarget.FLOOR_EXIT, GameState.ROUTE_SELECTION)
            GameState.ROUTE_SELECTION -> tap(observation, GameTarget.CROSSED_SWORDS_ROUTE, GameState.FLOOR_MAP)
            GameState.RUN_RESULT -> {
                val again = observation.target(GameTarget.RUN_AGAIN, minimumTargetConfidence)
                if (again != null) {
                    BotCommand.Tap(again.kind, again.point, GameState.DUNGEON_ENTRY)
                } else {
                    tap(observation, GameTarget.RETURN_TO_SHELTER, GameState.HOME)
                }
            }
            GameState.DUNGEON_ENTRY,
            GameState.FLOOR_MAP,
            GameState.MOVING,
            GameState.COMBAT,
            GameState.COMBAT_RESULT,
            GameState.CHEST_APPROACH,
            GameState.RETREAT_CONFIRMATION,
            GameState.ERROR_RECOVERY -> BotCommand.Wait("Ожидание следующего подтверждённого состояния")
            GameState.UNKNOWN -> BotCommand.Pause("Неизвестное состояние")
        }
    }

    private fun tap(
        observation: GameObservation,
        target: GameTarget,
        expectedState: GameState,
    ): BotCommand {
        val detected = observation.target(target, minimumTargetConfidence)
            ?: return BotCommand.Pause("Не найден безопасный элемент управления: $target")
        return BotCommand.Tap(target, detected.point, expectedState)
    }
}
