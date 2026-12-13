package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame

data class MinimapFrameAnalysis(
    val grid: NavigationGrid,
    val playerCell: GridPoint?,
    val playerConfidence: Float,
    val routeProposal: NavigationRouteProposal?,
    val walkableCellCount: Int,
)

/**
 * Reads the bottom-left minimap using a conservative profile measured from several
 * real dungeon moments. Unmatched pixels remain UNKNOWN and cannot be traversed.
 */
class MinimapFrameAnalyzer(
    private val blockSize: Int = 4,
    private val minimumWalkableRatio: Float = 0.35f,
) {
    init {
        require(blockSize >= 2)
        require(minimumWalkableRatio.isFinite() && minimumWalkableRatio in 0f..1f)
    }

    fun analyze(
        frame: ScreenFrame,
        visitedCells: Set<GridPoint> = emptySet(),
        blockedEdges: Set<NavigationEdge> = emptySet(),
    ): MinimapFrameAnalysis {
        val region = PixelRegion.fromNormalized(
            frameWidth = frame.width,
            frameHeight = frame.height,
            left = MINIMAP_LEFT,
            top = MINIMAP_TOP,
            right = MINIMAP_RIGHT,
            bottom = MINIMAP_BOTTOM,
        )
        val gridWidth = GRID_WIDTH
        val gridHeight = GRID_HEIGHT
        require(gridWidth > 2 && gridHeight > 2) { "Minimap region is too small" }

        val rawWalkable = BooleanArray(gridWidth * gridHeight)
        for (gy in 0 until gridHeight) for (gx in 0 until gridWidth) {
            var matches = 0
            val left = region.left + gx * region.width / gridWidth
            val right = region.left + (gx + 1) * region.width / gridWidth
            val top = region.top + gy * region.height / gridHeight
            val bottom = region.top + (gy + 1) * region.height / gridHeight
            var samples = 0
            for (y in top until bottom) for (x in left until right) {
                if (isWalkablePixel(frame, x, y)) matches++
                samples++
            }
            rawWalkable[gy * gridWidth + gx] =
                samples > 0 && matches.toFloat() / samples >= minimumWalkableRatio
        }

        // Majority filtering suppresses thin diagonal hatching; closing fills tiny gaps.
        val smoothed = majorityFilter(rawWalkable, gridWidth, gridHeight)
        val closed = closeSmallGaps(smoothed, gridWidth, gridHeight)
        val classes = Array(closed.size) { index ->
            if (closed[index]) MinimapCellClass.WALKABLE else MinimapCellClass.UNKNOWN
        }
        val confidences = FloatArray(closed.size) { index ->
            if (closed[index]) WALKABLE_CONFIDENCE else 0f
        }
        val walkableCount = closed.count { it }
        val grid = NavigationGrid(
            width = gridWidth,
            height = gridHeight,
            classes = classes,
            confidences = confidences,
            mapRevision = fingerprint(closed),
        )

        val marker = locateBrightPlayerMarker(frame, region)
        val playerCell = marker?.let { (centerX, centerY, _) ->
            nearestWalkableCell(
                grid,
                GridPoint(
                    x = (((centerX - region.left) / region.width) * gridWidth).toInt(),
                    y = (((centerY - region.top) / region.height) * gridHeight).toInt(),
                ),
                maximumRadius = 4,
            )
        }
        val route = playerCell?.let {
            FrontierRoutePlanner.propose(
                grid = grid,
                start = it,
                visited = visitedCells,
                blockedEdges = blockedEdges,
                minimumConfidence = MINIMUM_GRID_CONFIDENCE,
            )
        }

        return MinimapFrameAnalysis(
            grid = grid,
            playerCell = playerCell,
            playerConfidence = marker?.third ?: 0f,
            routeProposal = route,
            walkableCellCount = walkableCount,
        )
    }

    private fun isWalkablePixel(frame: ScreenFrame, x: Int, y: Int): Boolean {
        val offset = (y * frame.width + x) * ScreenFrame.BYTES_PER_PIXEL
        if ((frame.pixels[offset + 3].toInt() and 0xFF) < 128) return false
        val red = frame.pixels[offset].toInt() and 0xFF
        val green = frame.pixels[offset + 1].toInt() and 0xFF
        val blue = frame.pixels[offset + 2].toInt() and 0xFF
        return red in 35..180 && green in 30..160 && blue in 20..120 &&
            red >= green * 0.90f && green >= blue * 0.88f
    }

    private fun isPlayerMarkerPixel(frame: ScreenFrame, x: Int, y: Int): Boolean {
        val offset = (y * frame.width + x) * ScreenFrame.BYTES_PER_PIXEL
        if ((frame.pixels[offset + 3].toInt() and 0xFF) < 128) return false
        val red = frame.pixels[offset].toInt() and 0xFF
        val green = frame.pixels[offset + 1].toInt() and 0xFF
        val blue = frame.pixels[offset + 2].toInt() and 0xFF
        return red >= 180 && green >= 150 && blue >= 80 &&
            red >= green * 0.90f && green >= blue * 0.80f
    }

    private fun locateBrightPlayerMarker(
        frame: ScreenFrame,
        region: PixelRegion,
    ): Triple<Float, Float, Float>? {
        val area = region.width * region.height
        val visited = BooleanArray(area)
        val queue = IntArray(area)
        var bestArea = 0
        var bestCenterX = 0f
        var bestCenterY = 0f

        for (startY in 0 until region.height) for (startX in 0 until region.width) {
            val start = startY * region.width + startX
            if (visited[start] || !isPlayerMarkerPixel(frame, region.left + startX, region.top + startY)) continue

            var head = 0
            var tail = 0
            queue[tail++] = start
            visited[start] = true
            var minX = startX
            var maxX = startX
            var minY = startY
            var maxY = startY
            var componentArea = 0

            while (head < tail) {
                val current = queue[head++]
                val x = current % region.width
                val y = current / region.width
                componentArea++
                minX = minOf(minX, x)
                maxX = maxOf(maxX, x)
                minY = minOf(minY, y)
                maxY = maxOf(maxY, y)

                for (dy in -1..1) for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val nx = x + dx
                    val ny = y + dy
                    if (nx !in 0 until region.width || ny !in 0 until region.height) continue
                    val index = ny * region.width + nx
                    if (!visited[index] && isPlayerMarkerPixel(frame, region.left + nx, region.top + ny)) {
                        visited[index] = true
                        queue[tail++] = index
                    }
                }
            }

            val boxWidth = maxX - minX + 1
            val boxHeight = maxY - minY + 1
            if (componentArea !in MIN_MARKER_AREA..MAX_MARKER_AREA) continue
            if (boxWidth > MAX_MARKER_EDGE || boxHeight > MAX_MARKER_EDGE) continue
            if (componentArea > bestArea) {
                bestArea = componentArea
                bestCenterX = region.left + (minX + maxX) / 2f
                bestCenterY = region.top + (minY + maxY) / 2f
            }
        }
        if (bestArea == 0) return null
        val confidence = (0.82f + bestArea / 600f * 0.13f).coerceIn(0.82f, 0.95f)
        return Triple(bestCenterX, bestCenterY, confidence)
    }

    private fun nearestWalkableCell(
        grid: NavigationGrid,
        candidate: GridPoint,
        maximumRadius: Int,
    ): GridPoint? {
        for (radius in 0..maximumRadius) {
            var best: GridPoint? = null
            var bestDistance = Int.MAX_VALUE
            for (y in candidate.y - radius..candidate.y + radius) {
                for (x in candidate.x - radius..candidate.x + radius) {
                    val point = GridPoint(x, y)
                    if (!grid.isTraversable(point, MINIMUM_GRID_CONFIDENCE)) continue
                    val dx = x - candidate.x
                    val dy = y - candidate.y
                    val distance = dx * dx + dy * dy
                    if (distance < bestDistance) {
                        bestDistance = distance
                        best = point
                    }
                }
            }
            if (best != null) return best
        }
        return null
    }

    private fun majorityFilter(source: BooleanArray, width: Int, height: Int): BooleanArray {
        val result = BooleanArray(source.size)
        for (y in 0 until height) for (x in 0 until width) {
            var count = 0
            for (dy in -1..1) for (dx in -1..1) {
                val nx = x + dx
                val ny = y + dy
                if (nx in 0 until width && ny in 0 until height && source[ny * width + nx]) count++
            }
            result[y * width + x] = count >= 5
        }
        return result
    }

    private fun closeSmallGaps(source: BooleanArray, width: Int, height: Int): BooleanArray {
        val dilated = BooleanArray(source.size)
        for (y in 0 until height) for (x in 0 until width) {
            var found = false
            for (dy in -1..1) for (dx in -1..1) {
                val nx = x + dx
                val ny = y + dy
                if (nx in 0 until width && ny in 0 until height && source[ny * width + nx]) found = true
            }
            dilated[y * width + x] = found
        }
        val eroded = BooleanArray(source.size)
        for (y in 0 until height) for (x in 0 until width) {
            var all = true
            for (dy in -1..1) for (dx in -1..1) {
                val nx = x + dx
                val ny = y + dy
                if (nx !in 0 until width || ny !in 0 until height || !dilated[ny * width + nx]) all = false
            }
            eroded[y * width + x] = all
        }
        return eroded
    }

    private fun fingerprint(cells: BooleanArray): Long {
        var hash = 1_469_598_103_934_665_603L
        for (walkable in cells) {
            hash = (hash xor if (walkable) 1L else 0L) * 1_099_511_628_211L
        }
        return hash and Long.MAX_VALUE
    }

    private companion object {
        const val GRID_WIDTH = 60
        const val GRID_HEIGHT = 65
        const val MINIMAP_LEFT = 0.049f
        const val MINIMAP_TOP = 0.734f
        const val MINIMAP_RIGHT = 0.246f
        const val MINIMAP_BOTTOM = 0.830f
        const val MIN_MARKER_AREA = 8
        const val MAX_MARKER_AREA = 2_000
        const val MAX_MARKER_EDGE = 100
        const val WALKABLE_CONFIDENCE = 0.90f
        const val MINIMUM_GRID_CONFIDENCE = 0.85f
    }
}
