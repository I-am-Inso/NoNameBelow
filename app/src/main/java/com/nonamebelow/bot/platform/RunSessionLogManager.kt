package com.nonamebelow.bot.platform

class RunSessionLogManager(private val loggerFactory: () -> RunEventLogger) {
    @Volatile private var activeLogger: RunEventLogger? = null

    @Synchronized
    fun startNewRun(): RunEventLogger {
        check(activeLogger == null) { "A run log is already active" }
        return loggerFactory().also { activeLogger = it }
    }

    fun currentLogger(): RunEventLogger? = activeLogger

    @Synchronized
    fun finishCurrentRun(): RunEventLogger? {
        val finished = activeLogger
        activeLogger = null
        return finished
    }
}
