package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MinimapFrameAnalyzerTest {
    @Test
    fun extractsPlayerCellAndReachableFrontierFromDungeonMinimap() {
        val result = MinimapFrameAnalyzer().analyze(syntheticDungeonFrame())

        assertNotNull("Bright player marker should be located", result.playerCell)
        val player = requireNotNull(result.playerCell)
        assertTrue("Player cell must be confirmed walkable", result.grid.isTraversable(player, 0.85f))
        assertNotNull("A reachable frontier should be proposed", result.routeProposal)
        assertTrue(requireNotNull(result.routeProposal).path.size >= 2)
    }

    private fun syntheticDungeonFrame(): ScreenFrame {
        val width = 1220
        val height = 2712
        val pixels = ByteArray(width * height * ScreenFrame.BYTES_PER_PIXEL)
        for (offset in 3 until pixels.size step 4) pixels[offset] = 0xFF.toByte()

        // The calibrated minimap ROI starts near (60, 1990). Create a connected
        // explored room and corridor, with black unknown space around it.
        for (y in 2020 until 2180) {
            for (x in 90 until 230) {
                val offset = (y * width + x) * 4
                pixels[offset] = 100
                pixels[offset + 1] = 85
                pixels[offset + 2] = 57
            }
        }
        // A bright gold player marker inside the explored area.
        for (y in 2080 until 2086) {
            for (x in 145 until 151) {
                val offset = (y * width + x) * 4
                pixels[offset] = 240.toByte()
                pixels[offset + 1] = 220.toByte()
                pixels[offset + 2] = 160.toByte()
            }
        }
        return ScreenFrame(width, height, 1_000L, pixels)
    }
}
