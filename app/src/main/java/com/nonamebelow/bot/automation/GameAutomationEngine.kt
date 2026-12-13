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

data class AutomationEvent(
    val name: String,
    val detail: String,
    val atMillis: Long,
)

data class AutomationResult(
    val observation: GameObservation?,
    val command: BotCommand,
    val inputResult: InputResult? = null,
)

/**
 * One bounded observe-decide-act pass. The caller owns scheduling and emergency-stop lifecycle.
 * No command is sent for stale frames, low-confidence observations, or repeated identical targets.
 */
class GameAutomationEngine(
    private val recognizer: GameScreenRecognizer,
    private val policy: GameAutomationPolicy,
    private val input: InputController,
    private val events: AutomationEventSink,
    private val clockMillis: () -> Long,
    private val maximumFrameAgeMillis: Long = 1_500L,
    private val minimumActionIntervalMillis: Long = 1_200L,
) {
    private var lastActionAtMillis: Long = Long.MIN_VALUE
    private var lastTarget: GameTarget? = null
    private var lastTargetActionAtMillis: Long = Long.MIN_VALUE
    private var stopped: Boolean = true

    fun start() {
        stopped = false
        events.record(AutomationEvent("BOT_STARTED", "Автономный цикл запущен", clockMillis()))
    }

    suspend fun stop(reason: String = "Остановлен пользователем") {
        stopped = true
        input.stop()
        events.record(AutomationEvent("BOT_STOPPED", reason, clockMillis()))
    }

    suspend fun process(frame: ScreenFrame): AutomationResult {
        if (stopped) return AutomationResult(null, BotCommand.Pause("Бот остановлен"))
        val now = clockMillis()
        val age = now - frame.capturedAtMillis
        if (age < 0L || age > maximumFrameAgeMillis) {
            val command = BotCommand.Pause("Кадр устарел или имеет некорректную временную метку")
            events.record(AutomationEvent("STALE_FRAME", "Возраст кадра: $age мс", now))
            return AutomationResult(null, command)
        }

        val observation = recognizer.recognize(frame)
        val command = policy.decide(observation)
        events.record(AutomationEvent("OBSERVATION", "${observation.state} confidence=${observation.stateConfidence}", now))

        if (command !is BotCommand.Tap) {
            if (command is BotCommand.Pause) {
                events.record(AutomationEvent("SAFE_PAUSE", command.reason, now))
            }
            return AutomationResult(observation, command)
        }

        if (now - lastActionAtMillis < minimumActionIntervalMillis) {
            return AutomationResult(observation, BotCommand.Wait("Защита от слишком частых действий"))
        }
        if (command.target == lastTarget && now - lastTargetActionAtMillis < 5_000L) {
            return AutomationResult(observation, BotCommand.Pause("Повтор одного и того же действия заблокирован"))
        }

        val result = input.tap(command.point.x, command.point.y)
        if (result == InputResult.Dispatched) {
            lastActionAtMillis = now
            lastTarget = command.target
            lastTargetActionAtMillis = now
            events.record(AutomationEvent("ACTION_DISPATCHED", command.target.name, now))
        } else {
            events.record(AutomationEvent("ACTION_FAILED", result.toString(), now))
        }
        return AutomationResult(observation, command, result)
    }
}
