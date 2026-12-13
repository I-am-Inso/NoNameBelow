package com.nonamebelow.bot.platform

sealed interface CaptureStartResult {
    data object Started : CaptureStartResult
    data object PermissionRequired : CaptureStartResult
    data class Failed(val reason: String) : CaptureStartResult
}

enum class CaptureLifecycleState {
    STOPPED,
    AWAITING_PERMISSION,
    STARTING,
    CAPTURING,
    STOPPING,
    FAILED,
}

/** Pure lifecycle guard shared by the Android adapter and JVM tests. */
class CaptureLifecyclePolicy {
    var state: CaptureLifecycleState = CaptureLifecycleState.STOPPED
        private set

    var failureReason: String? = null
        private set

    /** Returns null when the caller may begin the platform start sequence. */
    fun requestStart(permissionGranted: Boolean): CaptureStartResult? {
        if (state == CaptureLifecycleState.STARTING ||
            state == CaptureLifecycleState.CAPTURING ||
            state == CaptureLifecycleState.STOPPING
        ) {
            return CaptureStartResult.Failed("Capture is already active or stopping")
        }

        failureReason = null
        if (!permissionGranted) {
            state = CaptureLifecycleState.AWAITING_PERMISSION
            return CaptureStartResult.PermissionRequired
        }

        state = CaptureLifecycleState.STARTING
        return null
    }

    fun onCaptureStarted() {
        check(state == CaptureLifecycleState.STARTING) {
            "Capture can only become active from STARTING"
        }
        state = CaptureLifecycleState.CAPTURING
    }

    fun requestStop() {
        if (state != CaptureLifecycleState.STOPPED) {
            state = CaptureLifecycleState.STOPPING
        }
    }

    fun onCaptureStopped() {
        state = CaptureLifecycleState.STOPPED
        failureReason = null
    }

    fun onPermissionRevoked() {
        state = CaptureLifecycleState.FAILED
        failureReason = "Screen-capture permission was revoked"
    }

    fun onFailure(reason: String) {
        state = CaptureLifecycleState.FAILED
        failureReason = reason.ifBlank { "Unknown capture failure" }
    }
}
