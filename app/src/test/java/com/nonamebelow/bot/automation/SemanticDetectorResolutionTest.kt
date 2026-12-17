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
        val source = loadFrame("door-reference-5")
        val expectedCenters = listOf(
            144f / source.width to 1282f / source.height,
            960f / source.width to 1234f / source.height,
        )
        val resized = resize(source, width = 691, height = 1536)
        val actual = DoorPassageAnalyzer().analyze(resized)
            .filter { it.state == DoorPassageState.CLOSED_DOOR }

        assertTrue("scaled detector must retain both independent side doors: $actual", actual.size >= 2)
        expectedCenters.forEachIndexed { index, expected ->
            val corresponding = actual.minBy { candidate ->
                abs(candidate.bounds.centerX - expected.first) +
                    abs(candidate.bounds.centerY - expected.second)
            }
            assertTrue(
                "side door $index X geometry drifted after scaling: expected=${expected.first} actual=$corresponding allScaledDetections=$actual",
                abs(expected.first - corresponding.bounds.centerX) <= 0.025f,
            )
            assertTrue(
                "side door $index Y geometry drifted after scaling: expected=${expected.second} actual=$corresponding allScaledDetections=$actual",
                abs(expected.second - corresponding.bounds.centerY) <= 0.025f,
            )
        }
    }

    @Test
    fun highPassStructureKeepsThirdNorthDoorUnderLocalizedWarmSpotlight() {
        val source = loadFrame("door-reference-2")
        val illuminated = applyWarmSpotlights(source, listOf(742 to 967))
        val detections = DoorPassageAnalyzer().analyze(illuminated)
            .filter { it.state == DoorPassageState.CLOSED_DOOR }
        assertTrue(
            "door-reference-2 must remain localized under a warm spotlight: $detections",
            detections.any {
                abs(it.bounds.centerX - 742f / source.width) <= 0.025f &&
                    abs(it.bounds.centerY - 967f / source.height) <= 0.025f
            },
        )
    }

    @Test
    fun defaultScanGridCanStillSeeSpotlightedDoorBelowTheActionCandidateFloor() {
        val source = loadFrame("door-reference-2")
        val illuminated = applyWarmSpotlights(source, listOf(742 to 967))
        val detections = DoorPassageAnalyzer(
            scanStep = 16,
            candidateScoreThreshold = 0.70f,
            confirmedScoreThreshold = 0.81f,
        ).analyze(illuminated)

        assertTrue(
            "coarse-grid near-miss should retain the annotated door for local refinement: $detections",
            detections.any {
                abs(it.bounds.centerX - 742f / source.width) <= 0.025f &&
                    abs(it.bounds.centerY - 967f / source.height) <= 0.025f
            },
        )
    }

    @Test
    fun halfSampleScanStepCanRecoverSpotlightedNorthDoor() {
        val source = loadFrame("door-reference-2")
        val illuminated = applyWarmSpotlights(source, listOf(742 to 967))
        val detections = DoorPassageAnalyzer(scanStep = 8).analyze(illuminated)
            .filter { it.state == DoorPassageState.CLOSED_DOOR }

        assertTrue(
            "half-sample scan must localize door-reference-2 under a warm spotlight: $detections",
            detections.any {
                abs(it.bounds.centerX - 742f / source.width) <= 0.025f &&
                    abs(it.bounds.centerY - 967f / source.height) <= 0.025f
            },
        )
    }

    @Test
    fun ordinaryDoorTemplatesRemainRecognizableUnderLocalizedWarmSpotlights() {
        data class DoorRegion(val index: Int, val left: Int, val top: Int, val right: Int, val bottom: Int)
        // The detector may find the distinctive wooden panel inside a larger arch ROI;
        // validate that the detection remains inside the annotated door region.
        val samples = listOf(
            DoorRegion(0, 548, 735, 748, 980),
            DoorRegion(1, 520, 970, 720, 1225),
            DoorRegion(2, 640, 845, 845, 1090),
            DoorRegion(3, 735, 1220, 930, 1470),
            DoorRegion(4, 520, 1215, 720, 1480),
        )
        samples.forEach { door ->
            val source = loadFrame("door-reference-${door.index}")
            val centerX = (door.left + door.right) / 2
            val centerY = (door.top + door.bottom) / 2
            val illuminated = applyWarmSpotlights(source, listOf(centerX to centerY))
            val marginX = 0.02f
            val marginY = 0.02f
            val detections = DoorPassageAnalyzer().analyze(illuminated)
                .filter { it.state == DoorPassageState.CLOSED_DOOR }
            val detectedInsideReference = detections.firstOrNull { detection ->
                detection.bounds.centerX >= door.left.toFloat() / source.width - marginX &&
                    detection.bounds.centerX <= door.right.toFloat() / source.width + marginX &&
                    detection.bounds.centerY >= door.top.toFloat() / source.height - marginY &&
                    detection.bounds.centerY <= door.bottom.toFloat() / source.height + marginY
            }

            assertTrue(
                "ordinary door ${door.index} was lost under a localized warm spotlight; detections=$detections",
                detectedInsideReference != null,
            )
        }
    }

    @Test
    fun warmSpotlightOnPlainWallDoesNotCreateAnOrdinaryDoor() {
        val source = loadFrame("door-reference-1")
        // The upper wall is not a doorway. A bright warm patch must not be treated
        // as a door merely because its luminance resembles the wooden door template.
        val illuminated = applyWarmSpotlights(source, listOf(610 to 620), strength = 105, radius = 65f)
        val detections = DoorPassageAnalyzer().analyze(illuminated)
            .filter { it.state == DoorPassageState.CLOSED_DOOR }

        assertTrue(
            "plain illuminated wall must not become an actionable door: $detections",
            detections.none {
                abs(it.bounds.centerX - 610f / source.width) <= 0.035f &&
                    abs(it.bounds.centerY - 620f / source.height) <= 0.035f
            },
        )
    }

    @Test
    fun bothSideDoorsRemainDistinctWhenBothAreWarmlyIlluminated() {
        val source = loadFrame("door-reference-5")
        val illuminated = applyWarmSpotlights(source, listOf(144 to 1282, 960 to 1234))
        val detections = DoorPassageAnalyzer().analyze(illuminated)
            .filter { it.state == DoorPassageState.CLOSED_DOOR }

        assertTrue("west side door was lost under a spotlight: $detections", detections.any {
            abs(it.bounds.centerX - 144f / source.width) <= 0.025f &&
                abs(it.bounds.centerY - 1282f / source.height) <= 0.025f
        })
        assertTrue("east side door was lost under a spotlight: $detections", detections.any {
            abs(it.bounds.centerX - 960f / source.width) <= 0.025f &&
                abs(it.bounds.centerY - 1234f / source.height) <= 0.025f
        })
    }

    @Test
    fun keyRequiredDoorRemainsLockedUnderStrongWarmSpotlight() {
        val source = loadFrame("door-reference-6")
        val illuminated = applyWarmSpotlights(source, listOf(624 to 1602), strength = 105, radius = 60f)
        val detections = DoorPassageAnalyzer().analyze(illuminated)

        assertTrue("key lock symbol must still be recognized under warm light: $detections",
            detections.any { it.state == DoorPassageState.KEY_LOCKED_DOOR })
        assertTrue("lit key-locked door must not be exposed as an ordinary door: $detections",
            detections.none { it.state == DoorPassageState.CLOSED_DOOR })
    }

    @Test
    fun brightDoorReferenceKeepsNormalizedGeometryAtHalfResolution() {
        val reference = loadFrame("door-reference-7")
        val expected = DoorPassageAnalyzer().analyze(reference)
            .first { it.state == DoorPassageState.CLOSED_DOOR && it.templateId == "closed-east-lit" }
        val resized = resize(reference, width = 610, height = 1356)
        val actual = DoorPassageAnalyzer().analyze(resized)
            .firstOrNull { it.state == DoorPassageState.CLOSED_DOOR && it.templateId == "closed-east-lit" }

        assertTrue("bright side door disappeared at half resolution", actual != null)
        assertTrue("bright side door X drifted after scaling",
            abs(expected.bounds.centerX - actual!!.bounds.centerX) <= 0.025f)
        assertTrue("bright side door Y drifted after scaling",
            abs(expected.bounds.centerY - actual.bounds.centerY) <= 0.025f)
    }

    @Test
    fun bothSideDoorsRemainDistinctUnderWarmSpotlightsAt691x1536() {
        val source = loadFrame("door-reference-5")
        val illuminated = applyWarmSpotlights(source, listOf(144 to 1282, 960 to 1234))
        val resized = resize(illuminated, width = 691, height = 1536)
        val detections = DoorPassageAnalyzer().analyze(resized)
            .filter { it.state == DoorPassageState.CLOSED_DOOR }

        assertTrue("west side door must survive illumination and scaling: $detections", detections.any {
            abs(it.bounds.centerX - 144f / source.width) <= 0.03f &&
                abs(it.bounds.centerY - 1282f / source.height) <= 0.03f
        })
        assertTrue("east side door must survive illumination and scaling: $detections", detections.any {
            abs(it.bounds.centerX - 960f / source.width) <= 0.03f &&
                abs(it.bounds.centerY - 1234f / source.height) <= 0.03f
        })
    }

    private fun applyWarmSpotlights(
        source: ScreenFrame,
        centers: List<Pair<Int, Int>>,
        strength: Int = 85,
        radius: Float = 65f,
    ): ScreenFrame {
        val pixels = source.pixels.copyOf()
        // A Gaussian spotlight contributes less than 0.5 intensity beyond 4.5 radii
        // for the strengths used below. Pixels outside this clipped union are unchanged.
        val reach = (radius * 4.5f).toInt()
        val left = centers.minOf { it.first - reach }.coerceAtLeast(0)
        val top = centers.minOf { it.second - reach }.coerceAtLeast(0)
        val right = centers.maxOf { it.first + reach }.coerceAtMost(source.width - 1)
        val bottom = centers.maxOf { it.second + reach }.coerceAtMost(source.height - 1)
        for (y in top..bottom) {
            for (x in left..right) {
                var intensity = 0f
                centers.forEach { (centerX, centerY) ->
                    val dx = (x - centerX).toFloat()
                    val dy = (y - centerY).toFloat()
                    val distanceSquared = dx * dx + dy * dy
                    val exponent = -distanceSquared.toDouble() / (2.0 * radius * radius)
                    val spot = (strength * kotlin.math.exp(exponent)).toFloat()
                    intensity = maxOf(intensity, spot)
                }
                if (intensity <= 0.5f) continue
                val offset = (y * source.width + x) * ScreenFrame.BYTES_PER_PIXEL
                val red = (pixels[offset].toInt() and 0xFF) + intensity.toInt()
                val green = (pixels[offset + 1].toInt() and 0xFF) + (intensity * 0.78f).toInt()
                val blue = (pixels[offset + 2].toInt() and 0xFF) + (intensity * 0.38f).toInt()
                pixels[offset] = red.coerceAtMost(255).toByte()
                pixels[offset + 1] = green.coerceAtMost(255).toByte()
                pixels[offset + 2] = blue.coerceAtMost(255).toByte()
            }
        }
        return source.copy(capturedAtMillis = source.capturedAtMillis + 20L, pixels = pixels)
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
