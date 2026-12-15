package com.nonamebelow.bot.platform

/**
 * Preserves frame-bound input coordinates while applying the same last-moment run-state
 * guard and temporary touch-access window to both automated and diagnostic taps.
 */
class GuardedInputController(
    private val delegate: InputController,
    private val isReady: () -> Boolean,
    private val withTapAccess: suspend (dispatch: suspend () -> InputResult) -> InputResult,
    private val unavailableReason: String,
) : InputController {
    private suspend fun dispatch(action: suspend () -> InputResult): InputResult {
        if (!isReady()) return InputResult.Failed(unavailableReason)

        return withTapAccess {
            // Pause/stop may be requested while the overlay is being made non-touchable.
            // Check again immediately before the AccessibilityService receives the tap.
            if (!isReady()) InputResult.Failed(unavailableReason) else action()
        }
    }

    override suspend fun tap(normalizedX: Float, normalizedY: Float): InputResult =
        dispatch { delegate.tap(normalizedX, normalizedY) }

    override suspend fun tapFramePixel(point: FramePixelPoint): InputResult =
        dispatch { delegate.tapFramePixel(point) }

    override suspend fun holdFramePixel(point: FramePixelPoint, durationMillis: Long): InputResult =
        dispatch { delegate.holdFramePixel(point, durationMillis) }

    override suspend fun cancelPendingAction() = delegate.cancelPendingAction()

    override suspend fun stop() = delegate.stop()
}
