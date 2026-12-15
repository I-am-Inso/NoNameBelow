package com.nonamebelow.bot.platform

interface InputController {
    suspend fun tap(normalizedX: Float, normalizedY: Float): InputResult

    /**
     * Dispatch a target measured in the source capture frame.
     * The default adapter preserves compatibility with test/diagnostic controllers;
     * Android overrides it so frame geometry reaches the final display mapper.
     */
    suspend fun tapFramePixel(point: FramePixelPoint): InputResult {
        val normalizedX = if (point.frameWidth == 1) 0f else point.x.toFloat() / (point.frameWidth - 1)
        val normalizedY = if (point.frameHeight == 1) 0f else point.y.toFloat() / (point.frameHeight - 1)
        return tap(normalizedX, normalizedY)
    }

    /** Cancel only an in-flight one-shot action; must not latch the emergency stop. */
    suspend fun cancelPendingAction() = Unit
    suspend fun stop()
}

sealed interface InputResult {
    data object Dispatched : InputResult
    data object NotEnabled : InputResult
    data class Failed(val reason: String) : InputResult
}
