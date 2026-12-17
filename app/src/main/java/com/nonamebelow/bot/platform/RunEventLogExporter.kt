package com.nonamebelow.bot.platform

import java.io.File
import java.io.OutputStream

class RunEventLogExporter(
    private val directory: File,
    private val runId: String? = null,
) {
    fun exportTo(output: OutputStream): Boolean {
        val files = sourceFiles()
        if (files.isEmpty()) return false
        files.forEach { file -> file.inputStream().use { it.copyTo(output) } }
        return true
    }

    fun hasLogs(): Boolean = sourceFiles().isNotEmpty()

    private fun sourceFiles(): List<File> {
        if (!directory.isDirectory) return emptyList()
        if (runId != null) {
            require(runId.matches(Regex("[A-Za-z0-9-]{1,64}"))) { "Invalid run ID" }
            return listOf(File(directory, runId + ".previous.jsonl"), File(directory, runId + ".jsonl"))
                .filter { it.isFile }
        }
        return directory.listFiles().orEmpty()
            .filter { it.isFile && (it.name.endsWith(".jsonl") || it.name.endsWith(".previous.jsonl")) }
            .sortedWith(
                compareBy<File> { it.lastModified() }
                    .thenBy { it.name.removeSuffix(".previous.jsonl").removeSuffix(".jsonl") }
                    .thenBy { if (it.name.endsWith(".previous.jsonl")) 0 else 1 }
                    .thenBy { it.name },
            )
    }
}
