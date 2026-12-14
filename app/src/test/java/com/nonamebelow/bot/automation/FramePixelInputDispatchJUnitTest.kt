package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.FramePixelPoint
import com.nonamebelow.bot.platform.InputController
import com.nonamebelow.bot.platform.InputResult
import com.nonamebelow.bot.platform.NormalizedPoint
import com.nonamebelow.bot.platform.ScreenFrame
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class FramePixelInputDispatchJUnitTest {
    @Test
    fun automationEngineDispatchesTargetsInTheCapturedFramesPixelCoordinates() = runBlocking {
        val input = PixelRecordingInput()
        val frame = ScreenFrame(
            width = 100,
            height = 200,
            capturedAtMillis = 1_000L,
            pixels = ByteArray(100 * 200 * ScreenFrame.BYTES_PER_PIXEL),
        )
        val observation = GameObservation(
            state = GameState.HOME,
            stateConfidence = 0.99f,
            targets = listOf(
                DetectedTarget(GameTarget.ENTER_DUNGEON, NormalizedPoint(0.5f, 0.5f), 0.99f),
            ),
            capturedAtMillis = frame.capturedAtMillis,
            frameWidth = frame.width,
            frameHeight = frame.height,
        )
        val engine = GameAutomationEngine(
            recognizer = GameScreenRecognizer { observation },
            policy = GameAutomationPolicy(),
            input = input,
            events = AutomationEventSink {},
            clockMillis = { frame.capturedAtMillis },
        )

        engine.start()
        engine.process(frame) // classify HOME and wait for a consistent second frame
        val result = engine.process(frame)

        assertEquals(InputResult.Dispatched, result.inputResult)
        assertEquals(
            listOf(FramePixelPoint(50, 100, frame.width, frame.height)),
            input.framePoints,
        )
    }

    private class PixelRecordingInput : InputController {
        val framePoints = mutableListOf<FramePixelPoint>()

        override suspend fun tap(normalizedX: Float, normalizedY: Float): InputResult =
            error("Automation must dispatch using captured-frame pixel coordinates")

        override suspend fun tapFramePixel(point: FramePixelPoint): InputResult {
            framePoints += point
            return InputResult.Dispatched
        }

        override suspend fun stop() = Unit
    }
}
