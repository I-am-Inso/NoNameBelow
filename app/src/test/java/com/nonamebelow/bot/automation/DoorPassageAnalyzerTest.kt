package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DoorPassageAnalyzerTest {
    private val analyzer = DoorPassageAnalyzer()

    @Test
    fun allSixOrdinaryDoorReferencesProduceClosedDoorCandidates() {
        for (index in 0..5) {
            val detections = analyzer.analyze(loadFrame("door-reference-$index"))
            assertTrue(
                "door reference $index produced no closed-door candidate: $detections",
                detections.any { it.state == DoorPassageState.CLOSED_DOOR },
            )
        }
    }

    @Test
    fun sideDoorReferenceKeepsBothDoorsAsIndependentObjects() {
        val detections = analyzer.analyze(loadFrame("door-reference-5"))
        assertTrue(
            "both side doors must be localized independently: $detections",
            detections.count { it.state == DoorPassageState.CLOSED_DOOR } >= 2,
        )
    }

    @Test
    fun keySymbolProducesLockedDoorInsteadOfOrdinaryDoor() {
        val detections = analyzer.analyze(loadFrame("door-reference-6"))
        assertTrue(
            "gold lock symbol was not recognized: $detections",
            detections.any { it.state == DoorPassageState.KEY_LOCKED_DOOR },
        )
        assertFalse(
            "the locked door must not also be exposed as an ordinary interactable door: $detections",
            detections.any { it.state == DoorPassageState.CLOSED_DOOR },
        )
    }

    @Test
    fun thirdTopReferenceSeparatesClosedDoorFromOpenArchway() {
        val detections = analyzer.analyze(loadFrame("door-reference-2"))
        val closed = detections.filter { it.state == DoorPassageState.CLOSED_DOOR }
        val open = detections.filter { it.state == DoorPassageState.OPEN_PASSAGE }
        assertTrue("closed north door missing: $detections", closed.isNotEmpty())
        assertTrue("separate open archway missing: $detections", open.isNotEmpty())
        assertFalse(
            "the open lower-right archway must not be classified as a closed door",
            closed.any { it.bounds.centerX > 0.72f && it.bounds.centerY > 0.55f },
        )
    }

    @Test
    fun treasureRewardWindowsAreNotDungeonDoorsOrPassages() {
        for (index in 0 until 3) {
            assertTrue(
                "reward modal $index produced a world-object candidate",
                analyzer.analyze(loadFrame("reward-reference-$index")).isEmpty(),
            )
        }
    }

    @Test
    fun graphRequiresTwoIndependentFramesForTheSameDetectedDoor() {
        val firstFrame = loadFrame("door-reference-0")
        val first = analyzer.semanticObservations(firstFrame, floorSessionId = 41L)
            .first { it.kind == SemanticNodeKind.DOOR && it.evidence.state == SemanticEvidenceState.CONFIRMED }
        val graph = FloorSemanticGraph(41L)

        assertNull(graph.observe(first))
        assertEquals(0, graph.snapshot().nodes.size)

        val secondFrame = firstFrame.copy(capturedAtMillis = firstFrame.capturedAtMillis + 1L)
        val second = analyzer.semanticObservations(secondFrame, floorSessionId = 41L)
            .first { it.kind == SemanticNodeKind.DOOR && it.evidence.state == SemanticEvidenceState.CONFIRMED }
        val node = graph.observe(second)

        assertNotNull(node)
        assertEquals(2, node!!.evidence.map { it.sourceFrameId }.distinct().size)
    }

    @Test
    fun floorMapObservationCarriesSemanticEvidenceButNoAutomaticTapTarget() {
        val observation = kotlinx.coroutines.runBlocking {
            DungeonScreenRecognizer(doorPassageAnalyzer = analyzer)
                .recognize(loadFrame("door-reference-0"))
        }
        assertTrue(observation.targets.isEmpty())
        assertTrue(observation.semanticObservations.any { it.kind == SemanticNodeKind.DOOR && it.evidence.state == SemanticEvidenceState.CONFIRMED })
    }

    private fun loadFrame(stem: String): ScreenFrame {
        if (stem.startsWith("door-reference-")) {
            val image = ImageIO.read(requireNotNull(javaClass.getResourceAsStream("/$stem.jpg")))
            val pixels = ByteArray(image.width * image.height * ScreenFrame.BYTES_PER_PIXEL)
            for (y in 0 until image.height) for (x in 0 until image.width) {
                val argb = image.getRGB(x, y)
                val offset = (y * image.width + x) * ScreenFrame.BYTES_PER_PIXEL
                pixels[offset] = ((argb ushr 16) and 0xFF).toByte()
                pixels[offset + 1] = ((argb ushr 8) and 0xFF).toByte()
                pixels[offset + 2] = (argb and 0xFF).toByte()
                pixels[offset + 3] = ((argb ushr 24) and 0xFF).toByte()
            }
            return ScreenFrame(image.width, image.height, 1_000L, pixels)
        }

        val encoded = requireNotNull(
            javaClass.getResourceAsStream("/$stem.rgba.gz.b64"),
        ).bufferedReader().use { it.readText() }
        return DataInputStream(
            GZIPInputStream(ByteArrayInputStream(Base64.getDecoder().decode(encoded))),
        ).use { data ->
            val width = data.readInt()
            val height = data.readInt()
            val left = data.readInt()
            val top = data.readInt()
            val cropWidth = data.readInt()
            val cropHeight = data.readInt()
            val pixels = ByteArray(width * height * ScreenFrame.BYTES_PER_PIXEL)
            for (offset in 3 until pixels.size step ScreenFrame.BYTES_PER_PIXEL) {
                pixels[offset] = 0xFF.toByte()
            }
            for (y in 0 until cropHeight) for (x in 0 until cropWidth) {
                val offset = ((top + y) * width + left + x) * ScreenFrame.BYTES_PER_PIXEL
                pixels[offset] = data.readUnsignedByte().toByte()
                pixels[offset + 1] = data.readUnsignedByte().toByte()
                pixels[offset + 2] = data.readUnsignedByte().toByte()
                pixels[offset + 3] = data.readUnsignedByte().toByte()
            }
            ScreenFrame(width, height, 1_000L, pixels)
        }
    }
}
