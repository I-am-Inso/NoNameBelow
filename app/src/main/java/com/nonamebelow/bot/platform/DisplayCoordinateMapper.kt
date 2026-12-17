package com.nonamebelow.bot.platform

import kotlin.math.abs
import kotlin.math.roundToInt

data class PixelPoint(val x: Int, val y: Int)

/** A pixel coordinate tied to the exact captured frame from which it was detected. */
data class FramePixelPoint(
    val x: Int,
    val y: Int,
    val frameWidth: Int,
    val frameHeight: Int,
) {
    init {
        require(frameWidth > 0) { "Frame width must be positive" }
        require(frameHeight > 0) { "Frame height must be positive" }
        require(x in 0 until frameWidth) { "Frame x coordinate is outside the captured frame" }
        require(y in 0 until frameHeight) { "Frame y coordinate is outside the captured frame" }
    }
}

/** Maps detected points through the captured-frame geometry to the live Android display. */
object DisplayCoordinateMapper {
    fun toFramePixels(point: NormalizedPoint, frameWidth: Int, frameHeight: Int): FramePixelPoint {
        require(frameWidth > 0) { "Frame width must be positive" }
        require(frameHeight > 0) { "Frame height must be positive" }
        val x = (point.x * (frameWidth - 1)).roundToInt().coerceIn(0, frameWidth - 1)
        val y = (point.y * (frameHeight - 1)).roundToInt().coerceIn(0, frameHeight - 1)
        return FramePixelPoint(x, y, frameWidth, frameHeight)
    }

    /**
     * Converts a captured-frame pixel to live display pixels.
     * A different aspect ratio is rejected because the app has no reliable crop/offset
     * metadata with which to place a captured app window on the physical display.
     */
    fun toDisplayPixels(
        point: FramePixelPoint,
        displayWidth: Int,
        displayHeight: Int,
    ): PixelPoint {
        require(displayWidth > 0) { "Display width must be positive" }
        require(displayHeight > 0) { "Display height must be positive" }

        val frameAspect = point.frameWidth.toDouble() / point.frameHeight
        val displayAspect = displayWidth.toDouble() / displayHeight
        val relativeAspectDifference = abs(frameAspect - displayAspect) / displayAspect
        require(relativeAspectDifference <= MAX_ASPECT_RATIO_RELATIVE_DIFFERENCE) {
            "Captured frame aspect ratio does not match the live display; refusing an unsafe tap"
        }

        val x = (point.x.toDouble() * displayWidth / point.frameWidth)
            .roundToInt()
            .coerceIn(0, displayWidth - 1)
        val y = (point.y.toDouble() * displayHeight / point.frameHeight)
            .roundToInt()
            .coerceIn(0, displayHeight - 1)
        return PixelPoint(x, y)
    }

    /** Legacy normalized-to-display conversion retained for diagnostic-only callers. */
    fun toPixels(point: NormalizedPoint, displayWidth: Int, displayHeight: Int): PixelPoint {
        require(displayWidth > 0) { "Display width must be positive" }
        require(displayHeight > 0) { "Display height must be positive" }
        val x = (point.x * (displayWidth - 1)).roundToInt().coerceIn(0, displayWidth - 1)
        val y = (point.y * (displayHeight - 1)).roundToInt().coerceIn(0, displayHeight - 1)
        return PixelPoint(x, y)
    }

    private const val MAX_ASPECT_RATIO_RELATIVE_DIFFERENCE = 0.01
}
