package com.nonamebelow.bot.platform

import java.io.File
import java.io.OutputStream

/** Exports the bounded current and rotated JSONL event journals in chronological order. */
class RunEventLogExporter(private val directory: File) {
    private fun sourceFiles(): List<File> = listOf(
        File(directory, "run-events.previous.jsonl"),
        File(directory, "run-events.jsonl"),
    ).filter { it.isFile && it.length() > 0L }

    fun hasLogs(): Boolean = sourceFiles().isNotEmpty()

    /** Writes previous then active log; the caller owns and closes [output]. */
    fun exportTo(output: OutputStream): Boolean {
        val files = sourceFiles()
        if (files.isEmpty()) return false
        files.forEach { file ->
            val bytes = file.readBytes()
            output.write(bytes)
            if (bytes.lastOrNull() != NEWLINE) output.write(NEWLINE.toInt())
        }
        output.flush()
        return true
    }

    private companion object {
        val NEWLINE = '\n'.code.toByte()
    }
}
