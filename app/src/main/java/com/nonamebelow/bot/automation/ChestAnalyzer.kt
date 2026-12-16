package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import com.nonamebelow.bot.platform.NormalizedPoint
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.roundToInt

data class ChestBounds(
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

data class ChestDetection(
    val bounds: ChestBounds,
    val confidence: Float,
    val templateId: String,
) {
    init {
        require(confidence.isFinite() && confidence in 0f..1f)
        require(templateId.isNotBlank())
    }
}

internal data class ChestTemplate(
    val id: String,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val pixels: ByteArray,
) {
    init {
        require(id.isNotBlank())
        require(sourceWidth > 0 && sourceHeight > 0)
        require(pixels.size == SAMPLE_COUNT)
    }

    companion object {
        const val SAMPLE_WIDTH = 8
        const val SAMPLE_HEIGHT = 12
        const val SAMPLE_COUNT = SAMPLE_WIDTH * SAMPLE_HEIGHT
    }
}

/**
 * Local chest-candidate detector calibrated from the three supplied world-chest frames.
 * It emits semantic evidence only: it never creates an interaction target or BotCommand.
 * The graph still requires the same chest to be seen on two independent captured frames.
 */
class ChestAnalyzer(
    private val scanStep: Int = DEFAULT_SCAN_STEP,
    private val candidateThreshold: Float = CANDIDATE_THRESHOLD,
    private val confirmedThreshold: Float = CONFIRMED_THRESHOLD,
) {
    private data class Prepared(val template: ChestTemplate, val normalized: FloatArray)
    private data class Match(val template: ChestTemplate, val x: Int, val y: Int, val width: Int, val height: Int, val score: Float)

    private val templates = ChestTemplateBank.templates.map { template ->
        val values = FloatArray(template.pixels.size) { (template.pixels[it].toInt() and 0xFF).toFloat() }
        val mean = values.average().toFloat()
        var normSquared = 0f
        for (i in values.indices) {
            values[i] -= mean
            normSquared += values[i] * values[i]
        }
        val norm = sqrt(normSquared).coerceAtLeast(1f)
        for (i in values.indices) values[i] /= norm
        Prepared(template, values)
    }

    init {
        require(scanStep >= 2)
        require(candidateThreshold.isFinite() && candidateThreshold in 0f..1f)
        require(confirmedThreshold.isFinite() && confirmedThreshold in candidateThreshold..1f)
    }

    fun analyze(frame: ScreenFrame): List<ChestDetection> {
        val scale = validatedScale(frame) ?: return emptyList()
        val region = PixelRegion.fromNormalized(
            frameWidth = frame.width,
            frameHeight = frame.height,
            left = FIELD_LEFT,
            top = FIELD_TOP,
            right = FIELD_RIGHT,
            bottom = FIELD_BOTTOM,
        )
        val buffer = IntArray(ChestTemplate.SAMPLE_COUNT)
        val matches = templates.flatMap { scan(frame, region, it, buffer, scale) }
        val detections = matches.map { match ->
            ChestDetection(
                bounds = ChestBounds(
                    left = match.x.toFloat() / frame.width,
                    top = match.y.toFloat() / frame.height,
                    right = (match.x + match.template.sourceWidth).toFloat() / frame.width,
                    bottom = (match.y + match.template.sourceHeight).toFloat() / frame.height,
                ),
                confidence = match.score.coerceIn(0f, 1f),
                templateId = match.template.id,
            )
        }.sortedByDescending { it.confidence }

        val distinct = mutableListOf<ChestDetection>()
        for (candidate in detections) {
            if (distinct.none { iou(it.bounds, candidate.bounds) >= OVERLAP_IOU }) {
                distinct += candidate
            }
        }
        return distinct
    }

    fun semanticObservations(frame: ScreenFrame, floorSessionId: Long): List<SemanticCandidateObservation> {
        require(floorSessionId >= 0L)
        return analyze(frame).map { detection ->
            val xBucket = (detection.bounds.centerX * ASSOCIATION_BUCKETS).roundToInt()
            val yBucket = (detection.bounds.centerY * ASSOCIATION_BUCKETS).roundToInt()
            SemanticCandidateObservation(
                floorSessionId = floorSessionId,
                kind = SemanticNodeKind.CHEST,
                associationKey = "chest:$xBucket:$yBucket",
                cell = null,
                targetPoint = NormalizedPoint(detection.bounds.centerX, detection.bounds.centerY),
                evidence = SemanticEvidence(
                    sourceFrameId = frame.capturedAtMillis,
                    state = if (detection.confidence >= confirmedThreshold) {
                        SemanticEvidenceState.CONFIRMED
                    } else {
                        SemanticEvidenceState.CANDIDATE
                    },
                    quality = detection.confidence,
                    observedAtMillis = frame.capturedAtMillis,
                    detectorId = DETECTOR_ID,
                ),
            )
        }
    }

    private fun scan(frame: ScreenFrame, region: PixelRegion, prepared: Prepared, buffer: IntArray, scale: Float): List<Match> {
        val template = prepared.template
        val scaledWidth = (template.sourceWidth * scale).roundToInt().coerceAtLeast(2)
        val scaledHeight = (template.sourceHeight * scale).roundToInt().coerceAtLeast(2)
        if (scaledWidth >= region.width || scaledHeight >= region.height) return emptyList()
        val lastX = region.left + region.width - scaledWidth
        val lastY = region.top + region.height - scaledHeight
        val step = (scanStep * scale).roundToInt().coerceAtLeast(2)
        val result = mutableListOf<Match>()
        var y = region.top
        while (y <= lastY) {
            var x = region.left
            while (x <= lastX) {
                val cx = x + scaledWidth / 2
                val cy = y + scaledHeight / 2
                if (!insideMinimap(frame, cx, cy)) {
                    val score = correlation(frame, x, y, scaledWidth, scaledHeight, template, prepared.normalized, buffer)
                    if (score >= candidateThreshold) {
                        val match = Match(template, x, y, scaledWidth, scaledHeight, score)
                        val nearby = result.indexOfFirst {
                            abs(it.x - x) <= maxOf((24 * scale).roundToInt(), scaledWidth / 3) &&
                                abs(it.y - y) <= maxOf((24 * scale).roundToInt(), scaledHeight / 3)
                        }
                        if (nearby >= 0) {
                            if (score > result[nearby].score) result[nearby] = match
                        } else {
                            result += match
                        }
                        if (result.size > MAX_MATCHES_PER_TEMPLATE) {
                            val weakest = result.indices.minByOrNull { result[it].score }
                            if (weakest != null) result.removeAt(weakest)
                        }
                    }
                }
                x += step
            }
            y += step
        }
        return result
    }

    private fun correlation(
        frame: ScreenFrame,
        left: Int,
        top: Int,
        width: Int,
        height: Int,
        template: ChestTemplate,
        normalized: FloatArray,
        buffer: IntArray,
    ): Float {
        var sum = 0f
        var index = 0
        for (row in 0 until ChestTemplate.SAMPLE_HEIGHT) {
            val y = top + ((row + 0.5f) * height / ChestTemplate.SAMPLE_HEIGHT)
                .toInt().coerceIn(0, height - 1)
            for (column in 0 until ChestTemplate.SAMPLE_WIDTH) {
                val x = left + ((column + 0.5f) * width / ChestTemplate.SAMPLE_WIDTH)
                    .toInt().coerceIn(0, width - 1)
                val offset = (y * frame.width + x) * ScreenFrame.BYTES_PER_PIXEL
                val red = frame.pixels[offset].toInt() and 0xFF
                val green = frame.pixels[offset + 1].toInt() and 0xFF
                val blue = frame.pixels[offset + 2].toInt() and 0xFF
                val gray = (red * 299 + green * 587 + blue * 114) / 1000
                buffer[index++] = gray
                sum += gray
            }
        }
        val mean = sum / normalized.size
        var candidateNormSquared = 0f
        var dot = 0f
        for (i in normalized.indices) {
            val centered = buffer[i] - mean
            candidateNormSquared += centered * centered
            dot += centered * normalized[i]
        }
        if (candidateNormSquared <= MINIMUM_VARIANCE) return 0f
        return (dot / sqrt(candidateNormSquared)).coerceIn(-1f, 1f)
    }

    private fun validatedScale(frame: ScreenFrame): Float? {
        val scaleX = frame.width.toFloat() / REFERENCE_WIDTH
        val scaleY = frame.height.toFloat() / REFERENCE_HEIGHT
        if (!scaleX.isFinite() || !scaleY.isFinite() || scaleX <= 0f || scaleY <= 0f) return null
        if (kotlin.math.abs(scaleX - scaleY) > maxOf(scaleX, scaleY) * MAX_SCALE_AXIS_DELTA) return null
        return (scaleX + scaleY) / 2f
    }

    private fun insideMinimap(frame: ScreenFrame, x: Int, y: Int): Boolean =
        x >= frame.width * MINIMAP_LEFT && x <= frame.width * MINIMAP_RIGHT &&
            y >= frame.height * MINIMAP_TOP && y <= frame.height * MINIMAP_BOTTOM

    private fun iou(a: ChestBounds, b: ChestBounds): Float {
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

    private companion object {
        const val REFERENCE_WIDTH = 1220f
        const val REFERENCE_HEIGHT = 2712f
        const val MAX_SCALE_AXIS_DELTA = 0.015f
        const val DEFAULT_SCAN_STEP = 16
        const val CANDIDATE_THRESHOLD = 0.76f
        const val CONFIRMED_THRESHOLD = 0.88f
        const val MINIMUM_VARIANCE = 2f
        const val MAX_MATCHES_PER_TEMPLATE = 4
        const val OVERLAP_IOU = 0.22f
        const val ASSOCIATION_BUCKETS = 24f
        const val DETECTOR_ID = "world-chest-template-v1"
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
