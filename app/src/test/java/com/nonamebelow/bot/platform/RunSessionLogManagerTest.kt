package com.nonamebelow.bot.platform

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RunSessionLogManagerTest {
    @Test
    fun pauseResumeKeepsTheCurrentLoggerButStopThenStartCreatesANewRun() {
        val directory = Files.createTempDirectory("run-session-manager").toFile()
        val manager = RunSessionLogManager { RunEventLogger(directory) }

        val first = manager.startNewRun()
        val duringPause = manager.currentLogger()
        assertSame(first, duringPause)

        val finalized = manager.finishCurrentRun()
        assertSame(first, finalized)
        assertNull(manager.currentLogger())

        val second = manager.startNewRun()
        assertNotEquals(first.runId, second.runId)
        assertTrue(File(directory, "${first.runId}.jsonl").canonicalPath != File(directory, "${second.runId}.jsonl").canonicalPath)
        directory.deleteRecursively()
    }
}
