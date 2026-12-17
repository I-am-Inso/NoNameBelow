package com.nonamebelow.bot.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureLifecyclePolicyJUnitTest {
    @Test
    fun permissionAndStartLifecycleIsGuarded() {
        val policy = CaptureLifecyclePolicy()
        assertEquals(CaptureStartResult.PermissionRequired, policy.requestStart(false))
        assertEquals(CaptureLifecycleState.AWAITING_PERMISSION, policy.state)
        assertNull(policy.requestStart(true))
        assertEquals(CaptureLifecycleState.STARTING, policy.state)
        assertTrue(policy.requestStart(true) is CaptureStartResult.Failed)
        policy.onCaptureStarted()
        assertEquals(CaptureLifecycleState.CAPTURING, policy.state)
    }

    @Test
    fun stopAndPermissionRevocationHaveExplicitStates() {
        val policy = CaptureLifecyclePolicy()
        policy.requestStart(true)
        policy.onCaptureStarted()
        policy.requestStop()
        assertEquals(CaptureLifecycleState.STOPPING, policy.state)
        policy.onCaptureStopped()
        assertEquals(CaptureLifecycleState.STOPPED, policy.state)
        policy.requestStart(true)
        policy.onUnexpectedProjectionStop()
        assertEquals(CaptureLifecycleState.FAILED, policy.state)
        assertEquals("MediaProjection session was stopped by Android or the user", policy.failureReason)
    }
}
