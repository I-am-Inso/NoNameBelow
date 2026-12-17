package com.nonamebelow.bot.platform

import com.nonamebelow.bot.automation.AutomationEvent
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.UUID

class RunEventLogger(
    private val directory: File,
    val runId: String = UUID.randomUUID().toString(),
    private val maximumBytes: Long = DEFAULT_MAXIMUM_BYTES,
) {
    private val activeFile = File(directory, runId + ".jsonl")
    private val previousFile = File(directory, runId + ".previous.jsonl")

    init {
        require(runId.matches(RUN_ID_PATTERN)) { "Invalid run ID" }
        require(maximumBytes >= MINIMUM_MAXIMUM_BYTES) { "Log size limit is too small" }
    }

    @Synchronized
    fun record(event: AutomationEvent) {
        if (!directory.exists() && !directory.mkdirs()) return
        val safeName = DiagnosticLogSanitizer.sanitize(event.name).take(MAX_EVENT_NAME_CHARS)
        var safeDetail = DiagnosticLogSanitizer.sanitize(event.detail)
        var line = buildLine(safeName, safeDetail, event.atMillis).toByteArray(Charsets.UTF_8)
        if (line.size > maximumBytes) {
            safeDetail = safeDetail.take((maximumBytes / 4L).toInt().coerceAtLeast(16))
            line = buildLine(safeName, safeDetail, event.atMillis).toByteArray(Charsets.UTF_8)
        }
        if (line.size > maximumBytes) line = buildLine(safeName.take(16), "", event.atMillis).toByteArray(Charsets.UTF_8)
        if (line.size > maximumBytes) return
        if (activeFile.exists() && activeFile.length() + line.size > maximumBytes) {
            if (previousFile.exists() && !previousFile.delete()) return
            if (!activeFile.renameTo(previousFile)) return
        }
        runCatching {
            FileOutputStream(activeFile, true).use { stream ->
                stream.write(line)
                stream.fd.sync()
            }
        }
    }

    @Synchronized
    fun exportTo(output: OutputStream): Boolean = RunEventLogExporter(directory, runId).exportTo(output)

    private fun buildLine(name: String, detail: String, elapsedTimeMs: Long): String =
        "{\"runId\":\"" + runId + "\",\"wallTimeMs\":" + System.currentTimeMillis() +
            ",\"elapsedTimeMs\":" + elapsedTimeMs + ",\"event\":\"" + escape(name) +
            "\",\"detail\":\"" + escape(detail) + "\"}\n"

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

    companion object {
        const val DEFAULT_MAXIMUM_BYTES = 512L * 1024L
        private const val MINIMUM_MAXIMUM_BYTES = 128L
        private const val MAX_EVENT_NAME_CHARS = 64
        private val RUN_ID_PATTERN = Regex("[A-Za-z0-9-]{1,64}")
    }
}

internal object DiagnosticLogSanitizer {
    private val tokenPattern = Regex("(?i)(github_pat_[A-Za-z0-9_]{20,}|gh[pousr]_[A-Za-z0-9_]{20,})")
    private val bearerPattern = Regex("(?i)\\bBearer\\s+[A-Za-z0-9._~+/-]+=*")
    private val emailPattern = Regex("(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b")
    private val privateIdPattern = Regex("(?i)\\b(serial|androidId|imei|accountId|userId)\\s*[:=]\\s*[^\\s,;]+")
    private val windowsPathPattern = Regex("(?i)\\b[A-Z]:\\\\[^\\s\"']+")
    private val unixPathPattern = Regex("(?<![A-Za-z0-9])/(?:data|storage|sdcard|home|Users)/[^\\s\"']+")

    fun sanitize(value: String): String {
        var result = tokenPattern.replace(value, "[REDACTED]")
        result = bearerPattern.replace(result, "Bearer [REDACTED]")
        result = emailPattern.replace(result, "[REDACTED]")
        result = privateIdPattern.replace(result) { it.groupValues[1] + "=[REDACTED]" }
        result = windowsPathPattern.replace(result, "[REDACTED_PATH]")
        result = unixPathPattern.replace(result, "[REDACTED_PATH]")
        return result
    }
}
