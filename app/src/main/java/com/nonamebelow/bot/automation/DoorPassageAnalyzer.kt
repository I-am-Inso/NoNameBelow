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
        val gradientX: FloatArray,
        val gradientY: FloatArray,
        val highPassSamples: FloatArray,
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
            scanTemplate(frame, region, prepared, IntArray(prepared.graySamples.size), scale)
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
        sampleBuffer: IntArray,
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

        fun consider(candidateX: Int, candidateY: Int): Float {
            if (candidateX > lastX || candidateY > lastY) return Float.NEGATIVE_INFINITY
            val centerX = candidateX + scaledWidth / 2
            val centerY = candidateY + scaledHeight / 2
            if (isInsideMinimap(frame, centerX, centerY)) return Float.NEGATIVE_INFINITY

            val score = correlation(
                frame, candidateX, candidateY, scaledWidth, scaledHeight, prepared, sampleBuffer,
            )
            if (score >= candidateScoreThreshold) {
                val candidate = RawMatch(template, candidateX, candidateY, scaledWidth, scaledHeight, score)
                // Deduplicate overlapping peaks before enforcing the per-template cap.
                // This preserves spatially independent doors while retaining the best alignment.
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
            return score
        }

        var y = region.top
        while (y <= lastY) {
            var x = region.left
            while (x <= lastX) {
                val score = consider(x, y)
                // A coarse-grid window just below the acceptance floor is a near-miss:
                // refine only its three half-step neighbours instead of quadrupling the
                // scan density over the entire frame. This recovers sub-sample alignment
                // under local illumination without lowering the candidate confidence floor.
                if (
                    score >= candidateScoreThreshold - REFINEMENT_SCORE_MARGIN &&
                    score < candidateScoreThreshold
                ) {
                    val halfStepX = (stepX / 2).coerceAtLeast(1)
                    val halfStepY = (stepY / 2).coerceAtLeast(1)
                    consider(x + halfStepX, y)
                    consider(x, y + halfStepY)
                    consider(x + halfStepX, y + halfStepY)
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
        sampleBuffer: IntArray,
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
                sampleBuffer[sampleIndex] = value.toInt()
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
            val gradientScore = gradientCorrelation(
                candidate = sampleBuffer,
                prepared = prepared,
                left = 0,
                top = 0,
                width = sampleWidth,
                height = sampleHeight,
            )
            // Grayscale uses a 3×3 grid of small patches, but gradient matching needs
            // larger regions: a 4×6 patch contains only 2×4 usable central-difference
            // samples after its border is excluded. Requiring every such tiny patch to
            // correlate strongly rejects otherwise valid doors under local illumination.
            // A 2×3 gradient grid doubles the evidence per patch without weakening the
            // whole-template structural score or the all-patch requirement.
            val gradientPatchWidth = sampleWidth / GRADIENT_PATCH_COLUMNS
            val gradientPatchHeight = sampleHeight / GRADIENT_PATCH_ROWS
            var matchingGradientPatches = 0
            for (patchRow in 0 until GRADIENT_PATCH_ROWS) {
                for (patchColumn in 0 until GRADIENT_PATCH_COLUMNS) {
                    val patchScore = gradientCorrelation(
                        candidate = sampleBuffer,
                        prepared = prepared,
                        left = patchColumn * gradientPatchWidth,
                        top = patchRow * gradientPatchHeight,
                        width = gradientPatchWidth,
                        height = gradientPatchHeight,
                    )
                    if (patchScore >= STRONG_ILLUMINATION_MIN_GRADIENT_PATCH_SCORE) {
                        matchingGradientPatches++
                    }
                }
            }
            // A Gaussian spotlight is curved, not a constant/linear luminance offset.
            // Mean-centered first derivatives can therefore reject an otherwise exact
            // door when one or two local patches contain the strongest part of the beam.
            // A 5×5 high-pass descriptor removes that smooth low-frequency field while
            // retaining door slats, frame edges and the key emblem.
            val highPassScore = highPassCorrelation(sampleBuffer, prepared)
            // High-pass correlation removes the smooth illumination field directly.
            // It is an independent structural check: requiring gradient patches as well
            // makes the high-pass result ineffective exactly where the spotlight damages
            // those gradients. Keep the same conservative 0.82 whole-structure floor.
            val highPassMatches = highPassScore >= STRONG_ILLUMINATION_GRADIENT_SCORE
            val gradientMatches =
                gradientScore >= STRONG_ILLUMINATION_GRADIENT_SCORE &&
                    matchingGradientPatches >= MIN_MATCHING_GRADIENT_PATCHES
            if (!highPassMatches && !gradientMatches) return baseScore
            return maxOf(
                if (highPassMatches) highPassScore else -1f,
                if (gradientMatches) gradientScore else -1f,
            ).coerceIn(-1f, 1f)
        }

        // In normal lighting retain the conservative grayscale/local-correlation
        // gate unchanged. The gradient path is reserved for illumination failures.
        if (!grayscalePatchesMatch) return baseScore
        val localScore = localScoreSum / validPatches

        val illuminationAdjusted = globalScore * GLOBAL_SCORE_WEIGHT + localScore * LOCAL_SCORE_WEIGHT
        return maxOf(baseScore, illuminationAdjusted).coerceIn(-1f, 1f)
    }

    private fun gradientCorrelation(
        candidate: IntArray,
        prepared: PreparedTemplate,
        left: Int,
        top: Int,
        width: Int,
        height: Int,
    ): Float {
        if (width < 3 || height < 3) return 0f
        val sampleWidth = prepared.source.sampleWidth
        var count = 0
        var candidateMeanX = 0f
        var candidateMeanY = 0f
        var templateMeanX = 0f
        var templateMeanY = 0f

        for (y in top + 1 until top + height - 1) {
            for (x in left + 1 until left + width - 1) {
                val index = y * sampleWidth + x
                val candidateX = (candidate[index + 1] - candidate[index - 1]).toFloat()
                val candidateY = (candidate[index + sampleWidth] - candidate[index - sampleWidth]).toFloat()
                candidateMeanX += candidateX
                candidateMeanY += candidateY
                templateMeanX += prepared.gradientX[index]
                templateMeanY += prepared.gradientY[index]
                count++
            }
        }
        if (count < 4) return 0f
        candidateMeanX /= count
        candidateMeanY /= count
        templateMeanX /= count
        templateMeanY /= count

        var dot = 0f
        var candidateNorm = 0f
        var templateNorm = 0f
        for (y in top + 1 until top + height - 1) {
            for (x in left + 1 until left + width - 1) {
                val index = y * sampleWidth + x
                val candidateX = (candidate[index + 1] - candidate[index - 1]).toFloat() - candidateMeanX
                val candidateY = (candidate[index + sampleWidth] - candidate[index - sampleWidth]).toFloat() - candidateMeanY
                val templateX = prepared.gradientX[index] - templateMeanX
                val templateY = prepared.gradientY[index] - templateMeanY
                dot += candidateX * templateX + candidateY * templateY
                candidateNorm += candidateX * candidateX + candidateY * candidateY
                templateNorm += templateX * templateX + templateY * templateY
            }
        }
        if (candidateNorm <= MINIMUM_GRADIENT_NORM || templateNorm <= MINIMUM_GRADIENT_NORM) return 0f
        return (dot / sqrt(candidateNorm * templateNorm)).coerceIn(-1f, 1f)
    }

    private fun highPassCorrelation(
        candidate: IntArray,
        prepared: PreparedTemplate,
    ): Float {
        val width = prepared.source.sampleWidth
        val height = prepared.source.sampleHeight
        val radius = HIGH_PASS_RADIUS
        if (width <= radius * 2 || height <= radius * 2) return 0f

        val count = (width - radius * 2) * (height - radius * 2)
        var candidateSum = 0f
        var templateSum = 0f
        val candidateResiduals = FloatArray(count)
        val templateResiduals = FloatArray(count)
        var outputIndex = 0

        for (y in radius until height - radius) {
            for (x in radius until width - radius) {
                var candidateNeighborhood = 0f
                for (offsetY in -radius..radius) {
                    for (offsetX in -radius..radius) {
                        candidateNeighborhood += candidate[(y + offsetY) * width + x + offsetX]
                    }
                }
                val index = y * width + x
                val candidateResidual = candidate[index] - candidateNeighborhood / HIGH_PASS_KERNEL_AREA
                val templateResidual = prepared.highPassSamples[index]
                candidateResiduals[outputIndex] = candidateResidual
                templateResiduals[outputIndex] = templateResidual
                candidateSum += candidateResidual
                templateSum += templateResidual
                outputIndex++
            }
        }

        val candidateMean = candidateSum / count
        val templateMean = templateSum / count
        var dot = 0f
        var candidateNorm = 0f
        var templateNorm = 0f
        for (index in 0 until count) {
            val candidateValue = candidateResiduals[index] - candidateMean
            val templateValue = templateResiduals[index] - templateMean
            dot += candidateValue * templateValue
            candidateNorm += candidateValue * candidateValue
            templateNorm += templateValue * templateValue
        }
        if (candidateNorm <= MINIMUM_GRADIENT_NORM || templateNorm <= MINIMUM_GRADIENT_NORM) return 0f
        return (dot / sqrt(candidateNorm * templateNorm)).coerceIn(-1f, 1f)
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
        val gradientX = FloatArray(values.size)
        val gradientY = FloatArray(values.size)
        val highPassSamples = FloatArray(values.size)
        val radius = HIGH_PASS_RADIUS
        for (y in 1 until template.sampleHeight - 1) {
            for (x in 1 until template.sampleWidth - 1) {
                val index = y * template.sampleWidth + x
                gradientX[index] = values[index + 1] - values[index - 1]
                gradientY[index] = values[index + template.sampleWidth] - values[index - template.sampleWidth]
            }
        }
        for (y in radius until template.sampleHeight - radius) {
            for (x in radius until template.sampleWidth - radius) {
                var neighborhood = 0f
                for (offsetY in -radius..radius) {
                    for (offsetX in -radius..radius) {
                        neighborhood += values[(y + offsetY) * template.sampleWidth + x + offsetX]
                    }
                }
                val index = y * template.sampleWidth + x
                highPassSamples[index] = values[index] - neighborhood / HIGH_PASS_KERNEL_AREA
            }
        }
        return PreparedTemplate(template, values, gradientX, gradientY, highPassSamples)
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
        const val REFINEMENT_SCORE_MARGIN = 0.08f
        const val CANDIDATE_SCORE_THRESHOLD = 0.78f
        const val CONFIRMED_SCORE_THRESHOLD = 0.81f
        const val MINIMUM_PATCH_VARIANCE = 2f
        const val MINIMUM_GRADIENT_NORM = 4f
        const val HIGH_PASS_RADIUS = 2
        const val HIGH_PASS_KERNEL_AREA = 25f
        const val MIN_MATCHING_GRADIENT_PATCHES = 4
        const val STRONG_ILLUMINATION_GRADIENT_SCORE = 0.82f
        const val STRONG_ILLUMINATION_MIN_GRADIENT_PATCH_SCORE = 0.52f
        const val LOCAL_PATCH_COLUMNS = 3
        const val LOCAL_PATCH_ROWS = 3
        const val GRADIENT_PATCH_COLUMNS = 2
        const val GRADIENT_PATCH_ROWS = 3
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
