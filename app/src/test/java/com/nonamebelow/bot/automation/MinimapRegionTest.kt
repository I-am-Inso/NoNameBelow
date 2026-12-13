package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MinimapRegionTest {
    @Test fun normalizedRegionScalesAcrossPreviewAndNativeResolution() {
        val preview = PixelRegion.fromNormalized(691, 1536, 0.70f, 0.70f, 0.95f, 0.95f)
        val native = PixelRegion.fromNormalized(1220, 2712, 0.70f, 0.70f, 0.95f, 0.95f)

        assertEquals(483, preview.left)
        assertEquals(1075, preview.top)
        assertEquals(172, preview.width)
        assertEquals(230, preview.height)
        assertEquals(854, native.left)
        assertEquals(1898, native.top)
        assertEquals(305, native.width)
        assertEquals(406, native.height)
    }

    @Test fun regionClipsAtFrameBounds() {
        val region = PixelRegion.fromNormalized(100, 200, 0.9f, 0.8f, 1.2f, 1.1f)
        assertEquals(90, region.left)
        assertEquals(160, region.top)
        assertEquals(10, region.width)
        assertEquals(40, region.height)
    }

    @Test fun rejectsInvalidOrEmptyNormalizedRegions() {
        assertThrows(IllegalArgumentException::class.java) {
            PixelRegion.fromNormalized(100, 100, 0.8f, 0.2f, 0.2f, 0.8f)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PixelRegion.fromNormalized(100, 100, Float.NaN, 0f, 1f, 1f)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PixelRegion.fromNormalized(100, 100, 1f, 1f, 1f, 1f)
        }
    }

    @Test fun rgbaAccessorUsesLocalCoordinatesAndFrameStride() {
        val pixels = ByteArray(4 * 3 * 4)
        val offset = (2 * 4 + 3) * 4
        pixels[offset] = 17
        pixels[offset + 1] = 34
        pixels[offset + 2] = 51
        pixels[offset + 3] = 68
        val frame = ScreenFrame(4, 3, 1L, pixels)
        val region = PixelRegion(2, 1, 2, 2)

        assertEquals(RgbaPixel(17, 34, 51, 68), region.rgbaAt(frame, 1, 1))
        assertThrows(IndexOutOfBoundsException::class.java) { region.rgbaAt(frame, 2, 0) }
    }
}
