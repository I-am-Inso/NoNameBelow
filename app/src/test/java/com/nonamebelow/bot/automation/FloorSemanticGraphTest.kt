package com.nonamebelow.bot.automation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FloorSemanticGraphTest {
    private fun observation(
        frame: Long,
        state: SemanticEvidenceState = SemanticEvidenceState.CONFIRMED,
        key: String = "room:north",
        kind: SemanticNodeKind = SemanticNodeKind.ROOM,
        floor: Long = 1L,
    ) = SemanticCandidateObservation(
        floorSessionId = floor,
        kind = kind,
        associationKey = key,
        cell = GridPoint(4, 5),
        evidence = SemanticEvidence(frame, state, 0.95f, frame * 100L, "local-structure-v1"),
    )

    @Test
    fun onlyTwoIndependentConfirmedFramesCreateStableNodeAndWeakEvidenceCannotRemoveIt() {
        val graph = FloorSemanticGraph(1L)
        assertNull(graph.observe(observation(10L, SemanticEvidenceState.CANDIDATE)))
        assertNull(graph.observe(observation(11L, SemanticEvidenceState.AMBIGUOUS)))
        assertNull(graph.observe(observation(12L)))
        assertNull(graph.observe(observation(12L)), "duplicate frame is not independent evidence")
        val node = assertNotNull(graph.observe(observation(13L)))
        assertEquals(FloorObjectiveStatus.DISCOVERED, node.status)
        assertEquals(2, node.evidence.size)
        assertEquals(node.id, graph.observe(observation(14L, SemanticEvidenceState.CANDIDATE)) ?: node.let { null } ?: node)
        assertEquals(1, graph.snapshot().nodes.size)
    }

    @Test
    fun edgesRequireConfirmedEndpointsAndFloorTransitionClearsFloorLocalState() {
        val graph = FloorSemanticGraph(1L)
        assertNull(graph.observe(observation(1L, key = "room:a")))
        val a = assertNotNull(graph.observe(observation(2L, key = "room:a")))
        assertNull(graph.observe(observation(3L, key = "door:b", kind = SemanticNodeKind.DOOR)))
        val b = assertNotNull(graph.observe(observation(4L, key = "door:b", kind = SemanticNodeKind.DOOR)))
        assertFalse(graph.connect(SemanticEdge(a.id, "missing", SemanticRelationKind.CONNECTS_TO)))
        assertTrue(graph.connect(SemanticEdge(a.id, b.id, SemanticRelationKind.CONNECTS_TO)))
        assertEquals(1, graph.snapshot().edges.size)
        assertNull(graph.observe(observation(5L, key = "old-floor", floor = 0L)))
        graph.resetForNewFloor(2L)
        assertTrue(graph.snapshot().nodes.isEmpty())
        assertTrue(graph.snapshot().edges.isEmpty())
        assertNull(graph.observe(observation(6L, floor = 1L)))
    }
}
