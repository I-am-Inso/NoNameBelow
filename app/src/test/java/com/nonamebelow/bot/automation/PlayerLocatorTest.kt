package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerLocatorTest {
    private val locator = PlayerLocator()

    @Test
    fun locatesLargePurpleSpriteInsidePlayableArea() {
        val frame = frame { x, y ->
            if (x in 185..214 && y in 440..519) Triple(125, 55, 135)
            else Triple(12, 14, 18)
        }
        val candidate = assertNotNull(locator.locate(frame))
        assertTrue(candidate.center.x in 0.45f..0.55f)
        assertTrue(candidate.center.y in 0.28f..0.38f)
        assertTrue(candidate.confidence > 0.30f)
    }

    @Test
    fun ignoresSmallPurpleDecoration() {
        val frame = frame { x, y ->
            if (x in 200..207 && y in 450..457) Triple(125, 55, 135)
            else Triple(12, 14, 18)
        }
        assertNull(locator.locate(frame))
    }

    private fun frame(colorAt: (Int, Int) -> Triple<Int, Int, Int>): ScreenFrame {
        val width = 400
        val height = 800
        val pixels = ByteArray(width * height * 4)
        for (y in 0 until height) for (x in 0 until width) {
            val (r, g, b) = colorAt(x, y)
            val offset = (y * width + x) * 4
            pixels[offset] = r.toByte()
            pixels[offset + 1] = g.toByte()
            pixels[offset + 2] = b.toByte()
            pixels[offset + 3] = 0xFF.toByte()
        }
        return ScreenFrame(width, height, 1_000L, pixels)
    }
}
