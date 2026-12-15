package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import java.util.Properties
import javax.imageio.ImageIO
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Validates the existing minimap detector against the real 1220x2712 dungeon references.
 * Expected cells are manually annotated from the bright gold player marker in each minimap.
 * Only cropped minimap PNGs and three modal negatives are generated under the JVM test source set.
 */
class MinimapRealScreenshotValidationTest {
    @Test
    fun realDungeonFramesLocateTheAnnotatedPlayerMarkerAndReachableFrontiers() {
        val references = listOf(
            ExpectedPlayer("door-top", 0, GridPoint(46, 43)),
            ExpectedPlayer("door-top-2", 1, GridPoint(55, 27)),
            ExpectedPlayer("door-top-3", 2, GridPoint(40, 25)),
            ExpectedPlayer("door-bottom", 3, GridPoint(13, 23)),
            ExpectedPlayer("door-bottom-2", 4, GridPoint(31, 38)),
            ExpectedPlayer("door-side-pair", 5, GridPoint(33, 54)),
            ExpectedPlayer("door-key-locked", 6, GridPoint(35, 32)),
            ExpectedPlayer("chest-top", 7, GridPoint(17, 28)),
            ExpectedPlayer("chest-left", 8, GridPoint(12, 42)),
            ExpectedPlayer("chest-right", 9, GridPoint(33, 48)),
        )
        val analyzer = MinimapFrameAnalyzer()

        references.forEach { reference ->
            val analysis = analyzer.analyze(loadMinimapFrame(reference.index))
            assertNotNull(
                reference.name + ": player marker missing; walkable=" + analysis.walkableCellCount,
                analysis.playerCell,
            )
            val player = requireNotNull(analysis.playerCell)
            assertTrue(
                reference.name + ": detected player " + player + " differs from annotated " + reference.player,
                abs(player.x - reference.player.x) <= PLAYER_CELL_TOLERANCE &&
                    abs(player.y - reference.player.y) <= PLAYER_CELL_TOLERANCE,
            )
            assertTrue(
                reference.name + ": player cell is not confirmed WALKABLE",
                analysis.grid.isTraversable(player, MinimapFrameAnalyzer.MINIMUM_GRID_CONFIDENCE),
            )
            assertTrue(
                reference.name + ": only " + analysis.walkableCellCount + " WALKABLE cells",
                analysis.walkableCellCount >= MINIMUM_WALKABLE_CELLS,
            )
            assertTrue(
                reference.name + ": no reachable frontier route",
                analysis.routeProposal != null && analysis.routeProposal.path.size >= 2,
            )
            assertEquals(player, requireNotNull(analysis.routeProposal).path.first())
            assertTrue(
                reference.name + ": route contains a non-WALKABLE cell",
                analysis.routeProposal.path.all {
                    analysis.grid.isTraversable(it, MinimapFrameAnalyzer.MINIMUM_GRID_CONFIDENCE)
                },
            )
        }
    }

    @Test
    fun treasureRewardModalsNeverProduceFloorNavigation() = runBlocking {
        for (index in 0 until REWARD_REFERENCE_COUNT) {
            val frame = loadRewardFrame(index)
            val observation = DungeonScreenRecognizer().recognize(frame)
            assertNotEquals(
                "reward modal " + index + " was incorrectly recognized as FLOOR_MAP",
                GameState.FLOOR_MAP,
                observation.state,
            )
            assertNull(
                "reward modal " + index + " produced a navigation proposal",
                observation.navigationProposal,
            )
        }
    }

    private fun loadMinimapFrame(index: Int): ScreenFrame {
        val crop = ImageIO.read(
            requireNotNull(javaClass.getResourceAsStream("/minimap-reference-" + index + ".png")),
        )
        val properties = Properties().apply {
            requireNotNull(javaClass.getResourceAsStream("/minimap-reference-" + index + ".properties")).use {
                load(it)
            }
        }
        val width = properties.getProperty("frameWidth").toInt()
        val height = properties.getProperty("frameHeight").toInt()
        val left = properties.getProperty("left").toInt()
        val top = properties.getProperty("top").toInt()
        val pixels = opaqueBlackFrame(width, height)
        copyImageIntoFrame(crop, pixels, width, left, top)
        return ScreenFrame(width, height, 1_000L + index, pixels)
    }

    private fun loadRewardFrame(index: Int): ScreenFrame {
        val image = ImageIO.read(
            requireNotNull(javaClass.getResourceAsStream("/reward-reference-" + index + ".jpg")),
        )
        val width = image.width
        val height = image.height
        val pixels = ByteArray(width * height * ScreenFrame.BYTES_PER_PIXEL)
        copyImageIntoFrame(image, pixels, width, 0, 0)
        return ScreenFrame(width, height, 2_000L + index, pixels)
    }

    private fun opaqueBlackFrame(width: Int, height: Int): ByteArray {
        val pixels = ByteArray(width * height * ScreenFrame.BYTES_PER_PIXEL)
        for (offset in 3 until pixels.size step ScreenFrame.BYTES_PER_PIXEL) {
            pixels[offset] = 0xFF.toByte()
        }
        return pixels
    }

    private fun copyImageIntoFrame(
        image: java.awt.image.BufferedImage,
        pixels: ByteArray,
        frameWidth: Int,
        left: Int,
        top: Int,
    ) {
        for (y in 0 until image.height) for (x in 0 until image.width) {
            val argb = image.getRGB(x, y)
            val offset = ((top + y) * frameWidth + left + x) * ScreenFrame.BYTES_PER_PIXEL
            pixels[offset] = ((argb ushr 16) and 0xFF).toByte()
            pixels[offset + 1] = ((argb ushr 8) and 0xFF).toByte()
            pixels[offset + 2] = (argb and 0xFF).toByte()
            pixels[offset + 3] = ((argb ushr 24) and 0xFF).toByte()
        }
    }

    private data class ExpectedPlayer(
        val name: String,
        val index: Int,
        val player: GridPoint,
    )

    private companion object {
        const val PLAYER_CELL_TOLERANCE = 7
        const val MINIMUM_WALKABLE_CELLS = 12
        const val REWARD_REFERENCE_COUNT = 3
    }
}
