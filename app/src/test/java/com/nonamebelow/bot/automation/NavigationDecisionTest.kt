package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.NormalizedPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationDecisionTest {
    @Test fun floorMapWithoutProposalWaits() {
        assertTrue(GameAutomationPolicy().decide(observation(null)) is BotCommand.Wait)
    }

    @Test fun uncertainNavigationEvidencePauses() {
        val proposal = proposal(mapConfidence = 0.60f, point = NormalizedPoint(0.10f, 0.80f))
        assertTrue(GameAutomationPolicy().decide(observation(proposal)) is BotCommand.Pause)
    }

    @Test fun validRouteProducesTapToConfirmedFrontierCell() {
        val point = NormalizedPoint(0.68f, 0.43f)
        val proposal = proposal(point = point)
        val tap = GameAutomationPolicy().decide(observation(proposal)) as BotCommand.Tap
        assertEquals(GameTarget.MAP_FRONTIER, tap.target)
        assertEquals(point, tap.point)
        assertEquals(proposal.nextStep, tap.expectedPlayerCell)
        assertEquals(proposal.start, tap.sourcePlayerCell)
    }

    @Test fun routeWithoutTapCoordinatePauses() {
        val proposal = proposal(point = null)
        assertTrue(GameAutomationPolicy().decide(observation(proposal)) is BotCommand.Pause)
    }

    @Test fun unreachableTargetPauses() {
        val proposal = proposal(reachable = false, nextStep = null, point = null)
        assertTrue(GameAutomationPolicy().decide(observation(proposal)) is BotCommand.Pause)
    }

    private fun proposal(
        mapConfidence: Float = 0.95f,
        reachable: Boolean = true,
        nextStep: GridPoint? = GridPoint(3, 2),
        point: NormalizedPoint? = NormalizedPoint(0.68f, 0.43f),
    ) = NavigationProposal(
        start = GridPoint(2, 2),
        nextStep = nextStep,
        goal = GridPoint(5, 2),
        reachable = reachable,
        mapConfidence = mapConfidence,
        playerConfidence = 0.95f,
        targetConfidence = 0.95f,
        mapRevision = 3L,
        targetPoint = point,
    )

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
