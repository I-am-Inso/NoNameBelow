package com.nonamebelow.bot.validation

import com.nonamebelow.bot.platform.CaptureLifecycleState
import com.nonamebelow.bot.platform.InputResult
import com.nonamebelow.bot.platform.ScreenFrame

data class ValidationUiState(
    val captureState: CaptureLifecycleState = CaptureLifecycleState.STOPPED,
    val frameWidth: Int? = null,
    val frameHeight: Int? = null,
    val lastFrameAtMillis: Long? = null,
    val inputReady: Boolean = false,
    val lastInputMessage: String = "Касание ещё не выполнялось",
    val emergencyStopped: Boolean = false,
)

/** Pure state reducer so safety-state transitions can be tested without Android. */
class ValidationStateReducer {
    var value: ValidationUiState = ValidationUiState()
        private set

    fun onCaptureState(state: CaptureLifecycleState) {
        value = value.copy(
            captureState = state,
            frameWidth = if (state == CaptureLifecycleState.STOPPED) null else value.frameWidth,
            frameHeight = if (state == CaptureLifecycleState.STOPPED) null else value.frameHeight,
            lastFrameAtMillis = if (state == CaptureLifecycleState.STOPPED) null else value.lastFrameAtMillis,
        )
    }

    fun onFrame(frame: ScreenFrame) {
        value = value.copy(
            frameWidth = frame.width,
            frameHeight = frame.height,
            lastFrameAtMillis = frame.capturedAtMillis,
        )
    }

    fun setInputReady(ready: Boolean) {
        value = value.copy(inputReady = ready && !value.emergencyStopped)
    }

    fun onInputResult(result: InputResult) {
        value = value.copy(
            lastInputMessage = when (result) {
                InputResult.Dispatched -> "Касание отправлено"
                InputResult.NotEnabled -> "Служба специальных возможностей не включена"
                is InputResult.Failed -> "Ошибка касания: ${result.reason}"
            },
        )
    }

    fun emergencyStop() {
        value = value.copy(
            inputReady = false,
            emergencyStopped = true,
            lastInputMessage = "Аварийная остановка активна",
        )
    }

    fun resumeAfterExplicitUserStart() {
        value = value.copy(emergencyStopped = false)
    }
}
