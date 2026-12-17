package com.nonamebelow.bot.platform

import com.nonamebelow.bot.automation.AutomationEvent
import java.io.File
import java.io.OutputStream

/** Bounded JSONL event journal. Call from Dispatchers.IO; never stores screen frames. */
class RunEventLogger(private val directory: File, private val maximumBytes: Long = 512L * 1024L) {
    init { require(maximumBytes > 0L) }

    @Synchronized
    fun record(event: AutomationEvent) {
        if (!directory.exists() && !directory.mkdirs()) return
        val active = File(directory, "run-events.jsonl")
        val backup = File(directory, "run-events.previous.jsonl")
        val line = "{\"wallTimeMs\":${System.currentTimeMillis()},\"elapsedTimeMs\":${event.atMillis}," +
            "\"event\":\"${escape(event.name)}\",\"detail\":\"${escape(event.detail)}\"}\n"
        if (active.exists() && active.length() + line.toByteArray(Charsets.UTF_8).size > maximumBytes) {
            if (backup.exists()) backup.delete()
            active.renameTo(backup)
        }
        active.appendText(line, Charsets.UTF_8)
    }

    /** Snapshot both journal segments while excluding an in-flight append. */
    @Synchronized
    fun exportTo(output: OutputStream): Boolean = RunEventLogExporter(directory).exportTo(output)

    private fun escape(value: String): String = buildString(value.length) {
        value.forEach { c ->
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (c.code < 0x20) append(' ') else append(c)
            }
        }
    }
}
