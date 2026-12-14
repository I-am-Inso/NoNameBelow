package com.nonamebelow.bot.platform

interface InputController {
    suspend fun tap(normalizedX: Float, normalizedY: Float): InputResult
    /** Cancel only an in-flight one-shot action; must not latch the emergency stop. */
    suspend fun cancelPendingAction() = Unit
    suspend fun stop()
}

sealed interface InputResult {
    data object Dispatched : InputResult
    data object NotEnabled : InputResult
    data class Failed(val reason: String) : InputResult
}
