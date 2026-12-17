package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame

/** Inclusive RGB bounds for a configurable minimap color class. */
data class RgbRange(
    val minRed: Int,
    val minGreen: Int,
    val minBlue: Int,
    val maxRed: Int,
    val maxGreen: Int,
    val maxBlue: Int,
    val confidence: Float = 0.90f,
) {
    init {
        require(listOf(minRed, minGreen, minBlue, maxRed, maxGreen, maxBlue).all { it in 0..255 })
        require(minRed <= maxRed && minGreen <= maxGreen && minBlue <= maxBlue)
        require(confidence.isFinite() && confidence in 0f..1f)
    }

    fun matches(red: Int, green: Int, blue: Int): Boolean =
        red in minRed..maxRed && green in minGreen..maxGreen && blue in minBlue..maxBlue
}

data class MinimapColorProfile(
    val walkable: RgbRange? = null,
    val blocked: RgbRange? = null,
    val player: RgbRange? = null,
    val target: RgbRange? = null,
)

/**
 * Conservative RGB segmenter. It deliberately has no built-in game palette:
 * callers must calibrate ranges from actual No Name Below frames.
 */
class MinimapSegmenter(
    private val profile: MinimapColorProfile,
    private val maximumPixels: Int = 250_000,
) {
    init {
        require(maximumPixels > 0)
    }

    fun segment(
        frame: ScreenFrame,
        region: PixelRegion,
        excludedRegions: List<PixelRegion> = emptyList(),
    ): MinimapMask {
        region.requireFits(frame)
        require(region.width.toLong() * region.height <= maximumPixels) {
            "Minimap region exceeds configured processing limit"
        }
        excludedRegions.forEach { it.requireFits(frame) }

        val size = region.width * region.height
        val classes = ByteArray(size) { MinimapMask.encode(MinimapCellClass.UNKNOWN) }
        val confidences = FloatArray(size)
        for (y in 0 until region.height) {
            for (x in 0 until region.width) {
                val frameX = region.left + x
                val frameY = region.top + y
                var excluded = false
                for (overlay in excludedRegions) {
                    if (frameX >= overlay.left && frameX < overlay.rightExclusive &&
                        frameY >= overlay.top && frameY < overlay.bottomExclusive
                    ) {
                        excluded = true
                        break
                    }
                }
                if (excluded) continue

                val offset = (frameY * frame.width + frameX) * ScreenFrame.BYTES_PER_PIXEL
                if ((frame.pixels[offset + 3].toInt() and 0xFF) == 0) continue
                val red = frame.pixels[offset].toInt() and 0xFF
                val green = frame.pixels[offset + 1].toInt() and 0xFF
                val blue = frame.pixels[offset + 2].toInt() and 0xFF

                var matchedClass = MinimapCellClass.UNKNOWN
                var matchedConfidence = 0f
                var matchCount = 0
                fun consider(range: RgbRange?, type: MinimapCellClass) {
                    if (range != null && range.matches(red, green, blue)) {
                        matchCount++
                        matchedClass = type
                        matchedConfidence = range.confidence
                    }
                }
                consider(profile.walkable, MinimapCellClass.WALKABLE)
                consider(profile.blocked, MinimapCellClass.BLOCKED)
                consider(profile.player, MinimapCellClass.PLAYER_CANDIDATE)
                consider(profile.target, MinimapCellClass.TARGET_CANDIDATE)

                if (matchCount == 1) {
                    val index = y * region.width + x
                    classes[index] = MinimapMask.encode(matchedClass)
                    confidences[index] = matchedConfidence
                }
            }
        }
        return MinimapMask(region.width, region.height, classes, confidences)
    }
}
