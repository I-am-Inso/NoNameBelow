package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.NormalizedPoint
import com.nonamebelow.bot.platform.ScreenFrame

data class PlayerCandidate(
    val center: NormalizedPoint,
    val confidence: Float,
    val boundsLeft: Float,
    val boundsTop: Float,
    val boundsRight: Float,
    val boundsBottom: Float,
)

/**
 * Finds purple/magenta sprite candidates in the playable field.
 *
 * This is a candidate detector, not an identity guarantee: other purple game
 * objects can resemble the hero. Callers must retain the confidence threshold
 * and temporal tracking before using a candidate for movement decisions.
 */
class PlayerLocator(
    private val minimumAreaPixels: Int = 450,
) {
    fun locate(frame: ScreenFrame): PlayerCandidate? {
        val width = frame.width
        val height = frame.height
        val left = (width * FIELD_LEFT).toInt()
        val right = (width * FIELD_RIGHT).toInt()
        val top = (height * FIELD_TOP).toInt()
        val bottom = (height * FIELD_BOTTOM).toInt()
        val roiWidth = right - left
        val roiHeight = bottom - top
        val visited = BooleanArray(roiWidth * roiHeight)
        val queue = IntArray(roiWidth * roiHeight)
        var best: PlayerCandidate? = null
        var bestScore = 0f

        for (startY in 0 until roiHeight) {
            for (startX in 0 until roiWidth) {
                val start = startY * roiWidth + startX
                if (visited[start] || !isHeroColor(frame, left + startX, top + startY)) continue

                var head = 0
                var tail = 0
                queue[tail++] = start
                visited[start] = true
                var minX = startX
                var maxX = startX
                var minY = startY
                var maxY = startY
                var area = 0

                while (head < tail) {
                    val current = queue[head++]
                    val x = current % roiWidth
                    val y = current / roiWidth
                    area++
                    minX = minOf(minX, x)
                    maxX = maxOf(maxX, x)
                    minY = minOf(minY, y)
                    maxY = maxOf(maxY, y)

                    for (dy in -1..1) for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val nx = x + dx
                        val ny = y + dy
                        if (nx !in 0 until roiWidth || ny !in 0 until roiHeight) continue
                        val index = ny * roiWidth + nx
                        if (!visited[index] && isHeroColor(frame, left + nx, top + ny)) {
                            visited[index] = true
                            queue[tail++] = index
                        }
                    }
                }

                val boxWidth = maxX - minX + 1
                val boxHeight = maxY - minY + 1
                if (area < minimumAreaPixels || boxWidth !in 12..100 || boxHeight !in 25..160) continue
                val aspect = boxWidth.toFloat() / boxHeight
                if (aspect !in 0.20f..1.15f) continue

                val sizeScore = (area / 1_800f).coerceIn(0f, 1f)
                val shapeScore = (1f - kotlin.math.abs(aspect - 0.55f)).coerceIn(0f, 1f)
                val confidence = (0.55f * sizeScore + 0.45f * shapeScore).coerceIn(0f, 0.95f)
                if (confidence > bestScore) {
                    bestScore = confidence
                    best = PlayerCandidate(
                        center = NormalizedPoint(
                            x = (left + (minX + maxX) / 2f) / width,
                            y = (top + (minY + maxY) / 2f) / height,
                        ),
                        confidence = confidence,
                        boundsLeft = (left + minX).toFloat() / width,
                        boundsTop = (top + minY).toFloat() / height,
                        boundsRight = (left + maxX + 1).toFloat() / width,
                        boundsBottom = (top + maxY + 1).toFloat() / height,
                    )
                }
            }
        }
        return best
    }

    private fun isHeroColor(frame: ScreenFrame, x: Int, y: Int): Boolean {
        val offset = (y * frame.width + x) * ScreenFrame.BYTES_PER_PIXEL
        val red = frame.pixels[offset].toInt() and 0xFF
        val green = frame.pixels[offset + 1].toInt() and 0xFF
        val blue = frame.pixels[offset + 2].toInt() and 0xFF
        val maximum = maxOf(red, green, blue)
        val minimum = minOf(red, green, blue)
        val delta = maximum - minimum
        if (maximum == 0 || delta == 0) return false

        // Approximate HSV hue in degrees, without allocating per-pixel objects.
        val hue = when (maximum) {
            red -> 60f * (((green - blue).toFloat() / delta) % 6f)
            green -> 60f * ((blue - red).toFloat() / delta + 2f)
            else -> 60f * ((red - green).toFloat() / delta + 4f)
        }.let { if (it < 0f) it + 360f else it }
        val saturation = delta.toFloat() / maximum
        return hue in 250f..355f && saturation >= 0.22f && maximum >= 35
    }

    private companion object {
        const val FIELD_LEFT = 0.10f
        const val FIELD_RIGHT = 0.90f
        const val FIELD_TOP = 0.17f
        const val FIELD_BOTTOM = 0.84f
    }
}
