package com.nonamebelow.bot.platform

interface InputController {
    suspend fun tap(normalizedX: Float, normalizedY: Float): InputResult
    suspend fun stop()
}

sealed interface InputResult {
    data object Dispatched : InputResult
    data object NotEnabled : InputResult
    data class Failed(val reason: String) : InputResult
}
