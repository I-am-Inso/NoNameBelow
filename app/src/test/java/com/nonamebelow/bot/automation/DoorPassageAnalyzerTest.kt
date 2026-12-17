package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DoorPassageAnalyzerTest {
    private val analyzer = DoorPassageAnalyzer()

    @Test
    fun annotatedDoorAndPassageObjectsAreLocalizedInTheirOwnReferenceRegions() {
        val positives = loadAnnotations().filter {
            it.label == "CLOSED_DOOR" || it.label == "KEY_LOCKED_DOOR" || it.label == "OPEN_PASSAGE"
        }
        positives.groupBy { it.frameId }.forEach { (frameId, annotations) ->
            val remainingDetections = analyzer.analyze(loadFrame(frameId)).toMutableList()
            annotations.forEach { annotation ->
                val expectedState = when (annotation.label) {
                    "CLOSED_DOOR" -> DoorPassageState.CLOSED_DOOR
                    "KEY_LOCKED_DOOR" -> DoorPassageState.KEY_LOCKED_DOOR
                    else -> DoorPassageState.OPEN_PASSAGE
                }
                val toleranceX = maxOf(20f, (annotation.right - annotation.left) * 0.15f)
                val toleranceY = maxOf(20f, (annotation.bottom - annotation.top) * 0.15f)
                val matchingIndex = remainingDetections.indexOfFirst { detection ->
                    val centerX = detection.bounds.centerX * 1220f
                    val centerY = detection.bounds.centerY * 2712f
                    detection.state == expectedState &&
                        centerX in (annotation.left - toleranceX)..(annotation.right + toleranceX) &&
                        centerY in (annotation.top - toleranceY)..(annotation.bottom + toleranceY)
                }
                assertTrue(
                    "${annotation.id} (${annotation.label}) was not localized in its annotated source region; detections=$remainingDetections",
                    matchingIndex >= 0,
                )
                if (matchingIndex >= 0) remainingDetections.removeAt(matchingIndex)
            }
        }
    }

    @Test
    fun geometryCandidateGeneratorCoversEveryAnnotatedDoorAndPassageWithinBoundedBudget() {
        val generator = DoorwayCandidateGenerator()
        val positives = loadAnnotations().filter {
            it.label == "CLOSED_DOOR" || it.label == "KEY_LOCKED_DOOR" || it.label == "OPEN_PASSAGE"
        }
        positives.groupBy { it.frameId }.forEach { (frameId, annotations) ->
            val candidates = generator.generate(loadFrame(frameId))
            assertTrue(
                "$frameId exceeded the bounded candidate budget: ${candidates.size}",
                candidates.size <= DoorwayCandidateGenerator.MAX_CANDIDATES,
            )
            annotations.forEach { annotation ->
                val toleranceX = maxOf(20f, (annotation.right - annotation.left) * 0.15f)
                val toleranceY = maxOf(20f, (annotation.bottom - annotation.top) * 0.15f)
                val candidate = candidates.firstOrNull {
                    val centerX = it.bounds.centerX * 1220f
                    val centerY = it.bounds.centerY * 2712f
                    centerX in (annotation.left - toleranceX)..(annotation.right + toleranceX) &&
                        centerY in (annotation.top - toleranceY)..(annotation.bottom + toleranceY)
                }
                assertNotNull(
                    "no geometry candidate covers ${annotation.id} in $frameId; candidates=$candidates",
                    candidate,
                )
            }
            candidates.forEach { candidate ->
                assertTrue(candidate.bounds.left >= 0.02f && candidate.bounds.right <= 0.98f)
                assertTrue(candidate.bounds.top >= 0.15f && candidate.bounds.bottom <= 0.80f)
                assertTrue(candidate.geometryScore.isFinite() && candidate.geometryScore in 0f..1f)
            }
        }
    }

    @Test
    fun hardNegativeAndLockEmblemRegionsNeverBecomeOrdinaryDoorTargets() {
        val annotations = loadAnnotations().filter {
            it.label.endsWith("_NEGATIVE") || it.label == "LOCK_EMBLEM" || it.label == "OPEN_PASSAGE"
        }
        annotations.groupBy { it.frameId }.forEach { (frameId, frameAnnotations) ->
            val detections = analyzer.analyze(loadFrame(frameId))
            frameAnnotations.forEach { annotation ->
                val falseDoors = detections.filter {
                    it.state == DoorPassageState.CLOSED_DOOR &&
                        it.bounds.centerX * 1220f in annotation.left.toFloat()..annotation.right.toFloat() &&
                        it.bounds.centerY * 2712f in annotation.top.toFloat()..annotation.bottom.toFloat()
                }
                assertTrue(
                    "${annotation.id} (${annotation.label}) contains false ordinary-door targets: $falseDoors",
                    falseDoors.isEmpty(),
                )
            }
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
    fun brightSideDoorIsStillAnOrdinaryClosedDoorWithCurrentFrameTapPoint() {
        val frame = loadFrame("door-reference-7")
        val detection = analyzer.analyze(frame)
            .firstOrNull { it.state == DoorPassageState.CLOSED_DOOR && it.templateId == "closed-east-lit" }

        assertNotNull(
            "the bright east-side door must be recognized as a normal closed door: ${analyzer.analyze(frame)}",
            detection,
        )
        val observation = analyzer.semanticObservations(frame, floorSessionId = 41L)
            .firstOrNull {
                it.kind == SemanticNodeKind.DOOR &&
                    it.evidence.state == SemanticEvidenceState.CONFIRMED &&
                    it.targetPoint == com.nonamebelow.bot.platform.NormalizedPoint(
                        detection!!.bounds.centerX,
                        detection.bounds.centerY,
                    )
            }
        assertNotNull("a confirmed bright ordinary door must preserve its current-frame tap point", observation)
        assertEquals(
            com.nonamebelow.bot.platform.NormalizedPoint(detection!!.bounds.centerX, detection.bounds.centerY),
            observation!!.targetPoint,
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
        val lockedSemantic = analyzer.semanticObservations(loadFrame("door-reference-6"), floorSessionId = 41L)
            .first { it.kind == SemanticNodeKind.DOOR && it.evidence.state == SemanticEvidenceState.CONFIRMED }
        assertNull("a locked door must never receive an ordinary tap point", lockedSemantic.targetPoint)
    }

    @Test
    fun localizedWarmSpotlightPreservesOrdinaryDoorAndKeyLockClassification() {
        val ordinary = warmSpotlight(
            loadFrame("door-reference-7"),
            centerX = 776,
            centerY = 1334,
            radiusX = 48,
            radiusY = 72,
        )
        val ordinaryDetections = analyzer.analyze(ordinary)
        assertTrue(
            "localized warm illumination must not hide the ordinary side door: $ordinaryDetections",
            ordinaryDetections.any {
                it.state == DoorPassageState.CLOSED_DOOR && it.templateId == "closed-east-lit"
            },
        )

        val locked = warmSpotlight(
            loadFrame("door-reference-6"),
            centerX = 624,
            centerY = 1602,
            radiusX = 82,
            radiusY = 112,
        )
        val lockedDetections = analyzer.analyze(locked)
        assertTrue(
            "the key emblem must remain recognizable under a localized warm spotlight: $lockedDetections",
            lockedDetections.any { it.state == DoorPassageState.KEY_LOCKED_DOOR },
        )
        assertFalse(
            "a spotlighted key-locked door must never become an ordinary interactable door: $lockedDetections",
            lockedDetections.any { it.state == DoorPassageState.CLOSED_DOOR },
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
    fun closedDoorSemanticObservationPreservesItsCurrentFrameTapPoint() {
        val frame = loadFrame("door-reference-0")
        val detection = analyzer.analyze(frame).first { it.state == DoorPassageState.CLOSED_DOOR }
        val observation = analyzer.semanticObservations(frame, floorSessionId = 41L)
            .first { it.kind == SemanticNodeKind.DOOR && it.evidence.state == SemanticEvidenceState.CONFIRMED }

        assertEquals(
            com.nonamebelow.bot.platform.NormalizedPoint(detection.bounds.centerX, detection.bounds.centerY),
            observation.targetPoint,
        )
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
                .recognize(loadFrame("door-full-reference-0"))
        }
        assertTrue(observation.targets.isEmpty())
        assertTrue(observation.semanticObservations.any { it.kind == SemanticNodeKind.DOOR && it.evidence.state == SemanticEvidenceState.CONFIRMED })
    }

    @Test
    fun semanticAnalysisIsThrottledWithoutLosingTheNextIndependentObservation() {
        val recognizer = DungeonScreenRecognizer(doorPassageAnalyzer = analyzer)
        val frame = loadFrame("door-full-reference-0")

        val first = kotlinx.coroutines.runBlocking {
            recognizer.recognize(frame.copy(capturedAtMillis = 1_000L))
        }
        val tooSoon = kotlinx.coroutines.runBlocking {
            recognizer.recognize(frame.copy(capturedAtMillis = 1_200L))
        }
        val afterInterval = kotlinx.coroutines.runBlocking {
            recognizer.recognize(frame.copy(capturedAtMillis = 1_400L))
        }

        assertTrue(first.semanticObservations.any {
            it.kind == SemanticNodeKind.DOOR && it.evidence.state == SemanticEvidenceState.CONFIRMED
        })
        assertTrue("semantic analyzers must skip frames inside the 400ms interval", tooSoon.semanticObservations.isEmpty())
        assertTrue(afterInterval.semanticObservations.any {
            it.kind == SemanticNodeKind.DOOR && it.evidence.state == SemanticEvidenceState.CONFIRMED
        })
    }

    @Test
    fun chestAndRewardReferencesDoNotCreateDoorTargetsInsideTheirAnnotatedRegions() {
        val hardNegativeFrames = listOf(
            Triple("chest-reference-0", 568, 982 to (664 to 1062)),
            Triple("chest-reference-1", 328, 1350 to (416 to 1430)),
            Triple("chest-reference-2", 824, 1350 to (912 to 1430)),
        )
        hardNegativeFrames.forEach { (stem, left, geometry) ->
            val (top, rightBottom) = geometry
            val (right, bottom) = rightBottom
            val detections = analyzer.analyze(loadFrame(stem))
            assertFalse(
                "$stem chest ROI must not become a closed door: $detections",
                detections.any {
                    it.state == DoorPassageState.CLOSED_DOOR &&
                        it.bounds.centerX * 1220f in left.toFloat()..right.toFloat() &&
                        it.bounds.centerY * 2712f in top.toFloat()..bottom.toFloat()
                },
            )
        }
        for (index in 0..2) {
            val detections = analyzer.analyze(loadFrame("reward-reference-$index"))
            assertFalse(
                "reward modal $index must not create an actionable closed-door target: $detections",
                detections.any {
                    it.state == DoorPassageState.CLOSED_DOOR &&
                        it.bounds.centerX in 0.15f..0.85f &&
                        it.bounds.centerY in 0.15f..0.80f
                },
            )
        }
    }

    private fun warmSpotlight(
        frame: ScreenFrame,
        centerX: Int,
        centerY: Int,
        radiusX: Int,
        radiusY: Int,
    ): ScreenFrame {
        val pixels = frame.pixels.copyOf()
        val left = (centerX - radiusX).coerceAtLeast(0)
        val right = (centerX + radiusX).coerceAtMost(frame.width)
        val top = (centerY - radiusY).coerceAtLeast(0)
        val bottom = (centerY + radiusY).coerceAtMost(frame.height)
        for (y in top until bottom) {
            for (x in left until right) {
                val dx = (x - centerX).toFloat() / radiusX
                val dy = (y - centerY).toFloat() / radiusY
                val distance = kotlin.math.sqrt(dx * dx + dy * dy)
                val strength = (1f - distance).coerceAtLeast(0f)
                if (strength == 0f) continue
                val offset = (y * frame.width + x) * ScreenFrame.BYTES_PER_PIXEL
                pixels[offset] = (pixels[offset].toInt().and(0xFF) + (105f * strength).toInt())
                    .coerceAtMost(255).toByte()
                pixels[offset + 1] = (pixels[offset + 1].toInt().and(0xFF) + (62f * strength).toInt())
                    .coerceAtMost(255).toByte()
                pixels[offset + 2] = (pixels[offset + 2].toInt().and(0xFF) + (18f * strength).toInt())
                    .coerceAtMost(255).toByte()
            }
        }
        return frame.copy(pixels = pixels)
    }

    private data class DoorAnnotation(
        val frameId: String,
        val id: String,
        val label: String,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
    )

    private fun loadAnnotations(): List<DoorAnnotation> {
        val lines = requireNotNull(javaClass.getResourceAsStream("/door-annotations-v1.tsv"))
            .bufferedReader().use { it.readLines() }
        return lines.drop(1).filter { it.isNotBlank() }.map { line ->
            val columns = line.split('\t')
            DoorAnnotation(
                frameId = columns[0],
                id = columns[6],
                label = columns[7],
                left = columns[8].toInt(),
                top = columns[9].toInt(),
                right = columns[10].toInt(),
                bottom = columns[11].toInt(),
            )
        }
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
            ScreenFrame(width, height, 1_000L, pixels)
        }
    }
}
