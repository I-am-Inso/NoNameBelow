package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import com.nonamebelow.bot.platform.NormalizedPoint
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.roundToInt

enum class DoorPassageState {
    CLOSED_DOOR,
    KEY_LOCKED_DOOR,
    OPEN_PASSAGE,
    AMBIGUOUS,
}

data class DoorPassageBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    init {
        require(left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite())
        require(left in 0f..1f && top in 0f..1f && right in 0f..1f && bottom in 0f..1f)
        require(right > left && bottom > top)
    }

    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

data class DoorPassageDetection(
    val state: DoorPassageState,
    val bounds: DoorPassageBounds,
    val confidence: Float,
    val templateId: String,
) {
    init {
        require(confidence.isFinite() && confidence in 0f..1f)
        require(templateId.isNotBlank())
    }
}

/** Compact grayscale template generated from one manually bounded real-game object. */
internal data class DoorPassageTemplate(
    val id: String,
    val state: DoorPassageState,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val pixels: ByteArray,
) {
    init {
        require(id.isNotBlank())
        require(sourceWidth > 0 && sourceHeight > 0)
        require(pixels.size == TEMPLATE_SAMPLE_COUNT)
    }

    companion object {
        const val TEMPLATE_SAMPLE_WIDTH = 8
        const val TEMPLATE_SAMPLE_HEIGHT = 12
        const val TEMPLATE_SAMPLE_COUNT = TEMPLATE_SAMPLE_WIDTH * TEMPLATE_SAMPLE_HEIGHT
    }
}

/**
 * Local, bounded template detector for dungeon doors and open arches.
 *
 * It emits observations only. It never creates a BotCommand, DetectedTarget or tap point.
 * A result becomes a semantic graph node only after FloorSemanticGraph receives matching
 * CONFIRMED evidence from two distinct captured frames.
 */
class DoorPassageAnalyzer(
    private val scanStep: Int = DEFAULT_SCAN_STEP,
    private val candidateScoreThreshold: Float = CANDIDATE_SCORE_THRESHOLD,
    private val confirmedScoreThreshold: Float = CONFIRMED_SCORE_THRESHOLD,
) {
    private data class PreparedTemplate(
        val source: DoorPassageTemplate,
        val normalized: FloatArray,
    )

    private data class RawMatch(
        val template: DoorPassageTemplate,
        val x: Int,
        val y: Int,
        val score: Float,
    )

    private val templates = DoorPassageTemplateBank.templates.map(::prepareTemplate)

    init {
        require(scanStep >= 2)
        require(candidateScoreThreshold.isFinite() && candidateScoreThreshold in 0f..1f)
        require(confirmedScoreThreshold.isFinite() && confirmedScoreThreshold in candidateScoreThreshold..1f)
    }

    fun analyze(frame: ScreenFrame): List<DoorPassageDetection> {
        val region = PixelRegion.fromNormalized(
            frameWidth = frame.width,
            frameHeight = frame.height,
            left = FIELD_LEFT,
            top = FIELD_TOP,
            right = FIELD_RIGHT,
            bottom = FIELD_BOTTOM,
        )
        val sampleBuffer = IntArray(DoorPassageTemplate.TEMPLATE_SAMPLE_COUNT)
        val matches = templates.flatMap { scanTemplate(frame, region, it, sampleBuffer) }
        return suppressOverlaps(matches, frame.width, frame.height)
            .sortedWith(compareByDescending<DoorPassageDetection> { statePriority(it.state) }
                .thenByDescending { it.confidence })
    }

    /**
     * Converts visual detections into floor-local evidence. AMBIGUOUS candidates remain
     * explicitly ambiguous and are rejected by FloorSemanticGraph; they are never actionable.
     */
    fun semanticObservations(
        frame: ScreenFrame,
        floorSessionId: Long,
    ): List<SemanticCandidateObservation> {
        require(floorSessionId >= 0L)
        return analyze(frame).map { detection ->
            val isPassage = detection.state == DoorPassageState.OPEN_PASSAGE ||
                (detection.state == DoorPassageState.AMBIGUOUS && detection.templateId.startsWith("open-"))
            val kind = if (isPassage) SemanticNodeKind.PASSAGE else SemanticNodeKind.DOOR
            val evidenceState = if (detection.state == DoorPassageState.AMBIGUOUS) {
                SemanticEvidenceState.AMBIGUOUS
            } else {
                SemanticEvidenceState.CONFIRMED
            }
            val xBucket = (detection.bounds.centerX * ASSOCIATION_BUCKETS).roundToInt()
            val yBucket = (detection.bounds.centerY * ASSOCIATION_BUCKETS).roundToInt()
            val associationKey =
                "${detection.state.name.lowercase()}:$xBucket:$yBucket"
            SemanticCandidateObservation(
                floorSessionId = floorSessionId,
                kind = kind,
                associationKey = associationKey,
                cell = null,
                targetPoint = if (detection.state == DoorPassageState.CLOSED_DOOR ||
                    detection.state == DoorPassageState.OPEN_PASSAGE
                ) {
                    NormalizedPoint(detection.bounds.centerX, detection.bounds.centerY)
                } else null,
                evidence = SemanticEvidence(
                    sourceFrameId = frame.capturedAtMillis,
                    state = evidenceState,
                    quality = detection.confidence,
                    observedAtMillis = frame.capturedAtMillis,
                    detectorId = DETECTOR_ID,
                ),
            )
        }
    }

    private fun scanTemplate(
        frame: ScreenFrame,
        region: PixelRegion,
        prepared: PreparedTemplate,
        sampleBuffer: IntArray,
    ): List<RawMatch> {
        val template = prepared.source
        if (template.sourceWidth >= region.width || template.sourceHeight >= region.height) return emptyList()
        val lastX = region.left + region.width - template.sourceWidth
        val lastY = region.top + region.height - template.sourceHeight
        val candidates = mutableListOf<RawMatch>()

        var y = region.top
        while (y <= lastY) {
            var x = region.left
            while (x <= lastX) {
                val centerX = x + template.sourceWidth / 2
                val centerY = y + template.sourceHeight / 2
                if (isInsideMinimap(frame, centerX, centerY)) {
                    x += scanStep
                    continue
                }
                val score = correlation(frame, x, y, template, prepared.normalized, sampleBuffer)
                if (score >= candidateScoreThreshold) {
                    val candidate = RawMatch(template, x, y, score)
                    val nearbyIndex = candidates.indexOfFirst {
                        abs(it.x - x) <= maxOf(24, template.sourceWidth / 3) &&
                            abs(it.y - y) <= maxOf(24, template.sourceHeight / 3)
                    }
                    if (nearbyIndex >= 0) {
                        if (score > candidates[nearbyIndex].score) candidates[nearbyIndex] = candidate
                    } else {
                        candidates += candidate
                    }
                    if (candidates.size > MAX_MATCHES_PER_TEMPLATE) {
                        val weakest = candidates.indices.minByOrNull { candidates[it].score }
                        if (weakest != null) candidates.removeAt(weakest)
                    }
                }
                x += scanStep
            }
            y += scanStep
        }
        return candidates
    }

    private fun correlation(
        frame: ScreenFrame,
        left: Int,
        top: Int,
        template: DoorPassageTemplate,
        normalizedTemplate: FloatArray,
        sampleBuffer: IntArray,
    ): Float {
        val count = normalizedTemplate.size
        var sum = 0f
        var sampleIndex = 0
        for (row in 0 until DoorPassageTemplate.TEMPLATE_SAMPLE_HEIGHT) {
            val y = top + ((row + 0.5f) * template.sourceHeight /
                DoorPassageTemplate.TEMPLATE_SAMPLE_HEIGHT).toInt().coerceIn(0, template.sourceHeight - 1)
            for (column in 0 until DoorPassageTemplate.TEMPLATE_SAMPLE_WIDTH) {
                val x = left + ((column + 0.5f) * template.sourceWidth /
                    DoorPassageTemplate.TEMPLATE_SAMPLE_WIDTH).toInt().coerceIn(0, template.sourceWidth - 1)
                val value = gray(frame, x, y).toInt()
                sampleBuffer[sampleIndex++] = value
                sum += value
            }
        }

        val mean = sum / count
        var candidateNormSquared = 0f
        var dot = 0f
        for (index in 0 until count) {
            val centered = sampleBuffer[index] - mean
            candidateNormSquared += centered * centered
            dot += centered * normalizedTemplate[index]
        }
        if (candidateNormSquared <= MINIMUM_PATCH_VARIANCE) return 0f
        return (dot / sqrt(candidateNormSquared)).coerceIn(-1f, 1f)
    }

    private fun isInsideMinimap(frame: ScreenFrame, x: Int, y: Int): Boolean =
        x >= frame.width * MINIMAP_LEFT && x <= frame.width * MINIMAP_RIGHT &&
            y >= frame.height * MINIMAP_TOP && y <= frame.height * MINIMAP_BOTTOM

    private fun gray(frame: ScreenFrame, x: Int, y: Int): Float {
        val offset = (y * frame.width + x) * ScreenFrame.BYTES_PER_PIXEL
        val red = frame.pixels[offset].toInt() and 0xFF
        val green = frame.pixels[offset + 1].toInt() and 0xFF
        val blue = frame.pixels[offset + 2].toInt() and 0xFF
        return (red * 299 + green * 587 + blue * 114) / 1000f
    }

    private fun prepareTemplate(template: DoorPassageTemplate): PreparedTemplate {
        val values = FloatArray(template.pixels.size) { (template.pixels[it].toInt() and 0xFF).toFloat() }
        val mean = values.average().toFloat()
        var normSquared = 0f
        for (index in values.indices) {
            values[index] -= mean
            normSquared += values[index] * values[index]
        }
        val norm = sqrt(normSquared).coerceAtLeast(1f)
        for (index in values.indices) values[index] /= norm
        return PreparedTemplate(template, values)
    }

    private fun suppressOverlaps(
        matches: List<RawMatch>,
        frameWidth: Int,
        frameHeight: Int,
    ): List<DoorPassageDetection> {
        val candidates = matches.map { match ->
            val width = match.template.sourceWidth
            val height = match.template.sourceHeight
            val state = if (match.score >= confirmedScoreThreshold) {
                match.template.state
            } else {
                DoorPassageState.AMBIGUOUS
            }
            DoorPassageDetection(
                state = state,
                bounds = DoorPassageBounds(
                    left = match.x.toFloat() / frameWidth,
                    top = match.y.toFloat() / frameHeight,
                    right = (match.x + width).toFloat() / frameWidth,
                    bottom = (match.y + height).toFloat() / frameHeight,
                ),
                confidence = match.score.coerceIn(0f, 1f),
                templateId = match.template.id,
            )
        }.sortedWith(compareByDescending<DoorPassageDetection> { statePriority(it.state) }
            .thenByDescending { it.confidence })

        val result = mutableListOf<DoorPassageDetection>()
        for (candidate in candidates) {
            val overlapIndex = result.indexOfFirst { intersectionOverUnion(it.bounds, candidate.bounds) >= OVERLAP_IOU }
            if (overlapIndex < 0) {
                result += candidate
                continue
            }
            val existing = result[overlapIndex]
            val lockedOverridesOrdinary = candidate.state == DoorPassageState.KEY_LOCKED_DOOR &&
                existing.state == DoorPassageState.CLOSED_DOOR
            if (lockedOverridesOrdinary || candidate.confidence > existing.confidence) {
                result[overlapIndex] = candidate
            }
        }
        return result
    }

    private fun intersectionOverUnion(a: DoorPassageBounds, b: DoorPassageBounds): Float {
        val left = maxOf(a.left, b.left)
        val top = maxOf(a.top, b.top)
        val right = minOf(a.right, b.right)
        val bottom = minOf(a.bottom, b.bottom)
        val intersection = (right - left).coerceAtLeast(0f) * (bottom - top).coerceAtLeast(0f)
        if (intersection <= 0f) return 0f
        val areaA = (a.right - a.left) * (a.bottom - a.top)
        val areaB = (b.right - b.left) * (b.bottom - b.top)
        return intersection / (areaA + areaB - intersection)
    }

    private fun statePriority(state: DoorPassageState): Int = when (state) {
        DoorPassageState.KEY_LOCKED_DOOR -> 4
        DoorPassageState.CLOSED_DOOR -> 3
        DoorPassageState.OPEN_PASSAGE -> 2
        DoorPassageState.AMBIGUOUS -> 1
    }

    private companion object {
        const val DEFAULT_SCAN_STEP = 16
        const val CANDIDATE_SCORE_THRESHOLD = 0.78f
        const val CONFIRMED_SCORE_THRESHOLD = 0.81f
        const val MINIMUM_PATCH_VARIANCE = 2f
        const val MAX_MATCHES_PER_TEMPLATE = 4
        const val OVERLAP_IOU = 0.22f
        const val ASSOCIATION_BUCKETS = 24f
        const val DETECTOR_ID = "door-passage-template-v1"

        const val FIELD_LEFT = 0.02f
        const val FIELD_TOP = 0.15f
        const val FIELD_RIGHT = 0.98f
        const val FIELD_BOTTOM = 0.80f

        const val MINIMAP_LEFT = 0.049f
        const val MINIMAP_TOP = 0.734f
        const val MINIMAP_RIGHT = 0.246f
        const val MINIMAP_BOTTOM = 0.830f
    }
}
