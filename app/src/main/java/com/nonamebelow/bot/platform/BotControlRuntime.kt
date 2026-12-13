package com.nonamebelow.bot.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Process-wide state bridge for the main screen and the floating overlay service. */
object BotControlRuntime {
    private val machine = BotRunStateMachine()
    private val mutableState = MutableStateFlow(machine.state)
    private val mutableDiagnostic = MutableStateFlow("Ожидание захвата экрана")
    val state: StateFlow<BotRunState> = mutableState.asStateFlow()
    val diagnostic: StateFlow<String> = mutableDiagnostic.asStateFlow()

    fun start() { mutableState.value = machine.start() }
    fun pause() { mutableState.value = machine.pause() }
    fun resume() { mutableState.value = machine.resume() }
    fun stop() { mutableState.value = machine.stop() }
    fun publishDiagnostic(value: String) { mutableDiagnostic.value = value }
}
