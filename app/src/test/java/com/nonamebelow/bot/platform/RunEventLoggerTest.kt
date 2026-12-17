package com.nonamebelow.bot.platform

import com.nonamebelow.bot.automation.AutomationEvent
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RunEventLoggerTest {
    @Test
    fun createsAnIndependentFileForEveryRunAndWritesRunIdIntoEachEvent() {
        val directory = Files.createTempDirectory("no-name-below-run-logs").toFile()
        val first = RunEventLogger(directory, runId = "run-one")
        val second = RunEventLogger(directory, runId = "run-two")

        first.record(AutomationEvent("BOT_STARTED", "start", 100L))
        second.record(AutomationEvent("BOT_STARTED", "start", 200L))

        val firstFile = File(directory, "run-one.jsonl")
        val secondFile = File(directory, "run-two.jsonl")
        assertTrue(firstFile.isFile)
        assertTrue(secondFile.isFile)
        assertFalse(firstFile.readText().contains("run-two"))
        assertFalse(secondFile.readText().contains("run-one"))
        assertTrue(firstFile.readText().contains("\"runId\":\"run-one\""))
        assertTrue(secondFile.readText().contains("\"runId\":\"run-two\""))
        directory.deleteRecursively()
    }

    @Test
    fun rotatesWithinEachRunAndExportsItsSegmentsChronologically() {
        val directory = Files.createTempDirectory("no-name-below-log-rotation").toFile()
        val logger = RunEventLogger(directory, runId = "run-rotation", maximumBytes = 180L)
        logger.record(AutomationEvent("FIRST", "quote=\" newline=\n", 123L))
        val secondDetail = "quote=" + '"' + " " + "x".repeat(220)
        logger.record(AutomationEvent("SECOND", secondDetail, 124L))
        logger.record(AutomationEvent("THIRD", "tail", 125L))

        val active = File(directory, "run-rotation.jsonl")
        val backup = File(directory, "run-rotation.previous.jsonl")
        assertTrue(active.isFile)
        assertTrue(backup.isFile)
        val output = ByteArrayOutputStream()
        assertTrue(logger.exportTo(output))
        val exported = output.toString(Charsets.UTF_8.name())
        assertTrue(exported.indexOf("\"event\":\"SECOND\"") < exported.indexOf("\"event\":\"THIRD\""))
        assertTrue(exported.contains("\\\""))
        directory.deleteRecursively()
    }

    @Test
    fun redactsSecretsPersonalIdentifiersAndAbsolutePathsFromPublicLogDetails() {
        val directory = Files.createTempDirectory("no-name-below-log-redaction").toFile()
        val logger = RunEventLogger(directory, runId = "run-redaction")
        logger.record(
            AutomationEvent(
                "DIAGNOSTIC",
                "token=github_pat_abcdefghijklmnopqrstuvwxyz0123456789 email=user@example.com " +
                    "serial=ABCDEF1234567890 path=C:\\Users\\Player\\private.txt",
                321L,
            ),
        )

        val line = File(directory, "run-redaction.jsonl").readText()
        assertFalse(line.contains("github_pat_"))
        assertFalse(line.contains("user@example.com"))
        assertFalse(line.contains("ABCDEF1234567890"))
        assertFalse(line.contains("C:\\Users"))
        assertTrue(line.contains("[REDACTED]"))
        directory.deleteRecursively()
    }

    @Test
    fun rejectsRunIdsThatCouldEscapeTheLogDirectory() {
        val directory = Files.createTempDirectory("no-name-below-log-path").toFile()
        val failure = runCatching { RunEventLogger(directory, runId = "../outside") }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertEquals(emptyList<File>(), directory.listFiles()?.toList() ?: emptyList<File>())
        directory.deleteRecursively()
    }
}
