package com.nonamebelow.bot.platform

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** In-process event bridge between the foreground service and the app UI. */
object CaptureServiceRuntime {
    private val mutableState = MutableStateFlow(CaptureLifecycleState.STOPPED)
    private val mutableFailureReason = MutableStateFlow<String?>(null)
    private val mutableFrames = MutableSharedFlow<ScreenFrame>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    val state: StateFlow<CaptureLifecycleState> = mutableState.asStateFlow()
    val failureReason: StateFlow<String?> = mutableFailureReason.asStateFlow()
    val frames: SharedFlow<ScreenFrame> = mutableFrames.asSharedFlow()

    internal fun updateState(value: CaptureLifecycleState) {
        mutableState.value = value
        if (value == CaptureLifecycleState.STARTING || value == CaptureLifecycleState.CAPTURING ||
            value == CaptureLifecycleState.STOPPED
        ) mutableFailureReason.value = null
    }

    internal fun updateFailureReason(reason: String?) {
        mutableFailureReason.value = reason
    }

    internal fun publish(frame: ScreenFrame) {
        mutableFrames.tryEmit(frame)
    }
}
