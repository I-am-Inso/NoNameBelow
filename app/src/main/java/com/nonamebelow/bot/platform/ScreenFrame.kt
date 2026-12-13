package com.nonamebelow.bot.platform

/** One tightly packed RGBA_8888 frame. Pixel order is R, G, B, A per pixel. */
data class ScreenFrame(
    val width: Int,
    val height: Int,
    val capturedAtMillis: Long,
    val pixels: ByteArray,
) {
    init {
        require(width > 0) { "Frame width must be positive" }
        require(height > 0) { "Frame height must be positive" }
        require(capturedAtMillis >= 0L) { "Capture timestamp must be non-negative" }

        val expectedBytes = width.toLong() * height.toLong() * BYTES_PER_PIXEL
        require(expectedBytes <= Int.MAX_VALUE) { "Frame is too large for a single byte array" }
        require(pixels.size.toLong() == expectedBytes) {
            "Expected $expectedBytes RGBA bytes, received ${pixels.size}"
        }
    }

    companion object {
        const val BYTES_PER_PIXEL = 4
    }
}
