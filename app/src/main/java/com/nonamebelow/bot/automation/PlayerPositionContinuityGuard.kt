package com.nonamebelow.bot.automation

import kotlin.math.abs
import kotlin.math.ceil

/**
 * Rejects player-marker candidates that would require implausible movement from the
 * last position confirmed by consecutive frames. A rejected candidate never moves
 * the anchor, so a persistent decorative minimap icon cannot become the new origin.
 */
internal class PlayerPositionContinuityGuard(
    private val maximumCellsPerSecond: Double = DEFAULT_MAXIMUM_CELLS_PER_SECOND,
    private val snapToleranceCells: Int = DEFAULT_SNAP_TOLERANCE_CELLS,
) {
    var confirmedCell: GridPoint? = null
        private set

    var confirmedAtMillis: Long = Long.MIN_VALUE
        private set

    init {
        require(maximumCellsPerSecond > 0.0)
        require(snapToleranceCells >= 0)
    }

    fun evaluate(candidate: GridPoint, capturedAtMillis: Long): PlayerPositionContinuityDecision {
        val origin = confirmedCell
            ?: return PlayerPositionContinuityDecision(accepted = true)
        val elapsedMillis = capturedAtMillis - confirmedAtMillis
        val displacement = abs(candidate.x - origin.x) + abs(candidate.y - origin.y)
        if (elapsedMillis <= 0L) {
            return PlayerPositionContinuityDecision(
                accepted = false,
                previousCell = origin,
                displacementCells = displacement,
                maximumAllowedCells = 0,
                elapsedMillis = elapsedMillis,
            )
        }

        val maximumAllowed = minOf(
            MAX_ALLOWED_DISPLACEMENT_CELLS,
            snapToleranceCells + ceil(elapsedMillis * maximumCellsPerSecond / MILLIS_PER_SECOND).toInt(),
        )
        return PlayerPositionContinuityDecision(
            accepted = displacement <= maximumAllowed,
            previousCell = origin,
            displacementCells = displacement,
            maximumAllowedCells = maximumAllowed,
            elapsedMillis = elapsedMillis,
        )
    }

    fun confirm(candidate: GridPoint, capturedAtMillis: Long): Boolean {
        if (!evaluate(candidate, capturedAtMillis).accepted) return false
        confirmedCell = candidate
        confirmedAtMillis = capturedAtMillis
        return true
    }

    fun reset() {
        confirmedCell = null
        confirmedAtMillis = Long.MIN_VALUE
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000.0
        const val DEFAULT_MAXIMUM_CELLS_PER_SECOND = 8.0
        const val DEFAULT_SNAP_TOLERANCE_CELLS = 2
        const val MAX_ALLOWED_DISPLACEMENT_CELLS = 20
    }
}

internal data class PlayerPositionContinuityDecision(
    val accepted: Boolean,
    val previousCell: GridPoint? = null,
    val displacementCells: Int? = null,
    val maximumAllowedCells: Int? = null,
    val elapsedMillis: Long? = null,
)
