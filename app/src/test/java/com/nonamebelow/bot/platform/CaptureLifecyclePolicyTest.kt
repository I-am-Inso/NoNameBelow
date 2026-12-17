package com.nonamebelow.bot.platform

object CaptureLifecyclePolicyTest {
    @JvmStatic
    fun main(args: Array<String>) {
        val policy = CaptureLifecyclePolicy()
        check(policy.state == CaptureLifecycleState.STOPPED)

        check(policy.requestStart(permissionGranted = false) == CaptureStartResult.PermissionRequired)
        check(policy.state == CaptureLifecycleState.AWAITING_PERMISSION)

        check(policy.requestStart(permissionGranted = true) == null)
        check(policy.state == CaptureLifecycleState.STARTING)
        check(policy.requestStart(permissionGranted = true) is CaptureStartResult.Failed)

        policy.onCaptureStarted()
        check(policy.state == CaptureLifecycleState.CAPTURING)
        policy.requestStop()
        check(policy.state == CaptureLifecycleState.STOPPING)
        policy.onCaptureStopped()
        check(policy.state == CaptureLifecycleState.STOPPED)

        policy.requestStart(permissionGranted = true)
        policy.onUnexpectedProjectionStop()
        check(policy.state == CaptureLifecycleState.FAILED)
        check(policy.failureReason == "MediaProjection session was stopped by Android or the user")

        println("CaptureLifecyclePolicyTest: 12 checks passed")
    }
}
