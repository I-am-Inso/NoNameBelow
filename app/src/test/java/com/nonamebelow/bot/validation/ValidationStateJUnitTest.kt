package com.nonamebelow.bot.validation

import com.nonamebelow.bot.platform.CaptureLifecycleState
import com.nonamebelow.bot.platform.InputResult
import com.nonamebelow.bot.platform.ScreenFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidationStateJUnitTest {
    @Test
    fun emergencyStopBlocksInputReadinessUntilExplicitRestart() {
        val reducer = ValidationStateReducer()
        reducer.onCaptureState(CaptureLifecycleState.CAPTURING)
        reducer.onFrame(ScreenFrame(2, 1, 100L, ByteArray(8)))
        reducer.setInputReady(true)
        reducer.onInputResult(InputResult.Dispatched)
        assertEquals("Касание отправлено", reducer.value.lastInputMessage)
        assertEquals(2, reducer.value.frameWidth)
        reducer.emergencyStop()
        assertTrue(reducer.value.emergencyStopped)
        assertFalse(reducer.value.inputReady)
        reducer.setInputReady(true)
        assertFalse(reducer.value.inputReady)
        reducer.resumeAfterExplicitUserStart()
        reducer.setInputReady(true)
        assertTrue(reducer.value.inputReady)
    }
}
