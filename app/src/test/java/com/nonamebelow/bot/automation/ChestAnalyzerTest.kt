package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChestAnalyzerTest {
    private val analyzer = ChestAnalyzer()

    @Test
    fun allThreeRealWorldChestReferencesProduceDetections() {
        for (index in 0..2) {
            val detections = analyzer.analyze(loadFrame("chest-reference-$index"))
            assertTrue("chest reference $index produced no detection: $detections", detections.isNotEmpty())
            assertTrue(
                "chest reference $index produced no high-confidence match: $detections",
                detections.any { it.confidence >= 0.88f },
            )
        }
    }

    @Test
    fun rewardDialogsDoNotBecomeWorldChestCandidates() {
        for (index in 0..2) {
            assertTrue(
                "reward modal $index was misclassified as a world chest",
                analyzer.analyze(loadFrame("reward-reference-$index")).isEmpty(),
            )
        }
    }

    @Test
    fun chestBecomesGraphNodeOnlyAfterTwoIndependentFrames() {
        val firstFrame = loadFrame("chest-reference-0")
        val graph = FloorSemanticGraph(77L)
        val first = analyzer.semanticObservations(firstFrame, 77L)
            .first { it.evidence.state == SemanticEvidenceState.CONFIRMED }
        assertEquals(null, graph.observe(first))
        assertTrue(graph.snapshot().nodes.isEmpty())

        val secondFrame = firstFrame.copy(capturedAtMillis = firstFrame.capturedAtMillis + 1L)
        val second = analyzer.semanticObservations(secondFrame, 77L)
            .first { it.associationKey == first.associationKey }
        val node = graph.observe(second)
        assertTrue(node != null)
        assertEquals(SemanticNodeKind.CHEST, node!!.kind)
        assertEquals(2, node.evidence.map { it.sourceFrameId }.distinct().size)
    }

    private fun loadFrame(stem: String): ScreenFrame {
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
            ScreenFrame(width, height, 2_000L, pixels)
        }
    }
}
