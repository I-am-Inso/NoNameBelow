package com.nonamebelow.bot

/** Executable smoke test; kept dependency-free so it can also run with kotlinc. */
object ProjectBaselineTest {
    @JvmStatic
    fun main(args: Array<String>) {
        check(AppConfiguration.applicationId == "com.nonamebelow.bot") {
            "The application ID must remain stable for upgrades and app data."
        }
        check(AppConfiguration.minimumSdk >= 26) {
            "The initial platform adapter must target a supported Android baseline."
        }
        check(AppConfiguration.featureFlags.values.none { it }) {
            "All game automation features must remain disabled in the platform spike."
        }
        println("ProjectBaselineTest: 3 checks passed")
    }
}
