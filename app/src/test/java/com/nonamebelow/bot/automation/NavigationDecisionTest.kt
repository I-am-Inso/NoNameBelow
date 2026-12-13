package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.NormalizedPoint
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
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
        )
        val command = GameAutomationPolicy().decide(observation(proposal))
        assertTrue(command is BotCommand.Pause)
    }

    @Test fun validRouteIsDiagnosticOnlyAndNeverProducesTap() {
        val proposal = NavigationProposal(
            start = GridPoint(2, 2),
            nextStep = GridPoint(3, 2),
            goal = GridPoint(5, 2),
            reachable = true,
            mapConfidence = 0.95f,
            playerConfidence = 0.95f,
            targetConfidence = 0.95f,
            mapRevision = 3L,
        )
        val command = GameAutomationPolicy().decide(observation(proposal))
        assertTrue(command is BotCommand.Wait)
        assertFalse(command is BotCommand.Tap)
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
