package com.nonamebelow.bot.platform

/**
 * Tracks the most recently observed external foreground package and the package explicitly
 * selected by the user's Start action. No Android APIs or accessibility content are required.
 */
class ForegroundAppTracker(private val ownPackageName: String) {
    @Volatile
    var latestExternalPackage: String? = null
        private set

    @Volatile
    var targetPackage: String? = null
        private set

    @Synchronized
    fun onWindowPackageChanged(packageName: String?) {
        val normalized = packageName?.trim()?.takeIf { it.isNotEmpty() } ?: return
        if (normalized == ownPackageName) return
        latestExternalPackage = normalized
    }

    @Synchronized
    fun pinCurrentAsTarget(): Boolean {
        val current = latestExternalPackage ?: return false
        targetPackage = current
        return true
    }

    @Synchronized
    fun isTargetForeground(): Boolean {
        val target = targetPackage ?: return false
        return latestExternalPackage == target
    }

    @Synchronized
    fun clearSession() {
        targetPackage = null
    }

    @Synchronized
    fun resetObservation() {
        targetPackage = null
        latestExternalPackage = null
    }
}
