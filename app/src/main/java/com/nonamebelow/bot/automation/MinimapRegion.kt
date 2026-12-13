package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame
import kotlin.math.floor

/** A read-only rectangular view into a ScreenFrame; no pixel data is copied. */
data class PixelRegion(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
) {
    init {
        require(left >= 0 && top >= 0) { "Region origin must be non-negative" }
        require(width > 0 && height > 0) { "Region dimensions must be positive" }
    }

    val rightExclusive: Int get() = left + width
    val bottomExclusive: Int get() = top + height

    /** Coordinates are local to this region, while the byte stride remains the full frame width. */
    fun rgbaAt(frame: ScreenFrame, x: Int, y: Int): RgbaPixel {
        requireFits(frame)
        if (x !in 0 until width || y !in 0 until height) {
            throw IndexOutOfBoundsException("Local pixel ($x,$y) outside region")
        }
        val frameX = left + x
        val frameY = top + y
        val offset = (frameY * frame.width + frameX) * ScreenFrame.BYTES_PER_PIXEL
        return RgbaPixel(
            red = frame.pixels[offset].toInt() and 0xFF,
            green = frame.pixels[offset + 1].toInt() and 0xFF,
            blue = frame.pixels[offset + 2].toInt() and 0xFF,
            alpha = frame.pixels[offset + 3].toInt() and 0xFF,
        )
    }

    fun requireFits(frame: ScreenFrame) {
        require(rightExclusive <= frame.width && bottomExclusive <= frame.height) {
            "Region exceeds frame bounds"
        }
    }

    companion object {
        /**
         * Converts normalized edges to pixels using floor for both edges, then clips to the frame.
         * Normalized edges may extend beyond [0,1] to support safe clipping at screen boundaries.
         */
        fun fromNormalized(
            frameWidth: Int,
            frameHeight: Int,
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
        ): PixelRegion {
            require(frameWidth > 0 && frameHeight > 0)
            require(left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite())
            require(left < right && top < bottom) { "Normalized region must have positive area" }

            val pixelLeft = floor(left * frameWidth).toInt().coerceIn(0, frameWidth)
            val pixelTop = floor(top * frameHeight).toInt().coerceIn(0, frameHeight)
            val pixelRight = floor(right * frameWidth).toInt().coerceIn(0, frameWidth)
            val pixelBottom = floor(bottom * frameHeight).toInt().coerceIn(0, frameHeight)
            require(pixelRight > pixelLeft && pixelBottom > pixelTop) {
                "Normalized region is empty after clipping to frame bounds"
            }
            return PixelRegion(
                left = pixelLeft,
                top = pixelTop,
                width = pixelRight - pixelLeft,
                height = pixelBottom - pixelTop,
            )
        }
    }
}

data class RgbaPixel(val red: Int, val green: Int, val blue: Int, val alpha: Int)
