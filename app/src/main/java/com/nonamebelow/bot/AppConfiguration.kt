package com.nonamebelow.bot

/** Stable application policy; game automation stays disabled during platform validation. */
object AppConfiguration {
    const val applicationId: String = "com.nonamebelow.bot"
    const val minimumSdk: Int = 26
    const val targetSdk: Int = 35

    val featureFlags: Map<String, Boolean> = mapOf(
        "gameRecognition" to false,
        "navigation" to false,
        "combatObservation" to false,
        "chestHandling" to false,
        "autonomousActions" to false,
        "inventoryAutomation" to false,
    )
}
