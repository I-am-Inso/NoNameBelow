package com.nonamebelow.bot.platform

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardedInputControllerTest {
    @Test
    fun framePixelTapIsForwardedUnchangedThroughTheOverlayGuard() = runBlocking {
        val delegate = RecordingInputController()
        var overlayPrepared = false
        var overlayRestored = false
        val controller = GuardedInputController(
            delegate = delegate,
            isReady = { true },
            withTapAccess = { dispatch ->
                overlayPrepared = true
                try {
                    dispatch()
                } finally {
                    overlayRestored = true
                }
            },
            unavailableReason = "Bot is not running",
        )
        val point = FramePixelPoint(x = 847, y = 865, frameWidth = 1220, frameHeight = 2712)

        val result = controller.tapFramePixel(point)

        assertEquals(InputResult.Dispatched, result)
        assertEquals(listOf(point), delegate.framePixelTaps)
        assertTrue("The overlay must be prepared before dispatch", overlayPrepared)
        assertTrue("The overlay must be restored after dispatch", overlayRestored)
        assertTrue("Frame-pixel dispatch must not fall back to normalized coordinates", delegate.normalizedTaps.isEmpty())
    }

    @Test
    fun movementHoldUsesTheSameOverlayAndReadinessGuard() = runBlocking {
        val delegate = RecordingInputController()
        var overlayPrepared = false
        var overlayRestored = false
        val controller = GuardedInputController(
            delegate = delegate,
            isReady = { true },
            withTapAccess = { dispatch ->
                overlayPrepared = true
                try { dispatch() } finally { overlayRestored = true }
            },
            unavailableReason = "Bot is not running",
        )
        val point = FramePixelPoint(40, 60, 100, 200)

        val result = controller.holdFramePixel(point, 650L)

        assertEquals(InputResult.Dispatched, result)
        assertEquals(listOf(point to 650L), delegate.framePixelHolds)
        assertTrue(overlayPrepared)
        assertTrue(overlayRestored)
        assertTrue(delegate.framePixelTaps.isEmpty())
    }

    @Test
    fun pauseBetweenOverlayPreparationAndDispatchPreventsTheTap() = runBlocking {
        val delegate = RecordingInputController()
        var readinessChecks = 0
        var overlayRestored = false
        val controller = GuardedInputController(
            delegate = delegate,
            isReady = { ++readinessChecks == 1 },
            withTapAccess = { dispatch ->
                try {
                    dispatch()
                } finally {
                    overlayRestored = true
                }
            },
            unavailableReason = "Bot was paused before dispatch",
        )

        val result = controller.tapFramePixel(FramePixelPoint(10, 20, 100, 200))

        assertEquals(InputResult.Failed("Bot was paused before dispatch"), result)
        assertTrue("The second readiness check must happen immediately before input", readinessChecks >= 2)
        assertTrue("Temporary overlay state must always be restored", overlayRestored)
        assertTrue(delegate.framePixelTaps.isEmpty())
    }

    @Test
    fun focusLossAfterOverlayPreparationBlocksTheTap() = runBlocking {
        val delegate = RecordingInputController()
        var targetFocused = true
        val controller = GuardedInputController(
            delegate = delegate,
            isReady = { targetFocused },
            withTapAccess = { dispatch ->
                targetFocused = false
                dispatch()
            },
            unavailableReason = "Target app is no longer foreground",
        )

        val result = controller.tapFramePixel(FramePixelPoint(10, 20, 100, 200))

        assertEquals(InputResult.Failed("Target app is no longer foreground"), result)
        assertTrue(delegate.framePixelTaps.isEmpty())
    }

    @Test
    fun legacyNormalizedTapRemainsAvailableForDiagnostics() = runBlocking {
        val delegate = RecordingInputController()
        val controller = GuardedInputController(
            delegate = delegate,
            isReady = { true },
            withTapAccess = { dispatch -> dispatch() },
            unavailableReason = "Bot is not running",
        )

        val result = controller.tap(0.25f, 0.75f)

        assertEquals(InputResult.Dispatched, result)
        assertEquals(listOf(NormalizedPoint(0.25f, 0.75f)), delegate.normalizedTaps)
        assertTrue(delegate.framePixelTaps.isEmpty())
    }

    private class RecordingInputController : InputController {
        val normalizedTaps = mutableListOf<NormalizedPoint>()
        val framePixelTaps = mutableListOf<FramePixelPoint>()
        val framePixelHolds = mutableListOf<Pair<FramePixelPoint, Long>>()

        override suspend fun tap(normalizedX: Float, normalizedY: Float): InputResult {
            normalizedTaps += NormalizedPoint(normalizedX, normalizedY)
            return InputResult.Dispatched
        }

        override suspend fun tapFramePixel(point: FramePixelPoint): InputResult {
            framePixelTaps += point
            return InputResult.Dispatched
        }

        override suspend fun holdFramePixel(point: FramePixelPoint, durationMillis: Long): InputResult {
            framePixelHolds += point to durationMillis
            return InputResult.Dispatched
        }

        override suspend fun stop() = Unit
    }
}
