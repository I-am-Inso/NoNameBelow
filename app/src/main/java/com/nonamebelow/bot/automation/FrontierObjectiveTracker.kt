package com.nonamebelow.bot.automation

/**
 * Tracks only frontier cells that the minimap planner actually selected.
 *
 * Reaching a selected cell completes that one geometric approach objective.
 * Replanning does not make an abandoned target uncertain: it remains IN_PROGRESS
 * and may be selected again. This tracker never declares the whole floor exhausted
 * and never confirms stairs.
 */
class FrontierObjectiveTracker {
    private val objectives = linkedMapOf<String, FloorObjective>()
    private var pendingTarget: GridPoint? = null

    fun observe(
        stablePlayerCell: GridPoint?,
        proposedGoal: GridPoint?,
    ): FloorCoverageEvidence? {
        val pending = pendingTarget
        if (pending != null && stablePlayerCell == pending) {
            val id = objectiveId(pending)
            objectives[id]?.let {
                objectives[id] = it.copy(
                    status = FloorObjectiveStatus.COMPLETED,
                    detail = null,
                )
            }
            pendingTarget = null
        }

        if (proposedGoal != null && proposedGoal != stablePlayerCell) {
            val id = objectiveId(proposedGoal)
            val existing = objectives[id]
            if (existing == null) {
                objectives[id] = FloorObjective(
                    id = id,
                    kind = FloorObjectiveKind.FRONTIER,
                    cell = proposedGoal,
                    status = FloorObjectiveStatus.DISCOVERED,
                    detail = "Граница исследованной области на мини-карте",
                )
            }
            val selected = objectives.getValue(id)
            if (selected.status == FloorObjectiveStatus.DISCOVERED || selected.status == FloorObjectiveStatus.UNCERTAIN) {
                objectives[id] = selected.copy(status = FloorObjectiveStatus.IN_PROGRESS)
            }
            // A different planner choice is not evidence that the previous route is
            // blocked or ambiguous. Its objective remains IN_PROGRESS for later review. 
            pendingTarget = proposedGoal
        }

        if (objectives.isEmpty()) return null
        return FloorCoverageEvidence(
            objectives = objectives.values.toList(),
            frontierScanComplete = false,
            stairsConfirmedReachable = false,
        )
    }

    fun reset() {
        objectives.clear()
        pendingTarget = null
    }

    private fun objectiveId(point: GridPoint) = "frontier:${point.x}:${point.y}"
}
