package com.nonamebelow.bot.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class BotRunStateMachineTest {
    @Test
    fun startsPausedAndResumesOnlyOnExplicitCommand() {
        val machine = BotRunStateMachine()

        assertEquals(BotRunState.STOPPED, machine.state)
        assertEquals(BotRunState.RUNNING, machine.start())
        assertEquals(BotRunState.PAUSED, machine.pause())
        assertEquals(BotRunState.RUNNING, machine.resume())
    }

    @Test
    fun stopIsTerminalUntilExplicitStart() {
        val machine = BotRunStateMachine()
        machine.start()

        assertEquals(BotRunState.STOPPED, machine.stop())
        assertEquals(BotRunState.STOPPED, machine.pause())
        assertEquals(BotRunState.STOPPED, machine.resume())
        assertEquals(BotRunState.RUNNING, machine.start())
    }

    @Test
    fun repeatedCommandsAreIdempotent() {
        val machine = BotRunStateMachine()

        assertEquals(BotRunState.RUNNING, machine.start())
        assertEquals(BotRunState.RUNNING, machine.start())
        assertEquals(BotRunState.PAUSED, machine.pause())
        assertEquals(BotRunState.PAUSED, machine.pause())
        assertEquals(BotRunState.STOPPED, machine.stop())
        assertEquals(BotRunState.STOPPED, machine.stop())
    }
}
