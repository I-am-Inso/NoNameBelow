package com.nonamebelow.bot.platform

import java.io.ByteArrayOutputStream
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RunEventLogExporterTest {
    @Test
    fun exportsRotatedLogBeforeActiveLog() {
        val directory = Files.createTempDirectory("no-name-below-export").toFile()
        java.io.File(directory, "run-events.previous.jsonl").writeText("{\"event\":\"OLD\"}\n")
        java.io.File(directory, "run-events.jsonl").writeText("{\"event\":\"NEW\"}\n")
        val exporter = RunEventLogExporter(directory)
        val output = ByteArrayOutputStream()

        assertTrue(exporter.hasLogs())
        assertTrue(exporter.exportTo(output))
        assertEquals(
            "{\"event\":\"OLD\"}\n{\"event\":\"NEW\"}\n",
            output.toString(Charsets.UTF_8.name()),
        )
        directory.deleteRecursively()
    }

    @Test
    fun emptyDirectoryHasNothingToExport() {
        val directory = Files.createTempDirectory("no-name-below-empty-export").toFile()
        val exporter = RunEventLogExporter(directory)

        assertFalse(exporter.hasLogs())
        assertFalse(exporter.exportTo(ByteArrayOutputStream()))
        directory.deleteRecursively()
    }
}
