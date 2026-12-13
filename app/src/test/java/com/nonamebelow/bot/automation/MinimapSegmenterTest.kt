package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import kotlin.test.Test
import kotlin.test.assertEquals

class MinimapSegmenterTest {
    @Test fun classifiesConfiguredColorsAndRetainsConfidence() {
        val frame = frame(
            listOf(
                0x20 to 0xA0, // walkable green
                0xD0 to 0x20, // blocked red
                0xA0 to 0xA0, // player purple
                0xE0 to 0xB0, // target gold
            ),
        )
        val mask = MinimapSegmenter(profile()).segment(frame, PixelRegion(0, 0, 4, 1))

        assertEquals(MinimapCellClass.WALKABLE, mask.classAt(0, 0))
        assertEquals(MinimapCellClass.BLOCKED, mask.classAt(1, 0))
        assertEquals(MinimapCellClass.PLAYER_CANDIDATE, mask.classAt(2, 0))
        assertEquals(MinimapCellClass.TARGET_CANDIDATE, mask.classAt(3, 0))
        assertEquals(0.95f, mask.confidenceAt(0, 0))
    }

    @Test fun ambiguousAndUnmatchedPixelsRemainUnknown() {
        val frame = frame(listOf(0x55 to 0x55, 0x08 to 0x08))
        val overlapping = MinimapColorProfile(
            walkable = RgbRange(0, 0, 0, 100, 100, 100),
            blocked = RgbRange(0, 0, 0, 100, 100, 100),
        )
        val mask = MinimapSegmenter(overlapping).segment(frame, PixelRegion(0, 0, 2, 1))
        assertEquals(MinimapCellClass.UNKNOWN, mask.classAt(0, 0))
        assertEquals(MinimapCellClass.UNKNOWN, mask.classAt(1, 0))
        assertEquals(0f, mask.confidenceAt(0, 0))
    }

    @Test fun excludedOverlayRegionsAreUnknown() {
        val frame = frame(listOf(0x20 to 0xA0, 0x20 to 0xA0))
        val mask = MinimapSegmenter(profile()).segment(
            frame,
            PixelRegion(0, 0, 2, 1),
            excludedRegions = listOf(PixelRegion(1, 0, 1, 1)),
        )
        assertEquals(MinimapCellClass.WALKABLE, mask.classAt(0, 0))
        assertEquals(MinimapCellClass.UNKNOWN, mask.classAt(1, 0))
    }

    @Test fun blackOrEmptyLookingMinimapDoesNotBecomeWalkable() {
        val frame = frame(listOf(0x00 to 0x00, 0x00 to 0x00))
        val mask = MinimapSegmenter(profile()).segment(frame, PixelRegion(0, 0, 2, 1))
        assertEquals(MinimapCellClass.UNKNOWN, mask.classAt(0, 0))
        assertEquals(MinimapCellClass.UNKNOWN, mask.classAt(1, 0))
    }

    private fun profile() = MinimapColorProfile(
        walkable = RgbRange(0, 120, 0, 80, 220, 80, 0.95f),
        blocked = RgbRange(150, 0, 0, 240, 80, 80, 0.90f),
        player = RgbRange(100, 0, 100, 180, 100, 180, 0.93f),
        target = RgbRange(180, 100, 0, 255, 190, 80, 0.92f),
    )

    private fun frame(colors: List<Pair<Int, Int>>): ScreenFrame {
        val pixels = ByteArray(colors.size * 4)
        colors.forEachIndexed { index, (red, green) ->
            val offset = index * 4
            pixels[offset] = red.toByte()
            pixels[offset + 1] = green.toByte()
            pixels[offset + 2] = 0
            pixels[offset + 3] = 0xFF.toByte()
        }
        return ScreenFrame(colors.size, 1, 1L, pixels)
    }
}
