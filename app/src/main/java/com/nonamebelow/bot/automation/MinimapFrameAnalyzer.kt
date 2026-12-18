package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame

data class MinimapFrameAnalysis(
    val grid: NavigationGrid,
    val playerCell: GridPoint?,
    val playerConfidence: Float,
    val routeProposal: NavigationRouteProposal?,
    val walkableCellCount: Int,
    val playerMarkerCandidateCount: Int = 0,
    val playerMarkerAmbiguous: Boolean = false,
    val playerMarkerCandidateDiagnostics: List<String> = emptyList(),
    val playerMarkerRejectedDiagnostics: List<String> = emptyList(),
    val playerMarkerPixelCount: Int = 0,
)

/**
 * Reads the bottom-left minimap conservatively. Unmatched pixels remain UNKNOWN.
 *
 * No morphological closing/majority expansion is applied: a one-cell wall or narrow
 * obstacle must never be silently converted into a traversable corridor.
 */
class MinimapFrameAnalyzer(
    private val blockSize: Int = 4,
    private val minimumWalkableRatio: Float = 0.35f,
    private val collectMarkerDiagnostics: Boolean = false,
) {
    private data class MarkerCandidate(
        val centerX: Float,
        val centerY: Float,
        val area: Int,
        val bounds: String,
        val aspectRatio: Float,
        val fillRatio: Float,
        val goldRatio: Float,
    )

    private data class MarkerSearchResult(
        val marker: Triple<Float, Float, Float>?,
        val candidateCount: Int,
        val ambiguous: Boolean,
        val candidates: List<MarkerCandidate>,
        val rejectedDiagnostics: List<String>,
        val pixelCount: Int,
    )

    init {
        require(blockSize >= 2)
        require(minimumWalkableRatio.isFinite() && minimumWalkableRatio in 0f..1f)
    }

    fun analyze(
        frame: ScreenFrame,
        visitedCells: Set<GridPoint> = emptySet(),
        blockedEdges: Set<NavigationEdge> = emptySet(),
        deferredMinimapDestinations: Set<GridPoint> = emptySet(),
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

        val walkable = BooleanArray(gridWidth * gridHeight)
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
            walkable[gy * gridWidth + gx] =
                samples > 0 && matches.toFloat() / samples >= minimumWalkableRatio
        }

        val classes = Array(walkable.size) { index ->
            if (walkable[index]) MinimapCellClass.WALKABLE else MinimapCellClass.UNKNOWN
        }
        val confidences = FloatArray(walkable.size) { index ->
            if (walkable[index]) WALKABLE_CONFIDENCE else 0f
        }
        val walkableCount = walkable.count { it }
        val grid = NavigationGrid(
            width = gridWidth,
            height = gridHeight,
            classes = classes,
            confidences = confidences,
            mapRevision = fingerprint(walkable),
        )

        val markerSearch = locateBrightPlayerMarker(frame, region)
        val marker = markerSearch.marker
        val playerCell = marker?.let { (centerX, centerY, _) ->
            nearestWalkableCell(
                grid,
                GridPoint(
                    x = (((centerX - region.left) / region.width) * gridWidth).toInt(),
                    y = (((centerY - region.top) / region.height) * gridHeight).toInt(),
                ),
                maximumRadius = 2,
            )
        }
        val route = playerCell?.let {
            FrontierRoutePlanner.propose(
                grid = grid,
                start = it,
                visited = visitedCells,
                blockedEdges = blockedEdges,
                minimumConfidence = MINIMUM_GRID_CONFIDENCE,
                deferredMinimapDestinations = deferredMinimapDestinations,
            )
        }

        return MinimapFrameAnalysis(
            grid = grid,
            playerCell = playerCell,
            playerConfidence = marker?.third ?: 0f,
            routeProposal = route,
            walkableCellCount = walkableCount,
            playerMarkerCandidateCount = markerSearch.candidateCount,
            playerMarkerAmbiguous = markerSearch.ambiguous,
            playerMarkerCandidateDiagnostics = if (collectMarkerDiagnostics) markerSearch.candidates.map { candidate ->
                val gridCell = GridPoint(
                    x = (((candidate.centerX - region.left) / region.width) * gridWidth).toInt(),
                    y = (((candidate.centerY - region.top) / region.height) * gridHeight).toInt(),
                )
                val snapped = nearestWalkableCell(grid, gridCell, maximumRadius = 2)
                "bounds=${candidate.bounds},area=${candidate.area},aspect=${"%.2f".format(candidate.aspectRatio)},fill=${"%.2f".format(candidate.fillRatio)},gold=${"%.2f".format(candidate.goldRatio)},cell=$gridCell,snap=$snapped"
            } else emptyList(),
            playerMarkerRejectedDiagnostics = markerSearch.rejectedDiagnostics,
            playerMarkerPixelCount = markerSearch.pixelCount,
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
        val goldMarker = red >= 180 && green >= 150 && blue >= 80 &&
            red >= green * 0.90f && green >= blue * 0.80f
        // Some game builds/themes render the player marker violet rather than gold.
        // Keep this as a second candidate color; two-frame player stabilization still applies.
        val violetMarker = red >= 105 && blue >= 145 &&
            blue > green * 1.25f && red > green * 1.15f &&
            kotlin.math.abs(red - blue) <= 110
        return goldMarker || violetMarker
    }

    private fun isGoldPlayerMarkerPixel(frame: ScreenFrame, x: Int, y: Int): Boolean {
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
    ): MarkerSearchResult {
        val area = region.width * region.height
        val visited = BooleanArray(area)
        val queue = IntArray(area)
        val candidates = mutableListOf<MarkerCandidate>()
        val rejectedDiagnostics = mutableListOf<Pair<Int, String>>()
        var totalMarkerPixels = 0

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
            var goldPixels = 0

            while (head < tail) {
                val current = queue[head++]
                val x = current % region.width
                val y = current / region.width
                componentArea++
                if (isGoldPlayerMarkerPixel(frame, region.left + x, region.top + y)) goldPixels++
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
            // Closed-passage bars are elongated; the player glyph is compact.
            val aspectRatio = maxOf(boxWidth, boxHeight).toFloat() / minOf(boxWidth, boxHeight)
            val fillRatio = componentArea.toFloat() / (boxWidth * boxHeight)
            val goldRatio = goldPixels.toFloat() / componentArea
            if (collectMarkerDiagnostics) totalMarkerPixels += componentArea
            val localCenterX = (minX + maxX) / 2f
            val topCenterCompass = minY <= region.height * COMPASS_TOP_BAND_RATIO &&
                kotlin.math.abs(localCenterX - region.width / 2f) <= region.width * COMPASS_CENTER_BAND_RATIO
            // A real player glow can merge with a nearby minimap outline and become
            // moderately elongated. Keep this narrow exception separate from solid
            // short passage bars: those have much smaller area and high fill ratio.
            val elongatedPlayerGlow =
                aspectRatio <= MAX_ELONGATED_PLAYER_GLOW_ASPECT_RATIO &&
                    componentArea >= MIN_ELONGATED_PLAYER_GLOW_AREA &&
                    minOf(boxWidth, boxHeight) >= MIN_ELONGATED_PLAYER_GLOW_SHORT_EDGE &&
                    fillRatio in MIN_ELONGATED_PLAYER_GLOW_FILL_RATIO..MAX_ELONGATED_PLAYER_GLOW_FILL_RATIO
            val rejectionReason = when {
                topCenterCompass -> "top-center-compass"
                componentArea !in MIN_MARKER_AREA..MAX_MARKER_AREA -> "area"
                boxWidth > MAX_MARKER_EDGE || boxHeight > MAX_MARKER_EDGE -> "edge"
                aspectRatio > MAX_MARKER_ASPECT_RATIO && !elongatedPlayerGlow -> "aspect"
                fillRatio < MIN_MARKER_FILL_RATIO && !elongatedPlayerGlow -> "fill"
                else -> null
            }
            if (rejectionReason != null) {
                if (collectMarkerDiagnostics && componentArea >= 4) {
                    rejectedDiagnostics += componentArea to
                        "reason=$rejectionReason,bounds=$minX,$minY-$maxX,$maxY,area=$componentArea," +
                        "aspect=${"%.2f".format(aspectRatio)},fill=${"%.2f".format(fillRatio)},gold=${"%.2f".format(goldRatio)}"
                }
                continue
            }

            candidates += MarkerCandidate(
                centerX = region.left + (minX + maxX) / 2f,
                centerY = region.top + (minY + maxY) / 2f,
                area = componentArea,
                bounds = "$minX,$minY-$maxX,$maxY",
                aspectRatio = aspectRatio,
                fillRatio = fillRatio,
                goldRatio = goldRatio,
            )
        }

        val rejected = rejectedDiagnostics.sortedByDescending { it.first }.take(MAX_REJECTED_MARKER_DIAGNOSTICS).map { it.second }
        if (candidates.isEmpty()) {
            return MarkerSearchResult(null, 0, false, emptyList(), rejected, totalMarkerPixels)
        }
        val ranked = candidates.sortedByDescending { it.area }
        val best = ranked.first()
        val ambiguous = ranked.size > 1 &&
            ranked[1].area.toFloat() / best.area >= AMBIGUOUS_MARKER_AREA_RATIO
        if (ambiguous) return MarkerSearchResult(null, ranked.size, true, ranked, rejected, totalMarkerPixels)

        val confidence = (0.82f + best.area / 600f * 0.13f).coerceIn(0.82f, 0.95f)
        return MarkerSearchResult(
            marker = Triple(best.centerX, best.centerY, confidence),
            candidateCount = ranked.size,
            ambiguous = false,
            candidates = ranked,
            rejectedDiagnostics = rejected,
            pixelCount = totalMarkerPixels,
        )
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

    private fun fingerprint(cells: BooleanArray): Long {
        var hash = 1_469_598_103_934_665_603L
        for (walkable in cells) {
            hash = (hash xor if (walkable) 1L else 0L) * 1_099_511_628_211L
        }
        return hash and Long.MAX_VALUE
    }

    companion object {
        private const val GRID_WIDTH = 60
        private const val GRID_HEIGHT = 65
        private const val MINIMAP_LEFT = 0.049f
        private const val MINIMAP_TOP = 0.734f
        private const val MINIMAP_RIGHT = 0.246f
        private const val MINIMAP_BOTTOM = 0.830f

        fun isPointInsideMinimap(point: com.nonamebelow.bot.platform.NormalizedPoint): Boolean =
            point.x >= MINIMAP_LEFT && point.x <= MINIMAP_RIGHT &&
                point.y >= MINIMAP_TOP && point.y <= MINIMAP_BOTTOM
        private const val MIN_MARKER_AREA = 8
        private const val MAX_MARKER_AREA = 2_000
        private const val MAX_MARKER_EDGE = 100
        private const val MAX_MARKER_ASPECT_RATIO = 2.0f
        private const val MAX_ELONGATED_PLAYER_GLOW_ASPECT_RATIO = 2.8f
        private const val MIN_ELONGATED_PLAYER_GLOW_AREA = 250
        private const val MIN_ELONGATED_PLAYER_GLOW_SHORT_EDGE = 20
        private const val MIN_ELONGATED_PLAYER_GLOW_FILL_RATIO = 0.10f
        private const val MAX_ELONGATED_PLAYER_GLOW_FILL_RATIO = 0.20f
        private const val COMPASS_TOP_BAND_RATIO = 0.08f
        private const val COMPASS_CENTER_BAND_RATIO = 0.12f
        private const val MAX_REJECTED_MARKER_DIAGNOSTICS = 12
        private const val MIN_MARKER_FILL_RATIO = 0.12f
        private const val AMBIGUOUS_MARKER_AREA_RATIO = 0.80f
        private const val WALKABLE_CONFIDENCE = 0.90f
        const val MINIMUM_GRID_CONFIDENCE = 0.85f
    }
}
