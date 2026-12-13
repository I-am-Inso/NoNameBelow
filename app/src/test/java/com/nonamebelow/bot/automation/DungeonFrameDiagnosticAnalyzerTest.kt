package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DungeonFrameDiagnosticAnalyzerTest {
    @Test
    fun singleFrameNeverConfirmsPlayerOrAllowsMovement() {
        val recognizer = GameScreenRecognizer { frame ->
            GameObservation(
                state = GameState.FLOOR_MAP,
                stateConfidence = 0.95f,
                targets = emptyList(),
                capturedAtMillis = frame.capturedAtMillis,
                frameWidth = frame.width,
                frameHeight = frame.height,
            )
        }
        val analyzer = DungeonFrameDiagnosticAnalyzer(screenRecognizer = recognizer)
        val frame = ScreenFrame(
            width = 120,
            height = 240,
            capturedAtMillis = 100L,
            pixels = ByteArray(120 * 240 * ScreenFrame.BYTES_PER_PIXEL),
        )

        val diagnostic = kotlinx.coroutines.runBlocking { analyzer.analyze(frame) }

        assertEquals(GameState.FLOOR_MAP, diagnostic.gameState)
        assertNull(diagnostic.playerCandidate)
        assertFalse(diagnostic.playerConfirmed)
        assertTrue(diagnostic.minimapCalibrationRequired)
        assertFalse(diagnostic.movementAllowed)
        assertTrue(diagnostic.messages.any { it.contains("Персонаж не найден") })
    }
}
