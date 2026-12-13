package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DungeonScreenRecognizerTest {
    private val recognizer = DungeonScreenRecognizer()

    @Test
    fun darkFrameIsNotMistakenForDungeon() = runBlocking {
        val frame = frameWith { _, _ -> Triple(0, 0, 0) }
        val result = recognizer.recognize(frame)
        assertEquals(GameState.UNKNOWN, result.state)
        assertTrue(result.targets.isEmpty())
    }

    @Test
    fun frameWithAllFourDungeonAnchorsIsRecognizedWithoutInventingTargets() = runBlocking {
        val frame = frameWith { x, y ->
            when {
                inRoi(x, y, 0.20f, 0.015f, 0.80f, 0.11f) -> Triple(220, 220, 220)
                inRoi(x, y, 0.00f, 0.70f, 0.28f, 0.91f) -> Triple(180, 130, 55)
                inRoi(x, y, 0.00f, 0.88f, 1.00f, 0.999f) -> Triple(180, 130, 55)
                inRoi(x, y, 0.15f, 0.15f, 0.85f, 0.75f) -> Triple(50, 50, 50)
                else -> Triple(0, 0, 0)
            }
        }
        val result = recognizer.recognize(frame)
        assertEquals(GameState.FLOOR_MAP, result.state)
        assertTrue(result.stateConfidence >= 0.90f)
        assertTrue(result.targets.isEmpty())
    }

    private fun frameWith(colorAt: (Float, Float) -> Triple<Int, Int, Int>): ScreenFrame {
        val width = 400
        val height = 800
        val pixels = ByteArray(width * height * 4)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val (red, green, blue) = colorAt(x.toFloat() / width, y.toFloat() / height)
                val offset = (y * width + x) * 4
                pixels[offset] = red.toByte()
                pixels[offset + 1] = green.toByte()
                pixels[offset + 2] = blue.toByte()
                pixels[offset + 3] = 0xFF.toByte()
            }
        }
        return ScreenFrame(width, height, 1_000L, pixels)
    }

    private fun inRoi(
        x: Float,
        y: Float,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ): Boolean = x >= left && x < right && y >= top && y < bottom
}
