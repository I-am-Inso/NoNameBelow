package com.nonamebelow.bot.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BotNotificationPolicyTest {
    @Test
    fun runningSessionOffersPauseAndStopButNotResume() {
        val result = BotNotificationPolicy.derive(
            state = BotRunState.RUNNING,
            captureActive = true,
            accessibilityEnabled = true,
            targetForeground = true,
        )

        assertTrue(result.showPauseAction)
        assertFalse(result.showResumeAction)
        assertEquals("Бот работает · экран захватывается", result.statusText)
    }

    @Test
    fun pausedSessionOffersResumeOnlyWhenCaptureInputAndGameFocusAreReady() {
        val ready = BotNotificationPolicy.derive(
            state = BotRunState.PAUSED,
            captureActive = true,
            accessibilityEnabled = true,
            targetForeground = true,
        )
        val focusLost = BotNotificationPolicy.derive(
            state = BotRunState.PAUSED,
            captureActive = true,
            accessibilityEnabled = true,
            targetForeground = false,
        )
        val inputUnavailable = BotNotificationPolicy.derive(
            state = BotRunState.PAUSED,
            captureActive = true,
            accessibilityEnabled = false,
            targetForeground = true,
        )

        assertTrue(ready.showResumeAction)
        assertFalse(focusLost.showResumeAction)
        assertFalse(inputUnavailable.showResumeAction)
        assertTrue(focusLost.statusText.contains("вернись в игру"))
    }

    @Test
    fun stoppedBotDoesNotOfferPauseOrResume() {
        val result = BotNotificationPolicy.derive(
            state = BotRunState.STOPPED,
            captureActive = true,
            accessibilityEnabled = true,
            targetForeground = true,
        )

        assertFalse(result.showPauseAction)
        assertFalse(result.showResumeAction)
        assertEquals("Захват экрана активен · бот не запущен", result.statusText)
    }
}
