package com.nonamebelow.bot.automation

/**
 * Tracks only frontier cells that the minimap planner actually selected.
 *
 * Reaching a selected cell completes that one objective. If replanning abandons it,
 * the old objective becomes UNCERTAIN instead of being silently counted as cleared.
 * This tracker never declares the whole floor exhausted and never confirms stairs.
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
            val previousTarget = pendingTarget
            if (previousTarget != null && previousTarget != proposedGoal) {
                val previousId = objectiveId(previousTarget)
                objectives[previousId]?.let { previous ->
                    if (previous.status == FloorObjectiveStatus.DISCOVERED ||
                        previous.status == FloorObjectiveStatus.IN_PROGRESS
                    ) {
                        objectives[previousId] = previous.copy(
                            status = FloorObjectiveStatus.UNCERTAIN,
                            detail = "Цель сменилась при перестроении маршрута; требуется повторная проверка",
                        )
                    }
                }
            }

            val id = objectiveId(proposedGoal)
            if (id !in objectives) {
                objectives[id] = FloorObjective(
                    id = id,
                    kind = FloorObjectiveKind.FRONTIER,
                    cell = proposedGoal,
                    status = FloorObjectiveStatus.DISCOVERED,
                    detail = "Граница исследованной области на мини-карте",
                )
            }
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
