package com.nonamebelow.bot.platform

import kotlin.math.roundToInt

data class PixelPoint(val x: Int, val y: Int)

/** Maps display-independent points against the live display size at dispatch time. */
object DisplayCoordinateMapper {
    fun toPixels(point: NormalizedPoint, displayWidth: Int, displayHeight: Int): PixelPoint {
        require(displayWidth > 0) { "Display width must be positive" }
        require(displayHeight > 0) { "Display height must be positive" }
        val x = (point.x * (displayWidth - 1)).roundToInt().coerceIn(0, displayWidth - 1)
        val y = (point.y * (displayHeight - 1)).roundToInt().coerceIn(0, displayHeight - 1)
        return PixelPoint(x, y)
    }
}
