package com.nonamebelow.bot.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PlatformContractJUnitTest {
    @Test
    fun acceptsPackedRgbaFrameAndRejectsInvalidBuffer() {
        val frame = ScreenFrame(2, 1, 10L, ByteArray(8))
        assertEquals(2, frame.width)
        assertThrows(IllegalArgumentException::class.java) {
            ScreenFrame(2, 1, 10L, ByteArray(7))
        }
        assertThrows(IllegalArgumentException::class.java) { ScreenFrame(1, 0, 10L, ByteArray(0)) }
        assertThrows(IllegalArgumentException::class.java) { ScreenFrame(50_000, 50_000, 10L, ByteArray(0)) }
    }

    @Test
    fun rejectsInvalidDimensionsAndTimestamp() {
        assertThrows(IllegalArgumentException::class.java) { ScreenFrame(0, 1, 0L, ByteArray(0)) }
        assertThrows(IllegalArgumentException::class.java) { ScreenFrame(1, 1, -1L, ByteArray(4)) }
    }

    @Test
    fun normalizedCoordinatesAreFiniteAndBounded() {
        assertEquals(0.5f, NormalizedPoint(0.5f, 0.5f).x)
        assertThrows(IllegalArgumentException::class.java) { NormalizedPoint(Float.NaN, 0.5f) }
        assertThrows(IllegalArgumentException::class.java) { NormalizedPoint(0.5f, 1.01f) }
    }
}
