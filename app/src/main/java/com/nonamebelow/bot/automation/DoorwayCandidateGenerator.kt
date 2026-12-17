package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Geometry-only proposal stage for door/passage recognition.
 *
 * It deliberately does not classify a proposal as a door and cannot create an action target.
 * The positive template dimensions are used only as size priors; candidate ranking is derived
 * from paired vertical boundaries, a top lintel/arch edge and interior frame texture.
 */
internal class DoorwayCandidateGenerator {
    fun generate(frame: ScreenFrame): List<DoorwayCandidate> {
        val scaleX = frame.width.toFloat() / REFERENCE_WIDTH
        val scaleY = frame.height.toFloat() / REFERENCE_HEIGHT
        if (
            !scaleX.isFinite() || !scaleY.isFinite() || scaleX <= 0f || scaleY <= 0f ||
            abs(scaleX - scaleY) > maxOf(scaleX, scaleY) * MAX_SCALE_AXIS_DELTA
        ) return emptyList()

        val scale = (scaleX + scaleY) / 2f
        val width = (frame.width + DOWNSAMPLE - 1) / DOWNSAMPLE
        val height = (frame.height + DOWNSAMPLE - 1) / DOWNSAMPLE
        if (width < 8 || height < 8) return emptyList()

        val gray = IntArray(width * height)
        for (y in 0 until height) {
            val sourceY = (y * DOWNSAMPLE + DOWNSAMPLE / 2).coerceAtMost(frame.height - 1)
            for (x in 0 until width) {
                val sourceX = (x * DOWNSAMPLE + DOWNSAMPLE / 2).coerceAtMost(frame.width - 1)
                val offset = (sourceY * frame.width + sourceX) * ScreenFrame.BYTES_PER_PIXEL
                val red = frame.pixels[offset].toInt() and 0xFF
                val green = frame.pixels[offset + 1].toInt() and 0xFF
                val blue = frame.pixels[offset + 2].toInt() and 0xFF
                gray[y * width + x] = (red * 299 + green * 587 + blue * 114) / 1000
            }
        }

        val verticalEdges = IntArray(width * height)
        val horizontalEdges = IntArray(width * height)
        val allEdges = IntArray(width * height)
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val index = y * width + x
                val gx = abs(gray[index + 1] - gray[index - 1])
                val gy = abs(gray[index + width] - gray[index - width])
                val vertical = if (gx >= EDGE_THRESHOLD) 1 else 0
                val horizontal = if (gy >= EDGE_THRESHOLD) 1 else 0
                verticalEdges[index] = vertical
                horizontalEdges[index] = horizontal
                allEdges[index] = if (vertical + horizontal > 0) 1 else 0
            }
        }

        val verticalIntegral = IntegralImage(verticalEdges, width, height)
        val horizontalIntegral = IntegralImage(horizontalEdges, width, height)
        val allEdgeIntegral = IntegralImage(allEdges, width, height)

        val leftBound = (frame.width * FIELD_LEFT / DOWNSAMPLE).toInt().coerceIn(0, width - 1)
        val topBound = (frame.height * FIELD_TOP / DOWNSAMPLE).toInt().coerceIn(0, height - 1)
        val rightBound = (frame.width * FIELD_RIGHT / DOWNSAMPLE).toInt().coerceIn(leftBound + 1, width)
        val bottomBound = (frame.height * FIELD_BOTTOM / DOWNSAMPLE).toInt().coerceIn(topBound + 1, height)

        val candidates = mutableListOf<DoorwayCandidate>()
        val sizes = DoorPassageTemplateBank.templates
            .map { it.sourceWidth to it.sourceHeight }
            .distinct()
            .sortedByDescending { it.first * it.second }

        for ((sourceWidth, sourceHeight) in sizes) {
            val boxWidth = (sourceWidth * scale / DOWNSAMPLE).roundToInt().coerceAtLeast(3)
            val boxHeight = (sourceHeight * scale / DOWNSAMPLE).roundToInt().coerceAtLeast(3)
            if (boxWidth >= rightBound - leftBound || boxHeight >= bottomBound - topBound) continue

            val step = (minOf(boxWidth, boxHeight) / SCAN_DIVISOR).coerceAtLeast(MIN_SCAN_STEP)
            val perSize = mutableListOf<DoorwayCandidate>()
            var y = topBound
            while (y + boxHeight <= bottomBound) {
                var x = leftBound
                while (x + boxWidth <= rightBound) {
                    val centerX = (x + boxWidth / 2) * DOWNSAMPLE
                    val centerY = (y + boxHeight / 2) * DOWNSAMPLE
                    if (!isInsideMinimap(frame, centerX, centerY)) {
                        val score = geometryScore(
                            x, y, boxWidth, boxHeight,
                            verticalIntegral, horizontalIntegral, allEdgeIntegral,
                        )
                        if (score >= MIN_GEOMETRY_SCORE) {
                            val candidate = DoorwayCandidate(
                                bounds = DoorPassageBounds(
                                    left = (x * DOWNSAMPLE).toFloat() / frame.width,
                                    top = (y * DOWNSAMPLE).toFloat() / frame.height,
                                    right = ((x + boxWidth) * DOWNSAMPLE).toFloat().coerceAtMost(frame.width.toFloat()) / frame.width,
                                    bottom = ((y + boxHeight) * DOWNSAMPLE).toFloat().coerceAtMost(frame.height.toFloat()) / frame.height,
                                ),
                                geometryScore = score,
                            )
                            retainPerSize(perSize, candidate)
                        }
                    }
                    x += step
                }
                y += step
            }
            candidates += perSize
        }

        val selected = mutableListOf<DoorwayCandidate>()
        for (candidate in candidates.sortedByDescending { it.geometryScore }) {
            if (selected.none { intersectionOverUnion(it.bounds, candidate.bounds) >= NMS_IOU }) {
                selected += candidate
                if (selected.size == MAX_CANDIDATES) break
            }
        }
        return selected
    }

    private fun geometryScore(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        vertical: IntegralImage,
        horizontal: IntegralImage,
        allEdges: IntegralImage,
    ): Float {
        val sideWidth = (width / 10).coerceAtLeast(1)
        val sideTop = y + height / 8
        val sideBottom = y + height * 7 / 8
        val sideHeight = (sideBottom - sideTop).coerceAtLeast(1)
        val leftSupport = vertical.sum(x, sideTop, x + sideWidth, sideBottom).toFloat() /
            (sideWidth * sideHeight)
        val rightSupport = vertical.sum(x + width - sideWidth, sideTop, x + width, sideBottom).toFloat() /
            (sideWidth * sideHeight)
        val pairedSides = minOf(leftSupport, rightSupport)

        val topLeft = x + width / 8
        val topRight = x + width * 7 / 8
        val topHeight = (height / 5).coerceAtLeast(1)
        val topSupport = horizontal.sum(topLeft, y, topRight, y + topHeight).toFloat() /
            ((topRight - topLeft) * topHeight).coerceAtLeast(1)

        // Door openings in the reference set have a curved arch, not a flat lintel.
        // Measure edge support along a shallow parabolic arch as well as the horizontal
        // top band; the proposal stage should favour recall and leave discrimination to
        // the downstream positive/negative classifier.
        val archSpan = (topRight - topLeft).coerceAtLeast(1)
        var archEdgeCount = 0
        for (column in 0 until archSpan) {
            val normalizedX = (column + 0.5f) / archSpan
            val fromCenter = 2f * normalizedX - 1f
            val curveY = y + (height * ARCH_RISE_FRACTION * fromCenter * fromCenter).roundToInt()
            archEdgeCount += allEdges.sum(
                topLeft + column, curveY - ARCH_EDGE_RADIUS,
                topLeft + column + 1, curveY + ARCH_EDGE_RADIUS + 1,
            )
        }
        val archSupport = archEdgeCount.toFloat() /
            (archSpan * (ARCH_EDGE_RADIUS * 2 + 1)).coerceAtLeast(1)
        val topGeometrySupport = maxOf(topSupport, archSupport)

        val bottomHeight = (height / 10).coerceAtLeast(1)
        val bottomSupport = horizontal.sum(
            topLeft, y + height - bottomHeight, topRight, y + height,
        ).toFloat() / ((topRight - topLeft) * bottomHeight).coerceAtLeast(1)

        val innerLeft = x + width / 4
        val innerRight = x + width * 3 / 4
        val innerTop = y + height / 4
        val innerBottom = y + height * 3 / 4
        val innerArea = ((innerRight - innerLeft) * (innerBottom - innerTop)).coerceAtLeast(1)
        val innerTexture = allEdges.sum(innerLeft, innerTop, innerRight, innerBottom).toFloat() / innerArea

        return (pairedSides * SIDE_WEIGHT + topGeometrySupport * TOP_WEIGHT +
            bottomSupport * BOTTOM_WEIGHT + innerTexture * TEXTURE_WEIGHT).coerceIn(0f, 1f)
    }

    private fun retainPerSize(
        candidates: MutableList<DoorwayCandidate>,
        candidate: DoorwayCandidate,
    ) {
        val overlapIndex = candidates.indexOfFirst {
            intersectionOverUnion(it.bounds, candidate.bounds) >= NMS_IOU
        }
        if (overlapIndex >= 0) {
            if (candidate.geometryScore > candidates[overlapIndex].geometryScore) {
                candidates[overlapIndex] = candidate
            }
            return
        }
        if (candidates.size < MAX_PER_SIZE) {
            candidates += candidate
            return
        }
        val weakest = candidates.indices.minByOrNull { candidates[it].geometryScore } ?: return
        if (candidate.geometryScore > candidates[weakest].geometryScore) candidates[weakest] = candidate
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

    private fun isInsideMinimap(frame: ScreenFrame, x: Int, y: Int): Boolean =
        x >= frame.width * MINIMAP_LEFT && x <= frame.width * MINIMAP_RIGHT &&
            y >= frame.height * MINIMAP_TOP && y <= frame.height * MINIMAP_BOTTOM

    private class IntegralImage(values: IntArray, width: Int, height: Int) {
        private val stride = width + 1
        private val sums = IntArray((width + 1) * (height + 1))

        init {
            for (y in 0 until height) {
                var rowSum = 0
                for (x in 0 until width) {
                    rowSum += values[y * width + x]
                    sums[(y + 1) * stride + x + 1] = sums[y * stride + x + 1] + rowSum
                }
            }
        }

        fun sum(left: Int, top: Int, right: Int, bottom: Int): Int {
            val l = left.coerceIn(0, stride - 1)
            val t = top.coerceIn(0, sums.size / stride - 1)
            val r = right.coerceIn(l, stride - 1)
            val b = bottom.coerceIn(t, sums.size / stride - 1)
            return sums[b * stride + r] - sums[t * stride + r] -
                sums[b * stride + l] + sums[t * stride + l]
        }
    }

    companion object {
        const val MAX_CANDIDATES = 96
        private const val MAX_PER_SIZE = 12
        private const val DOWNSAMPLE = 4
        private const val EDGE_THRESHOLD = 24
        private const val MIN_GEOMETRY_SCORE = 0.035f
        private const val ARCH_RISE_FRACTION = 0.20f
        private const val ARCH_EDGE_RADIUS = 1
        private const val SCAN_DIVISOR = 8
        private const val MIN_SCAN_STEP = 2
        private const val NMS_IOU = 0.25f
        private const val SIDE_WEIGHT = 0.42f
        private const val TOP_WEIGHT = 0.28f
        private const val BOTTOM_WEIGHT = 0.08f
        private const val TEXTURE_WEIGHT = 0.22f
        private const val REFERENCE_WIDTH = 1220f
        private const val REFERENCE_HEIGHT = 2712f
        private const val MAX_SCALE_AXIS_DELTA = 0.015f
        private const val FIELD_LEFT = 0.02f
        private const val FIELD_TOP = 0.15f
        private const val FIELD_RIGHT = 0.98f
        private const val FIELD_BOTTOM = 0.80f
        private const val MINIMAP_LEFT = 0.049f
        private const val MINIMAP_TOP = 0.734f
        private const val MINIMAP_RIGHT = 0.246f
        private const val MINIMAP_BOTTOM = 0.830f
    }
}

internal data class DoorwayCandidate(
    val bounds: DoorPassageBounds,
    val geometryScore: Float,
) {
    init {
        require(geometryScore.isFinite() && geometryScore in 0f..1f)
    }
}
