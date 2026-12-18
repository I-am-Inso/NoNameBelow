package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MinimapFrameAnalyzerTest {
    @Test
    fun extractsPlayerCellAndReachableFrontierFromDungeonMinimap() {
        val result = MinimapFrameAnalyzer().analyze(syntheticDungeonFrame(1220, 2712))
        assertNotNull("Bright player marker should be located", result.playerCell)
        val player = requireNotNull(result.playerCell)
        assertTrue("Player cell must be confirmed walkable", result.grid.isTraversable(player, 0.85f))
        assertNotNull("A reachable frontier should be proposed", result.routeProposal)
        assertTrue(requireNotNull(result.routeProposal).path.size >= 2)
    }

    @Test
    fun violetPlayerMarkerIsAlsoLocated() {
        val result = MinimapFrameAnalyzer().analyze(
            syntheticDungeonFrame(1220, 2712, markerColor = Triple(180, 80, 210)),
        )
        assertNotNull("Violet player marker should be located", result.playerCell)
    }

    @Test
    fun normalizedGridHasSameGeometryAtBothSupportedCaptureResolutions() {
        val analyzer = MinimapFrameAnalyzer()
        val native = analyzer.analyze(syntheticDungeonFrame(1220, 2712))
        val scaled = analyzer.analyze(syntheticDungeonFrame(691, 1536))
        assertEquals(60, native.grid.width)
        assertEquals(65, native.grid.height)
        assertEquals(native.grid.width, scaled.grid.width)
        assertEquals(native.grid.height, scaled.grid.height)
        assertNotNull(native.playerCell)
        assertNotNull(scaled.playerCell)
        assertTrue(kotlin.math.abs(requireNotNull(native.playerCell).x - requireNotNull(scaled.playerCell).x) <= 1)
        assertTrue(kotlin.math.abs(requireNotNull(native.playerCell).y - requireNotNull(scaled.playerCell).y) <= 1)
    }

    @Test
    fun oneCellWallRemainsUnknownAndIsNeverPromotedToWalkable() {
        val result = MinimapFrameAnalyzer().analyze(syntheticDungeonFrame(1220, 2712, withWall = true))
        assertTrue(result.grid.isTraversable(GridPoint(20, 30), 0.85f))
        assertTrue(result.grid.isTraversable(GridPoint(40, 30), 0.85f))
        assertFalse("A thin wall must remain non-traversable", result.grid.isTraversable(GridPoint(30, 30), 0.85f))
    }


    @Test
    fun analyzerSkipsDeferredUnknownTerminalWithoutChangingItsCellClass() {
        val frame = syntheticDungeonFrame(1220, 2712)
        val analyzer = MinimapFrameAnalyzer()
        val initial = analyzer.analyze(frame)
        val deferred = requireNotNull(initial.routeProposal?.minimapDestination)

        val replanned = analyzer.analyze(
            frame = frame,
            deferredMinimapDestinations = setOf(deferred),
        )

        assertTrue(replanned.routeProposal?.minimapDestination != deferred)
        assertEquals(MinimapCellClass.UNKNOWN, replanned.grid.classAt(deferred))
    }


    @Test
    fun elongatedGoldPassageBarCannotReplaceTheCompactPlayerMarker() {
        val base = syntheticDungeonFrame(1220, 2712)
        val withPassageBar = addGoldComponent(base, 175, 2080, 199, 2086)

        val result = MinimapFrameAnalyzer().analyze(withPassageBar)

        assertEquals(GridPoint(22, 22), result.playerCell)
        assertEquals(1, result.playerMarkerCandidateCount)
        assertEquals(false, result.playerMarkerAmbiguous)
    }


    @Test
    fun goldCompassOnTopMinimapBorderDoesNotCompeteWithPlayerMarker() {
        val base = syntheticDungeonFrame(1220, 2712)
        val withCompass = addGoldComponent(base, 170, 1992, 176, 1998)

        val result = MinimapFrameAnalyzer().analyze(withCompass)

        assertEquals(GridPoint(22, 22), result.playerCell)
        assertEquals(1, result.playerMarkerCandidateCount)
        assertFalse(result.playerMarkerAmbiguous)
    }

    @Test
    fun twoEquallyPlausibleGoldGlyphsDoNotProduceAnArbitraryPlayerPosition() {
        val base = syntheticDungeonFrame(1220, 2712)
        val ambiguous = addGoldComponent(base, 180, 2080, 186, 2086)

        val result = MinimapFrameAnalyzer().analyze(ambiguous)

        assertNull("Ambiguous minimap glyphs must not authorize movement", result.playerCell)
        assertNull(result.routeProposal)
        assertEquals(2, result.playerMarkerCandidateCount)
        assertEquals(true, result.playerMarkerAmbiguous)
    }

    private fun addGoldComponent(
        frame: ScreenFrame,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ): ScreenFrame {
        val pixels = frame.pixels.copyOf()
        for (y in top until bottom) for (x in left until right) {
            val offset = (y * frame.width + x) * ScreenFrame.BYTES_PER_PIXEL
            pixels[offset] = 240.toByte()
            pixels[offset + 1] = 220.toByte()
            pixels[offset + 2] = 160.toByte()
        }
        return ScreenFrame(frame.width, frame.height, frame.capturedAtMillis, pixels)
    }

    private fun syntheticDungeonFrame(
        width: Int,
        height: Int,
        withWall: Boolean = false,
        markerColor: Triple<Int, Int, Int> = Triple(240, 220, 160),
    ): ScreenFrame {
        val pixels = ByteArray(width * height * ScreenFrame.BYTES_PER_PIXEL)
        for (offset in 3 until pixels.size step 4) pixels[offset] = 0xFF.toByte()
        fun px(value: Int, sourceSize: Int, targetSize: Int) = (value.toFloat() / sourceSize * targetSize).toInt()
        for (y in px(2020, 2712, height) until px(2180, 2712, height)) {
            for (x in px(90, 1220, width) until px(230, 1220, width)) {
                val offset = (y * width + x) * 4
                pixels[offset] = 100
                pixels[offset + 1] = 85
                pixels[offset + 2] = 57
            }
        }
        if (withWall) {
            val wallX = px(180, 1220, width)
            for (y in px(2020, 2712, height) until px(2180, 2712, height)) {
                for (x in wallX until wallX + px(4, 1220, width).coerceAtLeast(1)) {
                    val offset = (y * width + x) * 4
                    pixels[offset] = 0
                    pixels[offset + 1] = 0
                    pixels[offset + 2] = 0
                }
            }
        }
        for (y in px(2080, 2712, height) until px(2086, 2712, height)) {
            for (x in px(145, 1220, width) until px(151, 1220, width)) {
                val offset = (y * width + x) * 4
                pixels[offset] = markerColor.first.toByte()
                pixels[offset + 1] = markerColor.second.toByte()
                pixels[offset + 2] = markerColor.third.toByte()
            }
        }
        return ScreenFrame(width, height, 1_000L, pixels)
    }
}
