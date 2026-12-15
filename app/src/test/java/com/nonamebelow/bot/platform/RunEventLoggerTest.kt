package com.nonamebelow.bot.platform

import com.nonamebelow.bot.automation.AutomationEvent
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import org.junit.Assert.assertTrue
import org.junit.Test

class RunEventLoggerTest {
    @Test
    fun writesEscapedJsonLinesAndRotatesWithinConfiguredBound() {
        val directory = Files.createTempDirectory("no-name-below-log").toFile()
        val logger = RunEventLogger(directory, maximumBytes = 180L)
        logger.record(AutomationEvent("TEST", "quote=\" newline=\n", 123L))
        logger.record(AutomationEvent("SECOND", "x".repeat(220), 124L))
        val active = java.io.File(directory, "run-events.jsonl")
        val backup = java.io.File(directory, "run-events.previous.jsonl")
        assertTrue(active.exists())
        assertTrue(backup.exists())
        assertTrue(backup.readText().contains("\\\""))
        directory.deleteRecursively()
    }
    @Test
    fun exportsTheJournalSnapshotThroughTheLogger() {
        val directory = Files.createTempDirectory("no-name-below-log-export").toFile()
        val logger = RunEventLogger(directory)
        logger.record(AutomationEvent("OBSERVATION", "state=FLOOR_MAP", 456L))
        val output = ByteArrayOutputStream()

        assertTrue(logger.exportTo(output))
        val exported = output.toString(Charsets.UTF_8.name())
        assertTrue(exported.contains("\\"event\\":\\"OBSERVATION\\""))
        assertTrue(exported.contains("\\"detail\\":\\"state=FLOOR_MAP\\""))
        directory.deleteRecursively()
    }

}
