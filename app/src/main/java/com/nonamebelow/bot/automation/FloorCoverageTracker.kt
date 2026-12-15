package com.nonamebelow.bot.automation

/**
 * The floor objective is independent from the navigation route:
 * a floor can contain a reachable exit while still having unfinished rooms/loot.
 */
enum class FloorExplorationMode {
    /** Explore every discovered reachable branch and required optional objective before descending. */
    FULL_CLEAR,
    /** Descend as soon as the stairs/exit are positively confirmed reachable. */
    FAST_EXIT,
}

enum class FloorObjectiveKind {
    FRONTIER,
    ROOM,
    CHEST,
    STAIRS,
}

enum class FloorObjectiveStatus {
    DISCOVERED,
    IN_PROGRESS,
    COMPLETED,
    BLOCKED,
    UNCERTAIN,
}

/**
 * Positive proof that a traversal frontier is physically obstructed. A free-form
 * reason or a movement timeout is not sufficient: the same local detector must
 * confirm the obstruction on two distinct captured frames.
 */
data class ConfirmedObstructionEvidence(
    val detectorId: String,
    val firstSourceFrameId: Long,
    val secondSourceFrameId: Long,
    val observedAtMillis: Long,
    val reason: String,
) {
    init {
        require(detectorId.isNotBlank())
        require(firstSourceFrameId >= 0L && secondSourceFrameId >= 0L)
        require(firstSourceFrameId != secondSourceFrameId) { "Obstruction confirmation requires two distinct frames" }
        require(observedAtMillis >= 0L)
        require(reason.isNotBlank())
    }
}

data class FloorObjective(
    val id: String,
    val kind: FloorObjectiveKind,
    val cell: GridPoint?,
    val status: FloorObjectiveStatus,
    val detail: String? = null,
    /** Optional objectives are explicit; all objectives fail closed by default. */
    val required: Boolean = true,
    /** Present only while BLOCKED; free-form detail alone never proves obstruction. */
    val obstructionEvidence: ConfirmedObstructionEvidence? = null,
) {
    init {
        require(id.isNotBlank())
        require(obstructionEvidence == null || status == FloorObjectiveStatus.BLOCKED)
    }
}

/**
 * Session-local coverage ledger. It deliberately does not infer that crossing a
 * corridor clears a room or that an inaccessible/uncertain objective is completed.
 *
 * Visited cells are navigation memory, not blocked cells: callers may route through
 * them repeatedly while travelling between objectives.
 */
class FloorCoverageTracker(
    val mode: FloorExplorationMode = FloorExplorationMode.FULL_CLEAR,
) {
    private val entries = linkedMapOf<String, FloorObjective>()
    private var frontierScanComplete = false

    val isFrontierScanComplete: Boolean
        get() = frontierScanComplete

    val objectives: List<FloorObjective>
        get() = entries.values.toList()

    /** Required work that is neither completed nor a confirmed inaccessible frontier. */
    val unresolvedCount: Int
        get() = entries.values.count { it.required && !it.isResolvedForFullClear() }

    /**
     * FULL_CLEAR means all discovered required work is resolved and no reachable
     * frontier remains. A confirmed BLOCKED frontier is a terminal inaccessible
     * route, not an unfinished room/loot objective. This does not claim 100% map
     * coverage or clear unknown space beyond that obstruction.
     */
    val isFullClearSatisfied: Boolean
        get() {
            val requiredObjectives = entries.values.filter { it.required }
            return requiredObjectives.isNotEmpty() && frontierScanComplete &&
                requiredObjectives.all { it.isResolvedForFullClear() }
        }

    /** @deprecated Use isFullClearSatisfied; map coverage is not the FULL_CLEAR contract. */
    @Deprecated("Use isFullClearSatisfied; FULL_CLEAR does not mean 100% map coverage")
    val isPerfectClear: Boolean
        get() = isFullClearSatisfied

    val coveragePercent: Int
        get() = if (entries.isEmpty()) 0
        else {
            val requiredObjectives = entries.values.filter { it.required }
            if (requiredObjectives.isEmpty()) 0 else {
                val raw = (requiredObjectives.count { it.status == FloorObjectiveStatus.COMPLETED } * 100) / requiredObjectives.size
                if (frontierScanComplete) raw else raw.coerceAtMost(99)
            }
        }

    /** Add a newly observed room/frontier/chest/stairs objective without erasing its progress. */
    fun discover(
        id: String,
        kind: FloorObjectiveKind,
        cell: GridPoint?,
        required: Boolean = true,
    ): FloorObjective {
        require(id.isNotBlank())
        val existing = entries[id]
        val updated = if (existing == null) {
            FloorObjective(id, kind, cell, FloorObjectiveStatus.DISCOVERED, required = required)
        } else {
            existing.copy(kind = kind, cell = cell ?: existing.cell, required = existing.required || required)
        }
        entries[id] = updated
        if (kind == FloorObjectiveKind.FRONTIER && existing == null) frontierScanComplete = false
        return updated
    }

    fun markInProgress(id: String) = updateStatus(id, FloorObjectiveStatus.IN_PROGRESS)
    fun complete(id: String) = updateStatus(id, FloorObjectiveStatus.COMPLETED)
    /** Mark BLOCKED only with a detector-backed, two-frame obstruction proof. */
    fun markBlocked(id: String, evidence: ConfirmedObstructionEvidence) {
        val current = entries[id] ?: error("Unknown floor objective: $id")
        entries[id] = current.copy(
            status = FloorObjectiveStatus.BLOCKED,
            detail = evidence.reason,
            obstructionEvidence = evidence,
        )
    }
    fun markUncertain(id: String, reason: String) =
        updateStatus(id, FloorObjectiveStatus.UNCERTAIN, reason)

    fun applyEvidence(evidence: FloorCoverageEvidence) {
        // Keep the pre-merge IDs so a newly discovered frontier can invalidate a
        // previous exhaustion result even when its first observation is terminal.
        val newFrontierObserved = evidence.objectives.any {
            it.kind == FloorObjectiveKind.FRONTIER && it.id !in entries
        }
        evidence.objectives.forEach { observed ->
            require(observed.id.isNotBlank())
            val previous = entries[observed.id]
            entries[observed.id] = if (previous == null) observed else {
                val mergedStatus = mergeObservedStatus(previous, observed)
                val mergedObstructionEvidence = if (mergedStatus == FloorObjectiveStatus.BLOCKED) {
                    observed.obstructionEvidence ?: previous.obstructionEvidence
                } else {
                    null
                }
                observed.copy(
                    cell = observed.cell ?: previous.cell,
                    status = mergedStatus,
                    detail = when {
                        mergedStatus == FloorObjectiveStatus.COMPLETED -> null
                        mergedObstructionEvidence != null -> mergedObstructionEvidence.reason
                        else -> observed.detail ?: previous.detail
                    },
                    required = previous.required || observed.required,
                    obstructionEvidence = mergedObstructionEvidence,
                )
            }
        }

        val unresolvedFrontierObserved = evidence.objectives.any {
            it.kind == FloorObjectiveKind.FRONTIER &&
                (entries[it.id]?.status == FloorObjectiveStatus.DISCOVERED ||
                    entries[it.id]?.status == FloorObjectiveStatus.IN_PROGRESS)
        }
        when {
            unresolvedFrontierObserved || newFrontierObserved -> frontierScanComplete = false
            evidence.frontierScanComplete -> frontierScanComplete = true
            // A false value in a later per-frame snapshot may simply mean that the
            // recognizer omitted/temporarily lost evidence. Do not erase a confirmed
            // exhaustion result unless a new unresolved frontier is actually observed.
        }
    }

    /**
     * Per-frame recognizer snapshots may be incomplete or briefly regress. Do not let
     * weaker observations reopen completed work or erase a recorded blocked/uncertain
     * outcome. An explicit COMPLETED observation may resolve a prior blocked/uncertain
     * objective after new evidence becomes available.
     */
    private fun mergeObservedStatus(
        previous: FloorObjective,
        observed: FloorObjective,
    ): FloorObjectiveStatus = when (previous.status) {
        FloorObjectiveStatus.COMPLETED -> FloorObjectiveStatus.COMPLETED
        FloorObjectiveStatus.BLOCKED, FloorObjectiveStatus.UNCERTAIN ->
            when (observed.status) {
                // IN_PROGRESS is an explicit fresh recheck, not a weaker passive frame.
                FloorObjectiveStatus.IN_PROGRESS, FloorObjectiveStatus.COMPLETED -> observed.status
                else -> previous.status
            }
        FloorObjectiveStatus.IN_PROGRESS ->
            if (observed.status == FloorObjectiveStatus.DISCOVERED) previous.status else observed.status
        FloorObjectiveStatus.DISCOVERED -> observed.status
    }

    /** Explicit evidence that the current map contains no remaining reachable frontier. */
    fun markFrontierScanComplete() {
        frontierScanComplete = true
    }

    /**
     * A blocked FRONTIER resolves only that traversal opportunity. A blocked ROOM,
     * CHEST or STAIRS objective remains unresolved; UNCERTAIN always requires review.
     * FAST_EXIT is an explicitly separate policy, never reported as FULL_CLEAR.
     */
    fun canDescend(stairsConfirmedReachable: Boolean): Boolean =
        stairsConfirmedReachable && (mode == FloorExplorationMode.FAST_EXIT || isFullClearSatisfied)

    private fun FloorObjective.isResolvedForFullClear(): Boolean =
        status == FloorObjectiveStatus.COMPLETED ||
            (kind == FloorObjectiveKind.FRONTIER &&
                status == FloorObjectiveStatus.BLOCKED &&
                obstructionEvidence != null)

    fun resetForNewFloor() {
        entries.clear()
        frontierScanComplete = false
    }

    private fun updateStatus(id: String, status: FloorObjectiveStatus, detail: String? = null) {
        val current = entries[id] ?: error("Unknown floor objective: $id")
        entries[id] = current.copy(
            status = status,
            detail = detail,
            obstructionEvidence = if (status == FloorObjectiveStatus.BLOCKED) current.obstructionEvidence else null,
        )
    }
}
