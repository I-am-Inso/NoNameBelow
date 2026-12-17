package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.util.Base64
import java.util.zip.GZIPInputStream

class SemanticDetectorResolutionTest {
    @Test
    fun chestDetectionKeepsNormalizedGeometryAtHalfReferenceResolution() {
        val reference = loadFrame("chest-reference-0")
        val expected = ChestAnalyzer().analyze(reference).maxBy { it.confidence }
        val resized = resize(reference, width = 610, height = 1356)
        val actual = ChestAnalyzer().analyze(resized).maxByOrNull { it.confidence }

        assertTrue("chest detector lost the object at half resolution", actual != null && actual.confidence >= 0.88f)
        assertTrue("chest X changed after resolution scaling", abs(expected.bounds.centerX - actual!!.bounds.centerX) <= 0.02f)
        assertTrue("chest Y changed after resolution scaling", abs(expected.bounds.centerY - actual.bounds.centerY) <= 0.02f)
    }

    @Test
    fun doorDetectionKeepsNormalizedGeometryAtHalfReferenceResolution() {
        val reference = loadFrame("door-reference-0")
        val expected = DoorPassageAnalyzer().analyze(reference)
            .first { it.state == DoorPassageState.CLOSED_DOOR }
        val resized = resize(reference, width = 610, height = 1356)
        val actual = DoorPassageAnalyzer().analyze(resized)
            .firstOrNull { it.state == DoorPassageState.CLOSED_DOOR }

        assertTrue("door detector lost the object at half resolution", actual != null)
        assertTrue("door X changed after resolution scaling", abs(expected.bounds.centerX - actual!!.bounds.centerX) <= 0.02f)
        assertTrue("door Y changed after resolution scaling", abs(expected.bounds.centerY - actual.bounds.centerY) <= 0.02f)
    }

    @Test
    fun bothSideDoorsKeepIndependentNormalizedGeometryOn691x1536Capture() {
        val reference = loadFrame("door-reference-5")
        val expected = DoorPassageAnalyzer().analyze(reference)
            .filter { it.state == DoorPassageState.CLOSED_DOOR }
            .sortedBy { it.bounds.centerX }
        val resized = resize(reference, width = 691, height = 1536)
        val actual = DoorPassageAnalyzer().analyze(resized)
            .filter { it.state == DoorPassageState.CLOSED_DOOR }
            .sortedBy { it.bounds.centerX }

        assertTrue("reference must contain both independent side doors: $expected", expected.size >= 2)
        assertTrue("scaled detector must retain both side doors: $actual", actual.size >= 2)

        expected.take(2).forEachIndexed { index, referenceDoor ->
            val corresponding = actual.minBy { candidate ->
                abs(candidate.bounds.centerX - referenceDoor.bounds.centerX) +
                    abs(candidate.bounds.centerY - referenceDoor.bounds.centerY)
            }
            assertTrue(
                "side door $index X geometry drifted after scaling: reference=$referenceDoor actual=$corresponding",
                abs(referenceDoor.bounds.centerX - corresponding.bounds.centerX) <= 0.025f,
            )
            assertTrue(
                "side door $index Y geometry drifted after scaling: reference=$referenceDoor actual=$corresponding",
                abs(referenceDoor.bounds.centerY - corresponding.bounds.centerY) <= 0.025f,
            )
        }
    }

    @Test
    fun semanticDetectorsRejectUncalibratedFrameAspectRatio() {
        val source = loadFrame("chest-reference-0")
        val incompatible = resize(source, width = 610, height = 1450)

        assertTrue("chest detector must fail closed for an uncalibrated viewport", ChestAnalyzer().analyze(incompatible).isEmpty())
        assertTrue("door detector must fail closed for an uncalibrated viewport", DoorPassageAnalyzer().analyze(incompatible).isEmpty())
    }

    private fun resize(source: ScreenFrame, width: Int, height: Int): ScreenFrame {
        val pixels = ByteArray(width * height * ScreenFrame.BYTES_PER_PIXEL)
        for (y in 0 until height) {
            val sourceY = (y.toLong() * source.height / height).toInt().coerceIn(0, source.height - 1)
            for (x in 0 until width) {
                val sourceX = (x.toLong() * source.width / width).toInt().coerceIn(0, source.width - 1)
                val sourceOffset = (sourceY * source.width + sourceX) * ScreenFrame.BYTES_PER_PIXEL
                val targetOffset = (y * width + x) * ScreenFrame.BYTES_PER_PIXEL
                for (channel in 0 until ScreenFrame.BYTES_PER_PIXEL) {
                    pixels[targetOffset + channel] = source.pixels[sourceOffset + channel]
                }
            }
        }
        return ScreenFrame(width, height, source.capturedAtMillis + 10L, pixels)
    }

    private fun loadFrame(stem: String): ScreenFrame {
        val encoded = requireNotNull(javaClass.getResourceAsStream("/$stem.rgba.gz.b64"))
            .bufferedReader().use { it.readText() }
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
            ScreenFrame(width, height, 3_000L, pixels)
        }
    }
}
