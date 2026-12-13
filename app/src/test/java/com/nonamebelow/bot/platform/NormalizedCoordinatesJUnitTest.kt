package com.nonamebelow.bot.platform

import org.junit.Assert.assertEquals
import org.junit.Test

class NormalizedCoordinatesJUnitTest {
    @Test
    fun normalizedCornersMapInsideDifferentDisplayGeometries() {
        for ((width, height) in listOf(1080 to 2400, 2400 to 1080, 1440 to 3200, 1 to 1)) {
            assertEquals(PixelPoint(0, 0), DisplayCoordinateMapper.toPixels(NormalizedPoint(0f, 0f), width, height))
            assertEquals(
                PixelPoint(width - 1, height - 1),
                DisplayCoordinateMapper.toPixels(NormalizedPoint(1f, 1f), width, height),
            )
        }
    }

    @Test
    fun normalizedCenterMapsToDisplayCenter() {
        assertEquals(PixelPoint(540, 1200), DisplayCoordinateMapper.toPixels(NormalizedPoint(0.5f, 0.5f), 1080, 2400))
    }
}
