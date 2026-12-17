package com.nonamebelow.bot.validation

import androidx.lifecycle.ViewModel
import com.nonamebelow.bot.platform.CaptureLifecycleState
import com.nonamebelow.bot.platform.InputResult
import com.nonamebelow.bot.platform.ScreenFrame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Android lifecycle holder around the separately tested validation state reducer. */
class PlatformValidationViewModel : ViewModel() {
    private val reducer = ValidationStateReducer()
    private val mutableState = MutableStateFlow(reducer.value)
    val state: StateFlow<ValidationUiState> = mutableState.asStateFlow()

    fun onCaptureState(state: CaptureLifecycleState) = update { reducer.onCaptureState(state) }
    fun onFrame(frame: ScreenFrame) = update { reducer.onFrame(frame) }
    fun setInputReady(ready: Boolean) = update { reducer.setInputReady(ready) }
    fun onInputResult(result: InputResult) = update { reducer.onInputResult(result) }
    fun emergencyStop() = update { reducer.emergencyStop() }
    fun resumeAfterExplicitUserStart() = update { reducer.resumeAfterExplicitUserStart() }

    private inline fun update(change: () -> Unit) {
        change()
        mutableState.value = reducer.value
    }
}
