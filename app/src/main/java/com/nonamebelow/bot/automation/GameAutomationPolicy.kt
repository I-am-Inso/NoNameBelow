package com.nonamebelow.bot.automation

/** Conservative policy: only recognized controls or a confirmed minimap frontier may be tapped. */
class GameAutomationPolicy(
    private val minimumStateConfidence: Float = 0.90f,
    private val minimumTargetConfidence: Float = 0.92f,
) {
    private companion object {
        const val MINIMAP_TRAVEL_MIN_STEPS = 4
        // Door templates already require a confirmed detector score and two independent graph frames.
        const val MINIMUM_CONFIRMED_DOOR_CONFIDENCE = 0.81f
        // The chest modal requires two independent template anchors, each >= 0.80.
        // This calibrated correlation score is separate from the generic 0.92 target floor.
        const val MINIMUM_CHEST_LOOT_CONTINUE_CONFIDENCE = 0.80f
    }
    fun decide(observation: GameObservation): BotCommand {
        if (observation.state == GameState.UNKNOWN) {
            return BotCommand.Wait("Экран переходный или не распознан; ожидаю следующий кадр без касаний")
        }
        if (observation.stateConfidence < minimumStateConfidence) {
            return BotCommand.Pause("Состояние игры распознано с недостаточной уверенностью")
        }

        return when (observation.state) {
            // The supplied home-screen screenshot and previously confirmed tap both identify this target.
            GameState.HOME -> tap(observation, GameTarget.ENTER_DUNGEON, GameState.DUNGEON_ENTRY_MENU)
            GameState.DUNGEON_ENTRY_MENU -> tap(observation, GameTarget.DESCEND_DUNGEON, GameState.FLOOR_MAP)
            GameState.DUNGEON_ENTRY_LOCKED -> BotCommand.Wait("Подземелье закрыто; ожидаю доступного входа")
            GameState.MINIMAP_CLOSED -> tap(observation, GameTarget.MINIMAP_TOGGLE, GameState.FLOOR_MAP)
            // Only the confirmed chest-loot modal uses this action; ordinary combat rewards are automatic.
            GameState.CHEST_REWARD -> tap(observation, GameTarget.REWARD_CONTINUE, GameState.FLOOR_MAP, MINIMUM_CHEST_LOOT_CONTINUE_CONFIDENCE)
            GameState.FLOOR_EXIT -> tap(observation, GameTarget.FLOOR_EXIT, GameState.ROUTE_SELECTION)
            GameState.ROUTE_SELECTION -> tap(observation, GameTarget.CROSSED_SWORDS_ROUTE, GameState.FLOOR_MAP)
            GameState.RUN_RESULT -> {
                val again = observation.target(GameTarget.RUN_AGAIN, minimumTargetConfidence)
                if (again != null) BotCommand.Tap(again.kind, again.point, GameState.FLOOR_MAP)
                else tap(observation, GameTarget.RETURN_TO_SHELTER, GameState.HOME)
            }
            GameState.DUNGEON_ENTRY -> BotCommand.Wait("Ожидание завершения входа в подземелье")
            GameState.COMBAT -> BotCommand.Wait("Идёт автоматический бой; перемещение отключено")
            GameState.COMBAT_RESULT -> BotCommand.Wait("Бой завершён; ожидаю возврата карты подземелья")
            GameState.MOVING, GameState.CHEST_APPROACH, GameState.RETREAT_CONFIRMATION,
            GameState.FLOOR_MAP -> navigationDecision(observation)
            GameState.ERROR_RECOVERY -> BotCommand.Wait("Ожидание следующего подтверждённого состояния")
            GameState.UNKNOWN -> BotCommand.Wait("Ожидание распознавания следующего экрана")
        }
    }

    private fun navigationDecision(observation: GameObservation): BotCommand {
        val proposal = observation.navigationProposal
            ?: return confirmedDoorInteraction(observation)
                ?: BotCommand.Wait("Ожидание двух стабильных кадров с игроком на мини-карте")
        if (!proposal.reachable) return BotCommand.Pause("Нет подтверждённого проходимого маршрута к цели")
        if (proposal.mapConfidence < 0.85f ||
            proposal.playerConfidence < 0.80f ||
            proposal.targetConfidence < 0.90f
        ) return BotCommand.Pause("Недостаточная уверенность карты, игрока или цели")
        val nextStep = proposal.nextStep ?: return BotCommand.Pause("Не найден следующий шаг маршрута")
        if (proposal.start == nextStep) return BotCommand.Wait("Игрок уже находится у выбранной границы")

        // Prefer the minimap whenever it has a fully validated destination, including a short
        // one-cell UNKNOWN terminal directly beyond a confirmed straight corridor.
        val minimapPoint = proposal.minimapTargetPoint
        if (minimapPoint != null) {
            if (!isSafeMinimapRoute(proposal, observation, minimapPoint)) {
                return BotCommand.Pause("Маршрут мини-карты не подтверждён целиком на текущем кадре; касание запрещено")
            }
            return BotCommand.Tap(
                target = GameTarget.MINIMAP_DESTINATION,
                point = minimapPoint,
                expectedState = GameState.MOVING,
                expectedPlayerCell = proposal.goal,
                sourcePlayerCell = proposal.start,
                verifyIntermediateProgress = true,
                progressAnchorPlayerCell = proposal.frontierCell?.takeIf { it != proposal.start },
                frontierRevealPlayerCell = proposal.frontierCell,
            )
        }

        confirmedDoorInteraction(observation)?.let { return it }
        val fieldPoint = proposal.targetPoint
            ?: return BotCommand.Pause("Не удалось вычислить безопасное направление на игровом поле")
        return BotCommand.Tap(
            target = GameTarget.MAP_FRONTIER,
            point = fieldPoint,
            expectedState = GameState.MOVING,
            expectedPlayerCell = nextStep,
            sourcePlayerCell = proposal.start,
        )
    }

    private fun confirmedDoorInteraction(observation: GameObservation): BotCommand? {
        val confirmedDoor = observation.target(GameTarget.DOOR_INTERACT, MINIMUM_CONFIRMED_DOOR_CONFIDENCE)
            ?: return null
        val nodeId = confirmedDoor.semanticNodeId
            ?: return BotCommand.Pause("У двери отсутствует подтверждённая идентичность графа")
        return BotCommand.Tap(
            target = GameTarget.DOOR_INTERACT,
            point = confirmedDoor.point,
            expectedState = GameState.FLOOR_MAP,
            semanticNodeId = nodeId,
        )
    }

    private fun isSafeMinimapRoute(
        proposal: NavigationProposal,
        observation: GameObservation,
        tapPoint: com.nonamebelow.bot.platform.NormalizedPoint,
    ): Boolean {
        val cells = proposal.routeCells
        if (proposal.sourceFrameTimestampMillis != observation.capturedAtMillis) return false
        if (!MinimapFrameAnalyzer.isPointInsideMinimap(tapPoint)) return false
        if (cells.firstOrNull() != proposal.start || cells.lastOrNull() != proposal.goal) return false
        if (proposal.routeLength != cells.size - 1) return false
        if (proposal.routeCellClasses.size != cells.size || proposal.routeCellConfidences.size != cells.size) return false
        if (!cells.zipWithNext().all { (a, b) ->
                kotlin.math.abs(a.x - b.x) + kotlin.math.abs(a.y - b.y) == 1
            }) return false

        // Existing minimap travel over confirmed WALKABLE terrain remains supported.
        if (proposal.frontierCell == null) {
            if (proposal.minimapDestinationCell != proposal.goal) return false
            if (cells.size < MINIMAP_TRAVEL_MIN_STEPS + 1) return false
            if (proposal.routeCellClasses.any { it != MinimapCellClass.WALKABLE }) return false
            return proposal.routeCellConfidences.all { it >= MinimapFrameAnalyzer.MINIMUM_GRID_CONFIDENCE }
        }

        // Frontier mode: all traversed cells are WALKABLE; exactly one UNKNOWN terminal
        // is allowed, and it must continue the final corridor direction.
        if (proposal.minimapDestinationCell != proposal.goal) return false
        if (proposal.routeCellClasses.last() != MinimapCellClass.UNKNOWN || proposal.routeCellConfidences.last() != 0f) return false
        if (proposal.routeCellClasses.dropLast(1).any { it != MinimapCellClass.WALKABLE }) return false
        if (proposal.routeCellConfidences.dropLast(1).any { it < MinimapFrameAnalyzer.MINIMUM_GRID_CONFIDENCE }) return false

        // If the player is already on the frontier, the route contains only start+terminal.
        // Require a separately evidenced WALKABLE anchor directly behind it, and exactly one
        // straight unknown continuation; never accept the player's current cell as arrival.
        if (cells.size == 2) {
            if (proposal.frontierCell != proposal.start) return false
            val anchor = proposal.corridorAnchorCell ?: return false
            if (proposal.corridorAnchorClass != MinimapCellClass.WALKABLE ||
                proposal.corridorAnchorConfidence < MinimapFrameAnalyzer.MINIMUM_GRID_CONFIDENCE
            ) return false
            val frontier = cells.first()
            val terminal = cells.last()
            val dx = terminal.x - frontier.x
            val dy = terminal.y - frontier.y
            return kotlin.math.abs(dx) + kotlin.math.abs(dy) == 1 &&
                anchor.x - frontier.x == -dx && anchor.y - frontier.y == -dy
        }
        if (cells.size < 3 || cells[cells.lastIndex - 1] != proposal.frontierCell) return false
        val previous = cells[cells.lastIndex - 2]
        val corridorAnchor = previous
        val frontier = cells[cells.lastIndex - 1]
        val terminal = cells.last()
        if (proposal.corridorAnchorCell != corridorAnchor ||
            proposal.corridorAnchorClass != MinimapCellClass.WALKABLE ||
            proposal.corridorAnchorConfidence < MinimapFrameAnalyzer.MINIMUM_GRID_CONFIDENCE
        ) return false
        val dx = frontier.x - previous.x
        val dy = frontier.y - previous.y
        return kotlin.math.abs(dx) + kotlin.math.abs(dy) == 1 &&
            terminal.x - frontier.x == dx && terminal.y - frontier.y == dy
    }

    private fun tap(observation: GameObservation, target: GameTarget, expectedState: GameState, minimumConfidence: Float = minimumTargetConfidence): BotCommand {
        val detected = observation.target(target, minimumConfidence)
            ?: return BotCommand.Pause("Не найден безопасный элемент управления: $target")
        return BotCommand.Tap(target, detected.point, expectedState)
    }
}
