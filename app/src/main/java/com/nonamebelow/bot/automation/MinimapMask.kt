package com.nonamebelow.bot.automation

enum class MinimapCellClass {
    WALKABLE,
    BLOCKED,
    PLAYER_CANDIDATE,
    TARGET_CANDIDATE,
    UNKNOWN,
}

/** Dense immutable classification result for one extracted minimap region. */
class MinimapMask(
    val width: Int,
    val height: Int,
    private val classes: ByteArray,
    private val confidences: FloatArray,
) {
    init {
        require(width > 0 && height > 0)
        require(classes.size == width * height)
        require(confidences.size == width * height)
    }

    fun classAt(x: Int, y: Int): MinimapCellClass {
        val index = indexOf(x, y)
        return MinimapCellClass.values()[classes[index].toInt()]
    }

    fun confidenceAt(x: Int, y: Int): Float = confidences[indexOf(x, y)]

    private fun indexOf(x: Int, y: Int): Int {
        if (x !in 0 until width || y !in 0 until height) {
            throw IndexOutOfBoundsException("Mask coordinate ($x,$y) outside ${width}x${height}")
        }
        return y * width + x
    }

    companion object {
        internal fun encode(type: MinimapCellClass): Byte = type.ordinal.toByte()
    }
}
