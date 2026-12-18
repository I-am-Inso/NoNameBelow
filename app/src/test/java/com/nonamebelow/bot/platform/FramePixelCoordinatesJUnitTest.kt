package com.nonamebelow.bot.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class FramePixelCoordinatesJUnitTest {
    @Test
    fun framePixelCoordinatesRemainExactWhenCaptureMatchesDisplay() {
        val point = FramePixelPoint(
            x = 127,
            y = 431,
            frameWidth = 1080,
            frameHeight = 2400,
        )

        assertEquals(PixelPoint(127, 431), DisplayCoordinateMapper.toDisplayPixels(point, 1080, 2400))
    }

    @Test
    fun framePixelCoordinatesScaleAcrossDifferentResolutionsWithSameAspectRatio() {
        val point = FramePixelPoint(
            x = 270,
            y = 600,
            frameWidth = 540,
            frameHeight = 1200,
        )

        assertEquals(PixelPoint(540, 1200), DisplayCoordinateMapper.toDisplayPixels(point, 1080, 2400))
    }

    @Test
    fun normalizedDetectionIsCalibratedAgainstActualCapturedFrameDimensions() {
        val point = DisplayCoordinateMapper.toFramePixels(
            NormalizedPoint(0.5f, 0.5f),
            frameWidth = 100,
            frameHeight = 200,
        )

        assertEquals(FramePixelPoint(50, 100, 100, 200), point)
    }

    @Test
    fun mismatchedCaptureAndDisplayAspectRatiosAreRejected() {
        val point = FramePixelPoint(50, 50, frameWidth = 100, frameHeight = 100)

        try {
            DisplayCoordinateMapper.toDisplayPixels(point, displayWidth = 1080, displayHeight = 2400)
            fail("Expected mismatched aspect ratios to be rejected")
        } catch (_: IllegalArgumentException) {
            // A guessed coordinate could tap the wrong control; fail closed.
        }
    }

    @Test
    fun framePixelPointRejectsCoordinatesOutsideTheCapturedFrame() {
        try {
            FramePixelPoint(x = 100, y = 20, frameWidth = 100, frameHeight = 100)
            fail("Expected an out-of-frame point to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
