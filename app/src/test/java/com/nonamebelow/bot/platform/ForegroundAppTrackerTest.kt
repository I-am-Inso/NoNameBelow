package com.nonamebelow.bot.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundAppTrackerTest {
    private fun tracker() = ForegroundAppTracker(ownPackageName = "com.nonamebelow.bot")

    @Test
    fun refusesToPinWhenNoExternalWindowHasBeenObserved() {
        val tracker = tracker()

        assertFalse(tracker.pinCurrentAsTarget())
        assertFalse(tracker.isTargetForeground())
        assertEquals(null, tracker.targetPackage)
    }

    @Test
    fun pinsCurrentExternalPackageAndTracksLeavingAndReturning() {
        val tracker = tracker()
        tracker.onWindowPackageChanged("com.example.game")

        assertTrue(tracker.pinCurrentAsTarget())
        assertEquals("com.example.game", tracker.targetPackage)
        assertTrue(tracker.isTargetForeground())

        tracker.onWindowPackageChanged("com.android.systemui")
        assertFalse(tracker.isTargetForeground())

        tracker.onWindowPackageChanged("com.example.game")
        assertTrue(tracker.isTargetForeground())
    }

    @Test
    fun ignoresOwnPackageAndUnknownPackageEvents() {
        val tracker = tracker()
        tracker.onWindowPackageChanged("com.example.game")
        assertTrue(tracker.pinCurrentAsTarget())

        tracker.onWindowPackageChanged("com.nonamebelow.bot")
        tracker.onWindowPackageChanged(null)
        tracker.onWindowPackageChanged("")
        tracker.onWindowPackageChanged("   ")

        assertEquals("com.example.game", tracker.latestExternalPackage)
        assertTrue(tracker.isTargetForeground())
    }

    @Test
    fun clearSessionRequiresFreshPinForNextRun() {
        val tracker = tracker()
        tracker.onWindowPackageChanged("com.example.game")
        assertTrue(tracker.pinCurrentAsTarget())

        tracker.clearSession()

        assertEquals(null, tracker.targetPackage)
        assertFalse(tracker.isTargetForeground())
        tracker.onWindowPackageChanged("com.example.other")
        assertTrue(tracker.pinCurrentAsTarget())
        assertEquals("com.example.other", tracker.targetPackage)
    }

    @Test
    fun pinningAgainReplacesTargetOnlyWhenExplicitlyRequested() {
        val tracker = tracker()
        tracker.onWindowPackageChanged("com.example.game")
        assertTrue(tracker.pinCurrentAsTarget())
        tracker.onWindowPackageChanged("com.example.other")

        assertFalse(tracker.isTargetForeground())
        assertEquals("com.example.game", tracker.targetPackage)
        assertTrue(tracker.pinCurrentAsTarget())
        assertEquals("com.example.other", tracker.targetPackage)
        assertTrue(tracker.isTargetForeground())
    }
}
