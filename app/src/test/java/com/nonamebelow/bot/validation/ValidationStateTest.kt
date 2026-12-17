package com.nonamebelow.bot.validation

import com.nonamebelow.bot.platform.CaptureLifecycleState
import com.nonamebelow.bot.platform.InputResult
import com.nonamebelow.bot.platform.ScreenFrame

object ValidationStateTest {
    @JvmStatic
    fun main(args: Array<String>) {
        val state = ValidationStateReducer()
        check(state.value.captureState == CaptureLifecycleState.STOPPED)
        check(state.value.frameWidth == null)

        state.onCaptureState(CaptureLifecycleState.CAPTURING)
        state.onFrame(ScreenFrame(1080, 2400, 1234L, ByteArray(1080 * 2400 * 4)))
        state.setInputReady(true)
        check(state.value.captureState == CaptureLifecycleState.CAPTURING)
        check(state.value.frameWidth == 1080 && state.value.frameHeight == 2400)
        check(state.value.lastFrameAtMillis == 1234L)
        check(state.value.inputReady)

        state.onInputResult(InputResult.Dispatched)
        check(state.value.lastInputMessage == "Касание отправлено")
        state.emergencyStop()
        check(state.value.emergencyStopped)
        check(!state.value.inputReady)
        state.setInputReady(true)
        check(!state.value.inputReady)
        state.resumeAfterExplicitUserStart()
        check(!state.value.emergencyStopped)
        println("ValidationStateTest: 11 checks passed")
    }
}
