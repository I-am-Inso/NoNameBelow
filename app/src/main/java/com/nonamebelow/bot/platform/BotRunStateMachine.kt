package com.nonamebelow.bot.platform

enum class BotRunState {
    STOPPED,
    RUNNING,
    PAUSED,
}

/** Small deterministic state machine shared by the activity and floating controls. */
class BotRunStateMachine {
    @Volatile
    var state: BotRunState = BotRunState.STOPPED
        private set

    @Synchronized
    fun start(): BotRunState {
        state = BotRunState.RUNNING
        return state
    }

    @Synchronized
    fun pause(): BotRunState {
        if (state == BotRunState.RUNNING) state = BotRunState.PAUSED
        return state
    }

    @Synchronized
    fun resume(): BotRunState {
        if (state == BotRunState.PAUSED) state = BotRunState.RUNNING
        return state
    }

    @Synchronized
    fun stop(): BotRunState {
        state = BotRunState.STOPPED
        return state
    }
}
