package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.NormalizedPoint

enum class SemanticNodeKind { ROOM, PASSAGE, DOOR, CHEST, STAIRS, POINT_OF_INTEREST }
enum class SemanticRelationKind { CONNECTS_TO, LOCATED_IN, APPROACHES, LEADS_TO }
enum class SemanticEvidenceState { CANDIDATE, CONFIRMED, ABSENT, AMBIGUOUS }

data class SemanticEvidence(
    val sourceFrameId: Long,
    val state: SemanticEvidenceState,
    val quality: Float,
    val observedAtMillis: Long,
    val detectorId: String,
) {
    init {
        require(sourceFrameId >= 0L)
        require(quality.isFinite() && quality in 0f..1f)
        require(observedAtMillis >= 0L)
        require(detectorId.isNotBlank())
    }
}

data class SemanticCandidateObservation(
    val floorSessionId: Long,
    val kind: SemanticNodeKind,
    val associationKey: String,
    val cell: GridPoint?,
    val evidence: SemanticEvidence,
    /** Current-frame normalized object center; never reused as a stale click coordinate. */
    val targetPoint: NormalizedPoint? = null,
) {
    init {
        require(floorSessionId >= 0L)
        require(associationKey.isNotBlank())
    }
}

data class SemanticNode(
    val id: String,
    val kind: SemanticNodeKind,
    val floorSessionId: Long,
    val associationKey: String,
    val cell: GridPoint?,
    val status: FloorObjectiveStatus,
    val evidence: List<SemanticEvidence>,
    val targetPoint: NormalizedPoint? = null,
)

data class SemanticEdge(
    val fromId: String,
    val toId: String,
    val kind: SemanticRelationKind,
)

data class FloorSemanticGraphSnapshot(
    val floorSessionId: Long,
    val nodes: List<SemanticNode>,
    val edges: List<SemanticEdge>,
)

/**
 * Floor-local semantic memory. A node becomes actionable only after matching confirmed
 * evidence from two distinct captured frames. Weaker observations never revoke it.
 */
class FloorSemanticGraph(initialFloorSessionId: Long) {
    private data class Association(val kind: SemanticNodeKind, val key: String, val detectorId: String)
    private val pending = linkedMapOf<Association, LinkedHashMap<Long, SemanticEvidence>>()
    private val nodes = linkedMapOf<String, SemanticNode>()
    private val edges = linkedSetOf<SemanticEdge>()

    var floorSessionId: Long = initialFloorSessionId
        private set

    init { require(initialFloorSessionId >= 0L) }

    @Synchronized
    fun observe(observation: SemanticCandidateObservation): SemanticNode? {
        if (observation.floorSessionId != floorSessionId) return null
        val evidence = observation.evidence
        if (evidence.state != SemanticEvidenceState.CONFIRMED) return null

        val id = nodeId(observation.kind, observation.associationKey)
        val existing = nodes[id]
        if (existing != null) {
            if (existing.evidence.none { it.sourceFrameId == evidence.sourceFrameId }) {
                val updated = existing.copy(
                    cell = observation.cell ?: existing.cell,
                    evidence = existing.evidence + evidence,
                    targetPoint = observation.targetPoint ?: existing.targetPoint,
                )
                nodes[id] = updated
                return updated
            }
            return existing
        }

        val association = Association(observation.kind, observation.associationKey, evidence.detectorId)
        val frames = pending.getOrPut(association) { linkedMapOf() }
        if (evidence.sourceFrameId !in frames) frames[evidence.sourceFrameId] = evidence
        if (frames.size < REQUIRED_INDEPENDENT_FRAMES) return null

        val confirmedEvidence = frames.values.toList()
        val node = SemanticNode(
            id = id,
            kind = observation.kind,
            floorSessionId = floorSessionId,
            associationKey = observation.associationKey,
            cell = observation.cell,
            status = FloorObjectiveStatus.DISCOVERED,
            evidence = confirmedEvidence,
            targetPoint = observation.targetPoint,
        )
        nodes[id] = node
        pending.remove(association)
        return node
    }

    @Synchronized
    fun connect(edge: SemanticEdge): Boolean {
        if (edge.fromId == edge.toId || edge.fromId !in nodes || edge.toId !in nodes) return false
        edges += edge
        return true
    }

    @Synchronized
    fun snapshot(): FloorSemanticGraphSnapshot =
        FloorSemanticGraphSnapshot(floorSessionId, nodes.values.toList(), edges.toList())

    @Synchronized
    fun resetForNewFloor(newFloorSessionId: Long) {
        require(newFloorSessionId >= 0L)
        if (newFloorSessionId == floorSessionId) return
        floorSessionId = newFloorSessionId
        pending.clear()
        nodes.clear()
        edges.clear()
    }

    private fun nodeId(kind: SemanticNodeKind, associationKey: String): String =
        "$floorSessionId:${kind.name.lowercase()}:$associationKey"

    private companion object { const val REQUIRED_INDEPENDENT_FRAMES = 2 }
}
