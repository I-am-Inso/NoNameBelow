package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.NormalizedPoint
import com.nonamebelow.bot.platform.ScreenFrame

/**
 * Low-cost visual anchor detector for the currently documented dungeon HUD.
 *
 * It intentionally recognizes only the broad dungeon-screen layout. It does not
 * infer enemies, loot, paths, or clickable controls. An empty target list therefore
 * makes the first automation policy wait instead of issuing speculative taps.
 *
 * Coordinates are normalized so the detector works with scaled captures.
 */
class DungeonScreenRecognizer : GameScreenRecognizer {
    override suspend fun recognize(frame: ScreenFrame): GameObservation {
        val features = extractFeatures(frame)
        val recognized = features.titleTextLikeRatio >= TITLE_MIN &&
            features.minimapGoldRatio >= MINIMAP_GOLD_MIN &&
            features.hudGoldRatio >= HUD_GOLD_MIN &&
            features.fieldVariationRatio >= FIELD_VARIATION_MIN

        return GameObservation(
            state = if (recognized) GameState.FLOOR_MAP else GameState.UNKNOWN,
            stateConfidence = if (recognized) RECOGNIZED_CONFIDENCE else UNKNOWN_CONFIDENCE,
            targets = emptyList(),
            capturedAtMillis = frame.capturedAtMillis,
            frameWidth = frame.width,
            frameHeight = frame.height,
        )
    }

    internal fun extractFeatures(frame: ScreenFrame): DungeonVisualFeatures {
        // Sample every 4th pixel in both axes to keep CPU cost bounded.
        return DungeonVisualFeatures(
            titleTextLikeRatio = measure(frame, TITLE_ROI, ::isLightNeutral),
            minimapGoldRatio = measure(frame, MINIMAP_ROI, ::isWarmGold),
            hudGoldRatio = measure(frame, HUD_ROI, ::isWarmGold),
            fieldVariationRatio = measure(frame, FIELD_ROI, ::isVisiblyLit),
        )
    }

    private fun measure(
        frame: ScreenFrame,
        roi: Roi,
        predicate: (Int, Int, Int) -> Boolean,
    ): Float {
        val left = (frame.width * roi.left).toInt().coerceIn(0, frame.width - 1)
        val top = (frame.height * roi.top).toInt().coerceIn(0, frame.height - 1)
        val right = (frame.width * roi.right).toInt().coerceIn(left + 1, frame.width)
        val bottom = (frame.height * roi.bottom).toInt().coerceIn(top + 1, frame.height)
        var matches = 0
        var samples = 0
        var y = top
        while (y < bottom) {
            var x = left
            while (x < right) {
                val offset = (y * frame.width + x) * ScreenFrame.BYTES_PER_PIXEL
                val red = frame.pixels[offset].toInt() and 0xFF
                val green = frame.pixels[offset + 1].toInt() and 0xFF
                val blue = frame.pixels[offset + 2].toInt() and 0xFF
                if (predicate(red, green, blue)) matches++
                samples++
                x += SAMPLE_STEP
            }
            y += SAMPLE_STEP
        }
        return if (samples == 0) 0f else matches.toFloat() / samples
    }

    private fun isLightNeutral(red: Int, green: Int, blue: Int): Boolean {
        val maximum = maxOf(red, green, blue)
        val minimum = minOf(red, green, blue)
        return maximum >= 135 && maximum - minimum <= 105
    }

    private fun isWarmGold(red: Int, green: Int, blue: Int): Boolean =
        red >= 105 && green >= 65 && blue <= 105 &&
            red > green * 1.10f && green > blue * 1.12f

    private fun isVisiblyLit(red: Int, green: Int, blue: Int): Boolean =
        maxOf(red, green, blue) >= 24

    private data class Roi(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
    )

    private companion object {
        const val SAMPLE_STEP = 4
        const val TITLE_MIN = 0.020f
        const val MINIMAP_GOLD_MIN = 0.025f
        const val HUD_GOLD_MIN = 0.015f
        const val FIELD_VARIATION_MIN = 0.12f
        const val RECOGNIZED_CONFIDENCE = 0.91f
        const val UNKNOWN_CONFIDENCE = 0.0f

        // Based on the supplied 691x1536 dungeon screenshot, expressed proportionally.
        val TITLE_ROI = Roi(0.20f, 0.015f, 0.80f, 0.11f)
        val MINIMAP_ROI = Roi(0.00f, 0.70f, 0.28f, 0.91f)
        val HUD_ROI = Roi(0.00f, 0.88f, 1.00f, 0.999f)
        val FIELD_ROI = Roi(0.15f, 0.15f, 0.85f, 0.75f)
    }
}

internal data class DungeonVisualFeatures(
    val titleTextLikeRatio: Float,
    val minimapGoldRatio: Float,
    val hudGoldRatio: Float,
    val fieldVariationRatio: Float,
)
