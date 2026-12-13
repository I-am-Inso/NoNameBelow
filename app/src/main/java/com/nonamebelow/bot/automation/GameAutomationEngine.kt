package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.InputController
import com.nonamebelow.bot.platform.InputResult
import com.nonamebelow.bot.platform.ScreenFrame

fun interface GameScreenRecognizer {
    suspend fun recognize(frame: ScreenFrame): GameObservation
}

fun interface AutomationEventSink {
    fun record(event: AutomationEvent)
}

data class AutomationEvent(val name: String, val detail: String, val atMillis: Long)

data class AutomationResult(
    val observation: GameObservation?,
    val command: BotCommand,
    val inputResult: InputResult? = null,
)

/** One bounded observe-decide-act pass with visual postcondition checks. */
class GameAutomationEngine(
    private val recognizer: GameScreenRecognizer,
    private val policy: GameAutomationPolicy,
    private val input: InputController,
    private val events: AutomationEventSink,
    private val clockMillis: () -> Long,
    private val maximumFrameAgeMillis: Long = 1_500L,
    private val minimumActionIntervalMillis: Long = 1_200L,
    private val postconditionTimeoutMillis: Long = 15_000L,
) {
    private var lastActionAtMillis: Long? = null
    private var pendingExpectedState: GameState? = null
    private var pendingPlayerCell: GridPoint? = null
    private var pendingSinceMillis: Long? = null
    private var lastTarget: GameTarget? = null
    private var lastTargetPoint: com.nonamebelow.bot.platform.NormalizedPoint? = null
    private var lastTargetActionAtMillis: Long? = null
    private var lastSourcePlayerCell: GridPoint? = null
    private var stopped: Boolean = true
    private var halted: Boolean = false

    fun start() {
        stopped = false
        halted = false
        pendingExpectedState = null
        pendingPlayerCell = null
        pendingSinceMillis = null
        events.record(AutomationEvent("BOT_STARTED", "Автономный цикл запущен", clockMillis()))
    }

    suspend fun stop(reason: String = "Остановлен пользователем") {
        stopped = true
        halted = true
        pendingExpectedState = null
        pendingPlayerCell = null
        pendingSinceMillis = null
        input.stop()
        events.record(AutomationEvent("BOT_STOPPED", reason, clockMillis()))
    }

    suspend fun process(frame: ScreenFrame): AutomationResult {
        if (stopped || halted) return AutomationResult(null, BotCommand.Pause("Бот остановлен или приостановлен защитой"))
        val now = clockMillis()
        val age = now - frame.capturedAtMillis
        if (age < 0L || age > maximumFrameAgeMillis) {
            val command = BotCommand.Pause("Кадр устарел или имеет некорректную временную метку")
            events.record(AutomationEvent("STALE_FRAME", "Возраст кадра: $age мс", now))
            return AutomationResult(null, command)
        }

        val observation = recognizer.recognize(frame)
        events.record(AutomationEvent("OBSERVATION", "${observation.state} confidence=${observation.stateConfidence}", now))

        val expectedCell = pendingPlayerCell
        if (expectedCell != null) {
            val currentCell = observation.navigationProposal?.start
            if (currentCell == expectedCell) {
                pendingPlayerCell = null
                pendingSinceMillis = null
                events.record(AutomationEvent("MOVEMENT_CONFIRMED", "Игрок достиг ячейки $expectedCell", now))
            } else {
                val started = pendingSinceMillis ?: now
                if (now - started >= postconditionTimeoutMillis) {
                    halted = true
                    val reason = "Перемещение к $expectedCell не подтверждено; бот остановлен"
                    events.record(AutomationEvent("MOVEMENT_TIMEOUT", reason, now))
                    return AutomationResult(observation, BotCommand.Pause(reason))
                }
                return AutomationResult(observation, BotCommand.Wait("Ожидание перемещения к $expectedCell"))
            }
        }

        val expectedState = pendingExpectedState
        if (expectedState != null) {
            if (observation.state == expectedState && observation.stateConfidence >= 0.90f) {
                pendingExpectedState = null
                pendingSinceMillis = null
                events.record(AutomationEvent("POSTCONDITION_CONFIRMED", expectedState.name, now))
            } else {
                val started = pendingSinceMillis ?: now
                if (now - started >= postconditionTimeoutMillis) {
                    halted = true
                    val reason = "Не подтвержден переход в состояние $expectedState; бот остановлен"
                    events.record(AutomationEvent("POSTCONDITION_TIMEOUT", reason, now))
                    return AutomationResult(observation, BotCommand.Pause(reason))
                }
                return AutomationResult(observation, BotCommand.Wait("Ожидание визуального подтверждения: $expectedState"))
            }
        }

        val command = policy.decide(observation)
        if (command !is BotCommand.Tap) {
            if (command is BotCommand.Pause) events.record(AutomationEvent("SAFE_PAUSE", command.reason, now))
            return AutomationResult(observation, command)
        }

        val previousActionAt = lastActionAtMillis
        if (previousActionAt != null && now - previousActionAt < minimumActionIntervalMillis) {
            return AutomationResult(observation, BotCommand.Wait("Защита от слишком частых действий"))
        }
        val previousTargetAt = lastTargetActionAtMillis
        if (command.target == lastTarget && command.point == lastTargetPoint &&
            command.sourcePlayerCell == lastSourcePlayerCell &&
            previousTargetAt != null && now - previousTargetAt < 5_000L
        ) {
            halted = true
            return AutomationResult(observation, BotCommand.Pause("Повтор той же точки заблокирован"))
        }

        val result = input.tap(command.point.x, command.point.y)
        if (result == InputResult.Dispatched) {
            lastActionAtMillis = now
            lastTarget = command.target
            lastTargetPoint = command.point
            lastTargetActionAtMillis = now
            lastSourcePlayerCell = command.sourcePlayerCell
            pendingExpectedState = if (command.expectedPlayerCell == null) command.expectedState else null
            pendingPlayerCell = command.expectedPlayerCell
            pendingSinceMillis = now
            events.record(AutomationEvent("ACTION_DISPATCHED", "${command.target} at ${command.point}", now))
        } else {
            halted = true
            events.record(AutomationEvent("ACTION_FAILED", result.toString(), now))
        }
        return AutomationResult(observation, command, result)
    }
}
