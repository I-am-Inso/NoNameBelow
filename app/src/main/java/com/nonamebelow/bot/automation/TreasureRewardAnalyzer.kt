package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.NormalizedPoint
import com.nonamebelow.bot.platform.ScreenFrame
import kotlin.math.abs
import kotlin.math.sqrt

data class TreasureRewardBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

data class TreasureRewardDetection(
    val confidence: Float,
    val modalBounds: TreasureRewardBounds,
    val continuePoint: NormalizedPoint,
) {
    init {
        require(confidence.isFinite() && confidence in 0f..1f)
        require(modalBounds.left in 0f..1f && modalBounds.top in 0f..1f)
        require(modalBounds.right in 0f..1f && modalBounds.bottom in 0f..1f)
        require(modalBounds.right > modalBounds.left && modalBounds.bottom > modalBounds.top)
        require(continuePoint.x in 0f..1f && continuePoint.y in 0f..1f)
    }
}

internal data class TreasureRewardTemplate(
    val id: String,
    val titleCenterY: Float,
    val continueCenterY: Float,
    val titlePixels: ByteArray,
    val buttonPixels: ByteArray,
) {
    init {
        require(id.isNotBlank())
        require(titleCenterY in 0f..1f && continueCenterY in 0f..1f)
        require(titlePixels.size == SAMPLE_COUNT && buttonPixels.size == SAMPLE_COUNT)
    }

    companion object {
        const val SAMPLE_WIDTH = 64
        const val SAMPLE_HEIGHT = 10
        const val SAMPLE_COUNT = SAMPLE_WIDTH * SAMPLE_HEIGHT
    }
}

/**
 * Detects the reward modal only when both the title and Continue button independently
 * match one of the real one/two/three-item layouts. It returns geometry from this frame.
 */
class TreasureRewardAnalyzer(
    private val minimumAnchorScore: Float = MINIMUM_ANCHOR_SCORE,
) {
    private data class AnchorMatch(val score: Float, val centerX: Float, val centerY: Float)

    init {
        require(minimumAnchorScore.isFinite() && minimumAnchorScore in 0f..1f)
    }

    fun analyze(frame: ScreenFrame): TreasureRewardDetection? {
        var best: TreasureRewardDetection? = null
        for (template in TreasureRewardTemplateBank.templates) {
            val title = findAnchor(
                frame = frame,
                pixels = template.titlePixels,
                centerY = template.titleCenterY,
                widthFraction = TITLE_WIDTH,
                heightFraction = ANCHOR_HEIGHT,
                verticalRadius = TITLE_VERTICAL_RADIUS,
            ) ?: continue
            val button = findAnchor(
                frame = frame,
                pixels = template.buttonPixels,
                centerY = template.continueCenterY,
                widthFraction = BUTTON_WIDTH,
                heightFraction = ANCHOR_HEIGHT,
                verticalRadius = BUTTON_VERTICAL_RADIUS,
            ) ?: continue

            if (title.score < minimumAnchorScore || button.score < minimumAnchorScore) continue
            if (abs(title.centerX - button.centerX) > MAX_ANCHOR_X_DISTANCE) continue
            if (button.centerY - title.centerY !in MIN_TITLE_BUTTON_DISTANCE..MAX_TITLE_BUTTON_DISTANCE) continue

            val confidence = minOf(title.score, button.score).coerceIn(0f, 1f)
            val candidate = TreasureRewardDetection(
                confidence = confidence,
                modalBounds = TreasureRewardBounds(
                    left = (button.centerX - MODAL_HALF_WIDTH).coerceAtLeast(0f),
                    top = (title.centerY - MODAL_TOP_MARGIN).coerceAtLeast(0f),
                    right = (button.centerX + MODAL_HALF_WIDTH).coerceAtMost(1f),
                    bottom = (button.centerY + MODAL_BOTTOM_MARGIN).coerceAtMost(1f),
                ),
                continuePoint = NormalizedPoint(button.centerX, button.centerY),
            )
            if (best == null || candidate.confidence > best.confidence) best = candidate
        }
        return best
    }

    private fun findAnchor(
        frame: ScreenFrame,
        pixels: ByteArray,
        centerY: Float,
        widthFraction: Float,
        heightFraction: Float,
        verticalRadius: Float,
    ): AnchorMatch? {
        var best: AnchorMatch? = null
        var scale = MIN_SCALE
        while (scale <= MAX_SCALE + SCALE_EPSILON) {
            var dx = -HORIZONTAL_RADIUS
            while (dx <= HORIZONTAL_RADIUS + SCALE_EPSILON) {
                var dy = -verticalRadius
                while (dy <= verticalRadius + SCALE_EPSILON) {
                    val x = CENTER_X + dx
                    val y = centerY + dy
                    val score = correlation(
                        sample(frame, x, y, widthFraction * scale, heightFraction * scale),
                        pixels,
                    )
                    if (best == null || score > best.score) best = AnchorMatch(score, x, y)
                    dy += SEARCH_STEP
                }
                dx += SEARCH_STEP
            }
            scale += SCALE_STEP
        }
        return best
    }

    private fun sample(
        frame: ScreenFrame,
        centerX: Float,
        centerY: Float,
        widthFraction: Float,
        heightFraction: Float,
    ): ByteArray {
        val left = (frame.width * (centerX - widthFraction / 2f)).toInt().coerceIn(0, frame.width - 1)
        val top = (frame.height * (centerY - heightFraction / 2f)).toInt().coerceIn(0, frame.height - 1)
        val right = (frame.width * (centerX + widthFraction / 2f)).toInt().coerceIn(left + 1, frame.width)
        val bottom = (frame.height * (centerY + heightFraction / 2f)).toInt().coerceIn(top + 1, frame.height)
        val values = ByteArray(TreasureRewardTemplate.SAMPLE_COUNT)
        var index = 0
        for (row in 0 until TreasureRewardTemplate.SAMPLE_HEIGHT) {
            val y = (top + (row + 0.5f) * (bottom - top) / TreasureRewardTemplate.SAMPLE_HEIGHT)
                .toInt().coerceIn(top, bottom - 1)
            for (column in 0 until TreasureRewardTemplate.SAMPLE_WIDTH) {
                val x = (left + (column + 0.5f) * (right - left) / TreasureRewardTemplate.SAMPLE_WIDTH)
                    .toInt().coerceIn(left, right - 1)
                val offset = (y * frame.width + x) * ScreenFrame.BYTES_PER_PIXEL
                val red = frame.pixels[offset].toInt() and 0xFF
                val green = frame.pixels[offset + 1].toInt() and 0xFF
                val blue = frame.pixels[offset + 2].toInt() and 0xFF
                values[index++] = ((red * 299 + green * 587 + blue * 114) / 1000).toByte()
            }
        }
        return values
    }

    private fun correlation(first: ByteArray, second: ByteArray): Float {
        var meanFirst = 0.0
        var meanSecond = 0.0
        for (index in first.indices) {
            meanFirst += first[index].toInt() and 0xFF
            meanSecond += second[index].toInt() and 0xFF
        }
        meanFirst /= first.size
        meanSecond /= second.size
        var numerator = 0.0
        var varianceFirst = 0.0
        var varianceSecond = 0.0
        for (index in first.indices) {
            val a = (first[index].toInt() and 0xFF) - meanFirst
            val b = (second[index].toInt() and 0xFF) - meanSecond
            numerator += a * b
            varianceFirst += a * a
            varianceSecond += b * b
        }
        val denominator = sqrt(varianceFirst * varianceSecond)
        return if (denominator <= MINIMUM_VARIANCE) 0f else (numerator / denominator).toFloat().coerceIn(-1f, 1f)
    }

    private companion object {
        const val MINIMUM_ANCHOR_SCORE = 0.80f
        const val MINIMUM_VARIANCE = 1e-9
        const val CENTER_X = 0.5f
        const val HORIZONTAL_RADIUS = 0.01f
        const val SEARCH_STEP = 0.005f
        const val MIN_SCALE = 0.90f
        const val MAX_SCALE = 1.10f
        const val SCALE_STEP = 0.10f
        const val SCALE_EPSILON = 1e-5f
        const val TITLE_WIDTH = 0.40f
        const val BUTTON_WIDTH = 0.80f
        const val ANCHOR_HEIGHT = 0.050f
        const val TITLE_VERTICAL_RADIUS = 0.020f
        const val BUTTON_VERTICAL_RADIUS = 0.015f
        const val MAX_ANCHOR_X_DISTANCE = 0.025f
        const val MIN_TITLE_BUTTON_DISTANCE = 0.38f
        const val MAX_TITLE_BUTTON_DISTANCE = 0.56f
        const val MODAL_HALF_WIDTH = 0.45f
        const val MODAL_TOP_MARGIN = 0.055f
        const val MODAL_BOTTOM_MARGIN = 0.035f
    }
}
