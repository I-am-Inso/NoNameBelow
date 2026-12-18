package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Validates the existing minimap detector against the real 1220x2712 dungeon references.
 * Expected cells are manually annotated from the gold player marker in each minimap.
 * Fixtures are generated as cropped/full RGBA data on the JVM test classpath, never in the APK.
 */
class MinimapRealScreenshotValidationTest {
    @Test
    fun realDungeonFramesLocateTheAnnotatedPlayerMarkerAndReachableFrontiers() {
        val references = listOf(
            ExpectedPlayer("door-top", 0, GridPoint(42, 29)),
            ExpectedPlayer("door-top-2", 1, GridPoint(51, 25)),
            ExpectedPlayer("door-top-3", 2, GridPoint(36, 14)),
            ExpectedPlayer("door-bottom", 3, GridPoint(18, 10)),
            ExpectedPlayer("door-bottom-2", 4, GridPoint(28, 25)),
            ExpectedPlayer("door-side-pair", 5, GridPoint(30, 42)),
            ExpectedPlayer("door-key-locked", 6, GridPoint(30, 19)),
            ExpectedPlayer("chest-top", 7, GridPoint(15, 10)),
            ExpectedPlayer("chest-left", 8, GridPoint(13, 29)),
            ExpectedPlayer("chest-right", 9, GridPoint(28, 36)),
        )
        val analyzer = MinimapFrameAnalyzer(collectMarkerDiagnostics = true)
        val report = mutableListOf<String>()
        val failures = mutableListOf<String>()

        references.forEach { reference ->
            val analysis = analyzer.analyze(loadFrameFixture("minimap-reference-" + reference.index))
            val player = analysis.playerCell
            val route = analysis.routeProposal
            report += reference.name + ": player=" + player +
                ", expected=" + reference.player +
                ", confidence=" + analysis.playerConfidence +
                ", markerCandidates=" + analysis.playerMarkerCandidateCount +
                ", markerAmbiguous=" + analysis.playerMarkerAmbiguous +
                ", markerDetails=" + analysis.playerMarkerCandidateDiagnostics.joinToString(";") +
                ", markerPixels=" + analysis.playerMarkerPixelCount +
                ", markerRejected=" + analysis.playerMarkerRejectedDiagnostics.joinToString(";") +
                ", walkable=" + analysis.walkableCellCount +
                ", routeLength=" + (route?.path?.size ?: 0)

            if (player == null) {
                failures += reference.name + ": player marker missing"
            } else {
                if (abs(player.x - reference.player.x) > PLAYER_CELL_TOLERANCE ||
                    abs(player.y - reference.player.y) > PLAYER_CELL_TOLERANCE
                ) {
                    failures += reference.name + ": detected " + player +
                        " differs from annotated " + reference.player
                }
                if (!analysis.grid.isTraversable(player, MinimapFrameAnalyzer.MINIMUM_GRID_CONFIDENCE)) {
                    failures += reference.name + ": player cell is not confirmed WALKABLE"
                }
            }
            if (analysis.walkableCellCount < MINIMUM_WALKABLE_CELLS) {
                failures += reference.name + ": only " + analysis.walkableCellCount + " WALKABLE cells"
            }
            if (route == null || route.path.size < 2) {
                failures += reference.name + ": no reachable frontier route"
            } else {
                if (player != null && route.path.first() != player) {
                    failures += reference.name + ": route does not start at the detected player cell"
                }
                val knownRoute = if (route.minimapDestination != null) route.path.dropLast(1) else route.path
                if (knownRoute.any {
                        !analysis.grid.isTraversable(it, MinimapFrameAnalyzer.MINIMUM_GRID_CONFIDENCE)
                    }
                ) {
                    failures += reference.name + ": known route contains a non-WALKABLE cell"
                }
                if (route.minimapDestination != null) {
                    val destination = route.minimapDestination
                    if (route.path.lastOrNull() != destination ||
                        analysis.grid.classAt(destination) != MinimapCellClass.UNKNOWN
                    ) {
                        failures += reference.name + ": minimap terminal is not exactly one UNKNOWN cell"
                    }
                    if (route.frontierCell != knownRoute.lastOrNull()) {
                        failures += reference.name + ": terminal is not attached to the last known frontier"
                    }
                    val anchor = route.corridorAnchorCell
                    val expectedAnchor = if (route.path.size == 2) null else route.path[route.path.lastIndex - 2]
                    if (route.path.size == 2 && (anchor == null ||
                            !analysis.grid.isTraversable(anchor, MinimapFrameAnalyzer.MINIMUM_GRID_CONFIDENCE))
                    ) {
                        failures += reference.name + ": current-frontier terminal has no confirmed opposite anchor"
                    }
                    if (expectedAnchor != null && (anchor != expectedAnchor ||
                            !analysis.grid.isTraversable(expectedAnchor, MinimapFrameAnalyzer.MINIMUM_GRID_CONFIDENCE))
                    ) {
                        failures += reference.name + ": corridor terminal lacks its previous confirmed route cell"
                    }
                }
            }
        }

        assertTrue(
            "Real minimap results:\\n" + report.joinToString("\\n") +
                "\\nFailures:\\n" + failures.joinToString("\\n"),
            failures.isEmpty(),
        )
    }

    @Test
    fun treasureRewardModalsNeverProduceFloorNavigation() = runBlocking {
        for (index in 0 until REWARD_REFERENCE_COUNT) {
            val frame = loadFrameFixture("reward-reference-" + index)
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
            assertTrue(
                "reward modal " + index + " leaked world-object semantic observations",
                observation.semanticObservations.isEmpty(),
            )
        }
    }

    private fun loadFrameFixture(resourceStem: String): ScreenFrame {
        val encoded = requireNotNull(
            javaClass.getResourceAsStream("/" + resourceStem + ".rgba.gz.b64"),
        ).bufferedReader().use { it.readText() }
        val compressed = Base64.getDecoder().decode(encoded)
        return DataInputStream(GZIPInputStream(ByteArrayInputStream(compressed))).use { data ->
            val width = data.readInt()
            val height = data.readInt()
            val left = data.readInt()
            val top = data.readInt()
            val cropWidth = data.readInt()
            val cropHeight = data.readInt()
            val pixels = opaqueBlackFrame(width, height)
            for (y in 0 until cropHeight) for (x in 0 until cropWidth) {
                val offset = ((top + y) * width + left + x) * ScreenFrame.BYTES_PER_PIXEL
                pixels[offset] = data.readUnsignedByte().toByte()
                pixels[offset + 1] = data.readUnsignedByte().toByte()
                pixels[offset + 2] = data.readUnsignedByte().toByte()
                pixels[offset + 3] = data.readUnsignedByte().toByte()
            }
            ScreenFrame(width, height, FIXTURE_TIMESTAMP, pixels)
        }
    }

    private fun opaqueBlackFrame(width: Int, height: Int): ByteArray {
        val pixels = ByteArray(width * height * ScreenFrame.BYTES_PER_PIXEL)
        for (offset in 3 until pixels.size step ScreenFrame.BYTES_PER_PIXEL) {
            pixels[offset] = 0xFF.toByte()
        }
        return pixels
    }

    private data class ExpectedPlayer(
        val name: String,
        val index: Int,
        val player: GridPoint,
    )

    private companion object {
        const val PLAYER_CELL_TOLERANCE = 4
        const val MINIMUM_WALKABLE_CELLS = 12
        const val REWARD_REFERENCE_COUNT = 3
        const val FIXTURE_TIMESTAMP = 1_000L
    }
}
