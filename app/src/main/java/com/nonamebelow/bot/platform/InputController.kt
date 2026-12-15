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

    /**
     * Hold a game-field direction point for a bounded duration. Implementations that
     * cannot provide a real hold must fail closed; silently degrading to a tap hides
     * movement-control failures.
     */
    suspend fun holdFramePixel(point: FramePixelPoint, durationMillis: Long): InputResult =
        InputResult.Failed("Удержание касания не поддерживается этим контроллером")

    /** Cancel only an in-flight one-shot action; must not latch the emergency stop. */
    suspend fun cancelPendingAction() = Unit
    suspend fun stop()
}

sealed interface InputResult {
    data object Dispatched : InputResult
    data object NotEnabled : InputResult
    data class Failed(val reason: String) : InputResult
}
