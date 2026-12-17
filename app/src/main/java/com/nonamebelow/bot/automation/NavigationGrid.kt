package com.nonamebelow.bot.automation

data class GridPoint(val x: Int, val y: Int)

class NavigationGrid(
    val width: Int,
    val height: Int,
    val classes: Array<MinimapCellClass>,
    val confidences: FloatArray,
    val mapRevision: Long,
) {
    init {
        require(width > 0 && height > 0)
        require(classes.size == width * height)
        require(confidences.size == width * height)
        require(confidences.all { it.isFinite() && it in 0f..1f })
        require(mapRevision >= 0L)
    }

    fun contains(point: GridPoint): Boolean = point.x in 0 until width && point.y in 0 until height

    fun classAt(point: GridPoint): MinimapCellClass? =
        if (contains(point)) classes[point.y * width + point.x] else null

    fun confidenceAt(point: GridPoint): Float? =
        if (contains(point)) confidences[point.y * width + point.x] else null

    fun isTraversable(point: GridPoint, minimumConfidence: Float): Boolean =
        classAt(point) == MinimapCellClass.WALKABLE &&
            (confidenceAt(point) ?: 0f) >= minimumConfidence
}
