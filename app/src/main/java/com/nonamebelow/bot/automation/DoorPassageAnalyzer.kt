package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import com.nonamebelow.bot.platform.NormalizedPoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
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
    val sampleWidth: Int = TEMPLATE_SAMPLE_WIDTH,
    val sampleHeight: Int = TEMPLATE_SAMPLE_HEIGHT,
) {
    init {
        require(id.isNotBlank())
        require(sourceWidth > 0 && sourceHeight > 0)
        require(sampleWidth >= 3 && sampleHeight >= 3)
        require(pixels.size == sampleWidth * sampleHeight)
    }

    companion object {
        const val TEMPLATE_SAMPLE_WIDTH = 12
        const val TEMPLATE_SAMPLE_HEIGHT = 18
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
        val graySamples: FloatArray,
        val hogDescriptor: FloatArray,
    )

    private data class RawMatch(
        val template: DoorPassageTemplate,
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int,
        val score: Float,
    )

    private val templates = DoorPassageTemplateBank.templates.map(::prepareTemplate)

    init {
        require(scanStep >= 2)
        require(candidateScoreThreshold.isFinite() && candidateScoreThreshold in 0f..1f)
        require(confirmedScoreThreshold.isFinite() && confirmedScoreThreshold in candidateScoreThreshold..1f)
    }

    fun analyze(frame: ScreenFrame): List<DoorPassageDetection> {
        val scale = validatedScale(frame) ?: return emptyList()
        val region = PixelRegion.fromNormalized(
            frameWidth = frame.width,
            frameHeight = frame.height,
            left = FIELD_LEFT,
            top = FIELD_TOP,
            right = FIELD_RIGHT,
            bottom = FIELD_BOTTOM,
        )
        val matches = templates.flatMap { prepared ->
            scanTemplate(
                frame,
                region,
                prepared,
                FloatArray(prepared.graySamples.size),
                FloatArray(HOG_HISTOGRAM_LENGTH),
                FloatArray(HOG_DESCRIPTOR_LENGTH),
                scale,
            )
        }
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
        sampleBuffer: FloatArray,
        hogHistogram: FloatArray,
        hogBuffer: FloatArray,
        scale: Float,
    ): List<RawMatch> {
        val template = prepared.source
        val scaledWidth = (template.sourceWidth * scale).roundToInt().coerceAtLeast(2)
        val scaledHeight = (template.sourceHeight * scale).roundToInt().coerceAtLeast(2)
        if (scaledWidth >= region.width || scaledHeight >= region.height) return emptyList()
        val lastX = region.left + region.width - scaledWidth
        val lastY = region.top + region.height - scaledHeight
        val baseStep = (scanStep * scale).roundToInt().coerceAtLeast(2)
        // Derive scan spacing from the actual descriptor density. The locked-door
        // descriptor is 24×36 (ordinary doors are 12×18); a fixed 12-division
        // stride skips too many alignments for the denser key-symbol template.
        // One scan step per descriptor sample keeps alignment error bounded to
        // roughly half a sample cell on both axes, including scaled captures.
        val stepX = minOf(baseStep, (scaledWidth / template.sampleWidth).coerceAtLeast(2))
        val stepY = minOf(baseStep, (scaledHeight / template.sampleHeight).coerceAtLeast(2))
        val candidates = mutableListOf<RawMatch>()

        var y = region.top
        while (y <= lastY) {
            var x = region.left
            while (x <= lastX) {
                val centerX = x + scaledWidth / 2
                val centerY = y + scaledHeight / 2
                if (isInsideMinimap(frame, centerX, centerY)) {
                    x += stepX
                    continue
                }
                val score = correlation(
                    frame, x, y, scaledWidth, scaledHeight, prepared,
                    sampleBuffer, hogHistogram, hogBuffer,
                )
                if (score >= candidateScoreThreshold) {
                    val candidate = RawMatch(template, x, y, scaledWidth, scaledHeight, score)
                    // Apply the same overlap rule used by final cross-template NMS
                    // before enforcing the per-template candidate cap. A narrow side door
                    // can otherwise contribute many vertically shifted peaks and crowd a
                    // second, spatially independent door out of the top-N list.
                    val nearbyIndex = candidates.indexOfFirst {
                        rawIntersectionOverUnion(it, candidate) >= OVERLAP_IOU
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
                x += stepX
            }
            y += stepY
        }
        return candidates
    }

    private fun correlation(
        frame: ScreenFrame,
        left: Int,
        top: Int,
        width: Int,
        height: Int,
        prepared: PreparedTemplate,
        sampleBuffer: FloatArray,
        hogHistogram: FloatArray,
        hogBuffer: FloatArray,
    ): Float {
        val template = prepared.source
        val templateSamples = prepared.graySamples
        val sampleWidth = template.sampleWidth
        val sampleHeight = template.sampleHeight
        val count = templateSamples.size
        var candidateSum = 0f
        var templateSum = 0f
        var sampleIndex = 0
        for (row in 0 until sampleHeight) {
            val y = top + ((row + 0.5f) * height /
                sampleHeight).toInt().coerceIn(0, height - 1)
            for (column in 0 until sampleWidth) {
                val x = left + ((column + 0.5f) * width /
                    sampleWidth).toInt().coerceIn(0, width - 1)
                val value = gray(frame, x, y)
                sampleBuffer[sampleIndex] = value
                candidateSum += value
                templateSum += templateSamples[sampleIndex]
                sampleIndex++
            }
        }

        // Global normalized correlation handles whole-object brightness/contrast changes.
        val candidateMean = candidateSum / count
        val templateMean = templateSum / count
        var globalDot = 0f
        var globalCandidateNorm = 0f
        var globalTemplateNorm = 0f
        for (index in 0 until count) {
            val candidate = sampleBuffer[index] - candidateMean
            val template = templateSamples[index] - templateMean
            globalDot += candidate * template
            globalCandidateNorm += candidate * candidate
            globalTemplateNorm += template * template
        }
        val globalScore = if (
            globalCandidateNorm > MINIMUM_PATCH_VARIANCE &&
            globalTemplateNorm > MINIMUM_PATCH_VARIANCE
        ) {
            globalDot / sqrt(globalCandidateNorm * globalTemplateNorm)
        } else {
            0f
        }

        // Do not reject a window on whole-template luminance correlation alone:
        // a localized spotlight can alter enough samples to push that score low
        // while local structural patches still match. The all-patch guard below
        // remains mandatory for low-global-score candidates.

        // A torch/spotlight changes brightness unevenly across a door. Compare a
        // 3×3 grid of corresponding local regions, preserving small structures such
        // as the gold key emblem while local mean removal discounts smooth gradients.
        val patchWidth = sampleWidth / LOCAL_PATCH_COLUMNS
        val patchHeight = sampleHeight / LOCAL_PATCH_ROWS
        val patchSize = patchWidth * patchHeight
        var localScoreSum = 0f
        var minimumPatchScore = Float.POSITIVE_INFINITY
        var validPatches = 0
        for (patchRow in 0 until LOCAL_PATCH_ROWS) {
            for (patchColumn in 0 until LOCAL_PATCH_COLUMNS) {
                var candidatePatchSum = 0f
                var templatePatchSum = 0f
                for (row in 0 until patchHeight) {
                    for (column in 0 until patchWidth) {
                        val index = (patchRow * patchHeight + row) *
                            sampleWidth + patchColumn * patchWidth + column
                        candidatePatchSum += sampleBuffer[index]
                        templatePatchSum += templateSamples[index]
                    }
                }
                val candidatePatchMean = candidatePatchSum / patchSize
                val templatePatchMean = templatePatchSum / patchSize
                var patchDot = 0f
                var candidatePatchNorm = 0f
                var templatePatchNorm = 0f
                for (row in 0 until patchHeight) {
                    for (column in 0 until patchWidth) {
                        val index = (patchRow * patchHeight + row) *
                            sampleWidth + patchColumn * patchWidth + column
                        val candidate = sampleBuffer[index] - candidatePatchMean
                        val template = templateSamples[index] - templatePatchMean
                        patchDot += candidate * template
                        candidatePatchNorm += candidate * candidate
                        templatePatchNorm += template * template
                    }
                }
                if (
                    candidatePatchNorm > MINIMUM_PATCH_VARIANCE &&
                    templatePatchNorm > MINIMUM_PATCH_VARIANCE
                ) {
                    val patchScore = (patchDot / sqrt(candidatePatchNorm * templatePatchNorm)).coerceIn(-1f, 1f)
                    localScoreSum += patchScore
                    minimumPatchScore = minOf(minimumPatchScore, patchScore)
                    validPatches++
                }
            }
        }

        val baseScore = globalScore.coerceIn(-1f, 1f)
        // A spotlight adds a smooth, spatially varying luminance field. Its low-frequency
        // gradient is removed patch-by-patch before comparing edge direction and layout.
        // This path does not depend on grayscale patch variance, which may disappear
        // when one part of the object is strongly illuminated.
        // The locked-door template is sampled at twice the linear resolution so the small
        // gold key emblem contributes real structure instead of being averaged away.
        val grayscalePatchesMatch =
            validPatches == LOCAL_PATCH_COLUMNS * LOCAL_PATCH_ROWS &&
                minimumPatchScore >= MINIMUM_LOCAL_PATCH_SCORE
        // A localized spotlight can leave the whole-image correlation above the
        // fallback boundary while still invalidating one or more local grayscale
        // patches. Trigger structural matching on either failure signal.
        if (globalScore < LOCAL_ILLUMINATION_MIN_GLOBAL_SCORE || !grayscalePatchesMatch) {
            // HOG describes the spatial distribution of edge orientations.
            // Each 2×2-cell block is locally contrast-normalized, so a smooth
            // illumination field changes gradient magnitude far less than raw pixels.
            fillHogDescriptor(sampleBuffer, sampleWidth, sampleHeight, hogHistogram, hogBuffer)
            var blockScoreSum = 0f
            var minimumBlockScore = Float.POSITIVE_INFINITY
            for (block in 0 until HOG_BLOCK_COUNT) {
                val offset = block * HOG_BLOCK_LENGTH
                var dot = 0f
                var candidateNorm = 0f
                var templateNorm = 0f
                for (index in offset until offset + HOG_BLOCK_LENGTH) {
                    val candidate = hogBuffer[index]
                    val template = prepared.hogDescriptor[index]
                    dot += candidate * template
                    candidateNorm += candidate * candidate
                    templateNorm += template * template
                }
                val blockScore = if (
                    candidateNorm > MINIMUM_HOG_NORM &&
                    templateNorm > MINIMUM_HOG_NORM
                ) {
                    (dot / sqrt(candidateNorm * templateNorm)).coerceIn(0f, 1f)
                } else {
                    0f
                }
                blockScoreSum += blockScore
                minimumBlockScore = minOf(minimumBlockScore, blockScore)
            }
            val hogScore = blockScoreSum / HOG_BLOCK_COUNT
            if (
                hogScore < STRONG_ILLUMINATION_HOG_SCORE ||
                minimumBlockScore < STRONG_ILLUMINATION_MIN_HOG_BLOCK_SCORE
            ) return baseScore
            return hogScore
        }

        // In normal lighting retain the conservative grayscale/local-correlation
        // gate unchanged. The gradient path is reserved for illumination failures.
        if (!grayscalePatchesMatch) return baseScore
        val localScore = localScoreSum / validPatches

        val illuminationAdjusted = globalScore * GLOBAL_SCORE_WEIGHT + localScore * LOCAL_SCORE_WEIGHT
        return maxOf(baseScore, illuminationAdjusted).coerceIn(-1f, 1f)
    }

    private fun fillHogDescriptor(
        values: FloatArray,
        width: Int,
        height: Int,
        histogram: FloatArray,
        descriptor: FloatArray,
    ) {
        histogram.fill(0f)
        descriptor.fill(0f)
        val cellWidth = width / HOG_CELL_COLUMNS
        val cellHeight = height / HOG_CELL_ROWS

        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val index = y * width + x
                val gradientX = values[index + 1] - values[index - 1]
                val gradientY = values[index + width] - values[index - width]
                val magnitude = sqrt(gradientX * gradientX + gradientY * gradientY)
                if (magnitude < MINIMUM_HOG_GRADIENT_MAGNITUDE) continue

                var angle = atan2(gradientY, gradientX)
                if (angle < 0f) angle += PI.toFloat()
                val binPosition = angle * HOG_ORIENTATION_BINS / PI.toFloat()
                val lowerBin = floor(binPosition).toInt().coerceIn(0, HOG_ORIENTATION_BINS - 1)
                val upperBin = (lowerBin + 1) % HOG_ORIENTATION_BINS
                val upperWeight = binPosition - lowerBin
                val cellColumn = (x / cellWidth).coerceIn(0, HOG_CELL_COLUMNS - 1)
                val cellRow = (y / cellHeight).coerceIn(0, HOG_CELL_ROWS - 1)
                val cellOffset = (cellRow * HOG_CELL_COLUMNS + cellColumn) * HOG_ORIENTATION_BINS
                histogram[cellOffset + lowerBin] += magnitude * (1f - upperWeight)
                histogram[cellOffset + upperBin] += magnitude * upperWeight
            }
        }

        // Two vertically overlapping 2×2-cell blocks with L2-Hys normalization.
        for (blockRow in 0 until HOG_BLOCK_ROWS) {
            val outputOffset = blockRow * HOG_BLOCK_LENGTH
            var outputIndex = outputOffset
            for (cellRow in blockRow until blockRow + HOG_BLOCK_CELL_ROWS) {
                for (cellColumn in 0 until HOG_BLOCK_CELL_COLUMNS) {
                    val cellOffset = (cellRow * HOG_CELL_COLUMNS + cellColumn) * HOG_ORIENTATION_BINS
                    for (bin in 0 until HOG_ORIENTATION_BINS) {
                        descriptor[outputIndex++] = histogram[cellOffset + bin]
                    }
                }
            }

            var normSquared = HOG_NORMALIZATION_EPSILON
            for (index in outputOffset until outputOffset + HOG_BLOCK_LENGTH) {
                val value = descriptor[index]
                normSquared += value * value
            }
            val norm = sqrt(normSquared)
            for (index in outputOffset until outputOffset + HOG_BLOCK_LENGTH) {
                descriptor[index] = minOf(descriptor[index] / norm, HOG_L2_HYS_CLIP)
            }

            normSquared = HOG_NORMALIZATION_EPSILON
            for (index in outputOffset until outputOffset + HOG_BLOCK_LENGTH) {
                val value = descriptor[index]
                normSquared += value * value
            }
            val renorm = sqrt(normSquared)
            for (index in outputOffset until outputOffset + HOG_BLOCK_LENGTH) {
                descriptor[index] /= renorm
            }
        }
    }

    private fun rawIntersectionOverUnion(a: RawMatch, b: RawMatch): Float {
        val left = maxOf(a.x, b.x)
        val top = maxOf(a.y, b.y)
        val right = minOf(a.x + a.width, b.x + b.width)
        val bottom = minOf(a.y + a.height, b.y + b.height)
        val intersection = (right - left).coerceAtLeast(0) * (bottom - top).coerceAtLeast(0)
        if (intersection == 0) return 0f
        val areaA = a.width * a.height
        val areaB = b.width * b.height
        return intersection.toFloat() / (areaA + areaB - intersection)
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
        val values = FloatArray(template.pixels.size) {
            (template.pixels[it].toInt() and 0xFF).toFloat()
        }
        val hogDescriptor = FloatArray(HOG_DESCRIPTOR_LENGTH)
        fillHogDescriptor(
            values = values,
            width = template.sampleWidth,
            height = template.sampleHeight,
            histogram = FloatArray(HOG_HISTOGRAM_LENGTH),
            descriptor = hogDescriptor,
        )
        return PreparedTemplate(template, values, hogDescriptor)
    }

    private fun validatedScale(frame: ScreenFrame): Float? {
        val scaleX = frame.width.toFloat() / REFERENCE_WIDTH
        val scaleY = frame.height.toFloat() / REFERENCE_HEIGHT
        if (!scaleX.isFinite() || !scaleY.isFinite() || scaleX <= 0f || scaleY <= 0f) return null
        if (abs(scaleX - scaleY) > maxOf(scaleX, scaleY) * MAX_SCALE_AXIS_DELTA) return null
        return (scaleX + scaleY) / 2f
    }

    private fun suppressOverlaps(
        matches: List<RawMatch>,
        frameWidth: Int,
        frameHeight: Int,
    ): List<DoorPassageDetection> {
        val candidates = matches.map { match ->
            val width = match.width
            val height = match.height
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
        const val REFERENCE_WIDTH = 1220f
        const val REFERENCE_HEIGHT = 2712f
        const val MAX_SCALE_AXIS_DELTA = 0.015f
        const val DEFAULT_SCAN_STEP = 16
        const val CANDIDATE_SCORE_THRESHOLD = 0.78f
        const val CONFIRMED_SCORE_THRESHOLD = 0.81f
        const val MINIMUM_PATCH_VARIANCE = 2f
        const val STRONG_ILLUMINATION_HOG_SCORE = 0.82f
        const val STRONG_ILLUMINATION_MIN_HOG_BLOCK_SCORE = 0.60f
        const val MINIMUM_HOG_GRADIENT_MAGNITUDE = 2f
        const val MINIMUM_HOG_NORM = 0.0001f
        const val HOG_NORMALIZATION_EPSILON = 0.000001f
        const val HOG_L2_HYS_CLIP = 0.2f
        const val HOG_CELL_COLUMNS = 2
        const val HOG_CELL_ROWS = 3
        const val HOG_ORIENTATION_BINS = 9
        const val HOG_BLOCK_COLUMNS = 1
        const val HOG_BLOCK_ROWS = 2
        const val HOG_BLOCK_CELL_COLUMNS = 2
        const val HOG_BLOCK_CELL_ROWS = 2
        const val HOG_BLOCK_COUNT = HOG_BLOCK_ROWS * HOG_BLOCK_COLUMNS
        const val HOG_BLOCK_LENGTH = HOG_BLOCK_CELL_COLUMNS * HOG_BLOCK_CELL_ROWS * HOG_ORIENTATION_BINS
        const val HOG_HISTOGRAM_LENGTH = HOG_CELL_COLUMNS * HOG_CELL_ROWS * HOG_ORIENTATION_BINS
        const val HOG_DESCRIPTOR_LENGTH = HOG_BLOCK_COUNT * HOG_BLOCK_LENGTH
        const val LOCAL_PATCH_COLUMNS = 3
        const val LOCAL_PATCH_ROWS = 3
        const val CENSUS_PATCH_COLUMNS = 2
        const val CENSUS_PATCH_ROWS = 3
        const val GLOBAL_SCORE_WEIGHT = 0.25f
        const val LOCAL_SCORE_WEIGHT = 0.75f
        const val LOCAL_ILLUMINATION_MIN_GLOBAL_SCORE = 0.78f
        const val MINIMUM_LOCAL_PATCH_SCORE = 0.55f
        const val STRONG_ILLUMINATION_LOCAL_SCORE = 0.86f
        const val STRONG_ILLUMINATION_MIN_PATCH_SCORE = 0.72f
        const val MAX_MATCHES_PER_TEMPLATE = 8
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
