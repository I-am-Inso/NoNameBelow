package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.NormalizedPoint
import com.nonamebelow.bot.platform.ScreenFrame
import kotlin.math.sqrt

/**
 * Local, geometry-aware matching of stable menu anchors.
 *
 * The search estimates a small global scale/translation from the current frame instead of
 * assuming the menu occupies exactly the same pixels as a reference capture.
 */
class DungeonEntryTemplateMatcher {
    data class TemplateMatch(
        val score: Float,
        val scale: Float,
        val offsetX: Float,
        val offsetY: Float,
    ) {
        fun mapPoint(x: Float, y: Float): NormalizedPoint = NormalizedPoint(
            x = (0.5f + (x - 0.5f) * scale + offsetX).coerceIn(0f, 1f),
            y = (0.5f + (y - 0.5f) * scale + offsetY).coerceIn(0f, 1f),
        )
    }

    data class Scores(
        val openPanel: TemplateMatch,
        val lockedPanel: TemplateMatch,
        val openDescend: TemplateMatch,
        val lockedDescend: TemplateMatch,
        val backButton: TemplateMatch,
    ) {
        fun openDescendTarget(): NormalizedPoint =
            openDescend.mapPoint(DESCEND.centerX, DESCEND.centerY)

        private fun describe(match: TemplateMatch): String =
            "${match.score}@${match.scale},${match.offsetX},${match.offsetY}"

        fun diagnostic(): String =
            "entry panel=${describe(openPanel)}/${describe(lockedPanel)}" +
                " action=${describe(openDescend)}/${describe(lockedDescend)}" +
                " back=${describe(backButton)}"
    }

    fun scores(frame: ScreenFrame): Scores = Scores(
        openPanel = best(frame, PANEL, DungeonEntryTemplateBank.openPanel),
        lockedPanel = best(frame, PANEL, DungeonEntryTemplateBank.lockedPanel),
        openDescend = best(frame, DESCEND, DungeonEntryTemplateBank.openDescend),
        lockedDescend = best(frame, DESCEND, DungeonEntryTemplateBank.lockedDescend),
        backButton = best(frame, BACK, DungeonEntryTemplateBank.backButtons),
    )

    fun transformsAgree(vararg matches: TemplateMatch): Boolean {
        if (matches.isEmpty()) return false
        return matches.maxOf { it.scale } - matches.minOf { it.scale } <= MAX_SCALE_DISAGREEMENT &&
            matches.maxOf { it.offsetX } - matches.minOf { it.offsetX } <= MAX_OFFSET_DISAGREEMENT &&
            matches.maxOf { it.offsetY } - matches.minOf { it.offsetY } <= MAX_OFFSET_DISAGREEMENT
    }

    private fun best(frame: ScreenFrame, roi: Roi, templates: List<ByteArray>): TemplateMatch {
        var best = TemplateMatch(-1f, 1f, 0f, 0f)
        for (scale in SCALE_STEPS) {
            for (dyStep in -MAX_Y_STEPS..MAX_Y_STEPS) {
                for (dxStep in -MAX_X_STEPS..MAX_X_STEPS) {
                    val offsetX = dxStep * SEARCH_STEP
                    val offsetY = dyStep * SEARCH_STEP
                    val candidate = sample(frame, roi.transformed(scale, offsetX, offsetY))
                    val score = templates.maxOf { correlation(candidate, it) }
                    val candidatePenalty = kotlin.math.abs(scale - 1f) * 2f +
                        kotlin.math.abs(offsetX) + kotlin.math.abs(offsetY)
                    val bestPenalty = kotlin.math.abs(best.scale - 1f) * 2f +
                        kotlin.math.abs(best.offsetX) + kotlin.math.abs(best.offsetY)
                    if (score > best.score + SCORE_TIE_EPSILON ||
                        (kotlin.math.abs(score - best.score) <= SCORE_TIE_EPSILON &&
                            candidatePenalty < bestPenalty)
                    ) {
                        best = TemplateMatch(score, scale, offsetX, offsetY)
                    }
                }
            }
        }
        return best
    }

    private fun sample(frame: ScreenFrame, roi: Roi): ByteArray {
        val left = (frame.width * roi.left).toInt().coerceIn(0, frame.width - 1)
        val top = (frame.height * roi.top).toInt().coerceIn(0, frame.height - 1)
        val right = (frame.width * roi.right).toInt().coerceIn(left + 1, frame.width)
        val bottom = (frame.height * roi.bottom).toInt().coerceIn(top + 1, frame.height)
        return ByteArray(512) { index ->
            val row = index / 64
            val column = index % 64
            val y = (top + (row + 0.5f) * (bottom - top) / 8).toInt().coerceIn(top, bottom - 1)
            val x = (left + (column + 0.5f) * (right - left) / 64).toInt().coerceIn(left, right - 1)
            val offset = (y * frame.width + x) * ScreenFrame.BYTES_PER_PIXEL
            val red = frame.pixels[offset].toInt() and 0xFF
            val green = frame.pixels[offset + 1].toInt() and 0xFF
            val blue = frame.pixels[offset + 2].toInt() and 0xFF
            ((red * 299 + green * 587 + blue * 114) / 1000).toByte()
        }
    }

    private fun correlation(a: ByteArray, b: ByteArray): Float {
        var meanA = 0.0
        var meanB = 0.0
        for (index in a.indices) {
            meanA += (a[index].toInt() and 0xFF)
            meanB += (b[index].toInt() and 0xFF)
        }
        meanA /= a.size
        meanB /= b.size
        var numerator = 0.0
        var varianceA = 0.0
        var varianceB = 0.0
        for (index in a.indices) {
            val x = (a[index].toInt() and 0xFF) - meanA
            val y = (b[index].toInt() and 0xFF) - meanB
            numerator += x * y
            varianceA += x * x
            varianceB += y * y
        }
        val denominator = sqrt(varianceA * varianceB)
        return if (denominator <= 1e-9) 0f else (numerator / denominator).toFloat().coerceIn(-1f, 1f)
    }

    private data class Roi(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
    ) {
        val centerX: Float get() = (left + right) / 2f
        val centerY: Float get() = (top + bottom) / 2f

        fun transformed(scale: Float, offsetX: Float, offsetY: Float) = Roi(
            left = 0.5f + (left - 0.5f) * scale + offsetX,
            top = 0.5f + (top - 0.5f) * scale + offsetY,
            right = 0.5f + (right - 0.5f) * scale + offsetX,
            bottom = 0.5f + (bottom - 0.5f) * scale + offsetY,
        )
    }

    private companion object {
        const val SEARCH_STEP = 0.0025f
        const val MAX_X_STEPS = 8
        const val MAX_Y_STEPS = 4
        const val MAX_SCALE_DISAGREEMENT = 0.04f
        const val MAX_OFFSET_DISAGREEMENT = 0.01f
        const val SCORE_TIE_EPSILON = 0.000001f
        val SCALE_STEPS = floatArrayOf(0.97f, 1.0f, 1.03f)

        val PANEL = Roi(15f / 691f, 250f / 1536f, 676f / 691f, 315f / 1536f)
        val DESCEND = Roi(78f / 691f, 1400f / 1536f, 616f / 691f, 1458f / 1536f)
        val BACK = Roi(78f / 691f, 1460f / 1536f, 616f / 691f, 1515f / 1536f)
    }
}
