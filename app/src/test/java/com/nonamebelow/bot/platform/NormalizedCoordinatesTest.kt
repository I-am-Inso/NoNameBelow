package com.nonamebelow.bot.platform

object NormalizedCoordinatesTest {
    @JvmStatic
    fun main(args: Array<String>) {
        val displaySizes = listOf(1080 to 2400, 2400 to 1080, 1440 to 3200, 1 to 1)
        for ((width, height) in displaySizes) {
            val topLeft = DisplayCoordinateMapper.toPixels(NormalizedPoint(0f, 0f), width, height)
            val bottomRight = DisplayCoordinateMapper.toPixels(NormalizedPoint(1f, 1f), width, height)
            check(topLeft == PixelPoint(0, 0))
            check(bottomRight == PixelPoint(width - 1, height - 1))
            check(bottomRight.x in 0 until width && bottomRight.y in 0 until height)
        }
        val center = DisplayCoordinateMapper.toPixels(NormalizedPoint(0.5f, 0.5f), 1080, 2400)
        check(center == PixelPoint(540, 1200))
        expectFailure { DisplayCoordinateMapper.toPixels(NormalizedPoint(0.5f, 0.5f), 0, 100) }
        println("NormalizedCoordinatesTest: 14 checks passed")
    }

    private inline fun expectFailure(block: () -> Unit) {
        try { block() } catch (_: IllegalArgumentException) { return }
        error("Expected invalid display dimensions to be rejected")
    }
}
