package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.NormalizedPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationDecisionTest {
    @Test fun floorMapWithoutProposalWaits() {
        val command = GameAutomationPolicy().decide(observation(null))
        assertTrue(command is BotCommand.Wait)
    }

    @Test fun uncertainNavigationEvidencePauses() {
        val proposal = NavigationProposal(
            start = GridPoint(2, 2),
            nextStep = GridPoint(3, 2),
            goal = GridPoint(5, 2),
            reachable = true,
            mapConfidence = 0.60f,
            playerConfidence = 0.95f,
            targetConfidence = 0.95f,
            mapRevision = 1L,
            targetPoint = NormalizedPoint(0.10f, 0.80f),
        )
        val command = GameAutomationPolicy().decide(observation(proposal))
        assertTrue(command is BotCommand.Pause)
    }

    @Test fun validRouteProducesOneTapToTheConfirmedFrontierCell() {
        val point = NormalizedPoint(0.10f, 0.80f)
        val proposal = NavigationProposal(
            start = GridPoint(2, 2),
            nextStep = GridPoint(3, 2),
            goal = GridPoint(5, 2),
            reachable = true,
            mapConfidence = 0.95f,
            playerConfidence = 0.95f,
            targetConfidence = 0.95f,
            mapRevision = 3L,
            targetPoint = point,
        )
        val command = GameAutomationPolicy().decide(observation(proposal))
        val tap = command as BotCommand.Tap
        assertEquals(GameTarget.MAP_FRONTIER, tap.target)
        assertEquals(point, tap.point)
        assertEquals(proposal.goal, tap.expectedPlayerCell)
        assertEquals(proposal.start, tap.sourcePlayerCell)
    }

    @Test fun routeWithoutTapCoordinatePauses() {
        val proposal = NavigationProposal(
            start = GridPoint(2, 2),
            nextStep = GridPoint(3, 2),
            goal = GridPoint(5, 2),
            reachable = true,
            mapConfidence = 0.95f,
            playerConfidence = 0.95f,
            targetConfidence = 0.95f,
            mapRevision = 3L,
            targetPoint = null,
        )
        assertTrue(GameAutomationPolicy().decide(observation(proposal)) is BotCommand.Pause)
    }

    @Test fun unreachableTargetPauses() {
        val proposal = NavigationProposal(
            start = GridPoint(2, 2),
            nextStep = null,
            goal = GridPoint(5, 2),
            reachable = false,
            mapConfidence = 0.95f,
            playerConfidence = 0.95f,
            targetConfidence = 0.95f,
            mapRevision = 3L,
        )
        val command = GameAutomationPolicy().decide(observation(proposal))
        assertTrue(command is BotCommand.Pause)
    }

    private fun observation(proposal: NavigationProposal?) = GameObservation(
        state = GameState.FLOOR_MAP,
        stateConfidence = 0.98f,
        targets = emptyList(),
        capturedAtMillis = 1_000L,
        frameWidth = 691,
        frameHeight = 1536,
        navigationProposal = proposal,
    )
}
