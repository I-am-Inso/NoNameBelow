package com.nonamebelow.bot.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Process-local bridge from AccessibilityService window events to the bot runtime. */
object ForegroundAppRuntime {
    private val tracker = ForegroundAppTracker(ownPackageName = "com.nonamebelow.bot")
    private val mutableLatestPackage = MutableStateFlow<String?>(null)
    private val mutableTargetPackage = MutableStateFlow<String?>(null)
    private val mutableTargetForeground = MutableStateFlow(false)

    val latestExternalPackage: StateFlow<String?> = mutableLatestPackage.asStateFlow()
    val targetPackage: StateFlow<String?> = mutableTargetPackage.asStateFlow()
    val isTargetForeground: StateFlow<Boolean> = mutableTargetForeground.asStateFlow()

    @Synchronized
    fun onWindowPackageChanged(packageName: String?) {
        tracker.onWindowPackageChanged(packageName)
        publishTrackerState()
    }

    @Synchronized
    fun pinCurrentAsTarget(): Boolean {
        val pinned = tracker.pinCurrentAsTarget()
        publishTrackerState()
        return pinned
    }

    @Synchronized
    fun clearSession() {
        tracker.clearSession()
        publishTrackerState()
    }

    @Synchronized
    fun resetObservation() {
        tracker.resetObservation()
        publishTrackerState()
    }

    private fun publishTrackerState() {
        mutableLatestPackage.value = tracker.latestExternalPackage
        mutableTargetPackage.value = tracker.targetPackage
        mutableTargetForeground.value = tracker.isTargetForeground()
    }
}
