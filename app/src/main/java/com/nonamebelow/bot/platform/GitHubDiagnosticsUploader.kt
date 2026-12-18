package com.nonamebelow.bot.platform

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Base64

class GitHubUploadException(message: String, val retryable: Boolean) : IOException(message)

class GitHubDiagnosticsUploader(
    private val apiBaseUrl: String = DEFAULT_API_BASE_URL,
    private val owner: String = REPOSITORY_OWNER,
    private val repository: String = REPOSITORY_NAME,
    private val branch: String = DIAGNOSTICS_BRANCH,
) {
    fun upload(file: File, runId: String, token: String) {
        require(runId.matches(RUN_ID_PATTERN)) { "Invalid run ID" }
        require(token.isNotBlank()) { "GitHub token is missing" }
        require(file.isFile) { "Run log does not exist" }
        require(file.length() in 1..MAXIMUM_UPLOAD_BYTES) { "Run log size is outside the upload limit" }

        val bytes = file.readBytes()
        val contentPath = "diagnostics/runs/" + runId + ".jsonl"
        val encodedPath = contentPath.split('/').joinToString("/") {
            URLEncoder.encode(it, "UTF-8").replace("+", "%20")
        }
        val apiPath = "/repos/" + owner + "/" + repository + "/contents/" + encodedPath
        val getUrl = apiBaseUrl + apiPath + "?ref=" + URLEncoder.encode(branch, "UTF-8")

        val existing = request("GET", getUrl, token)
        when (existing.statusCode) {
            200 -> {
                if (remoteContentMatches(existing.body, bytes)) return
                throw GitHubUploadException("A different log already exists at the run path", false)
            }
            404 -> Unit
            else -> throw failureFor(existing.statusCode)
        }

        val encodedContent = Base64.getEncoder().encodeToString(bytes)
        val body = "{\"message\":\"Upload diagnostic run " + runId + "\",\"content\":\"" +
            encodedContent + "\",\"branch\":\"" + branch + "\"}"
        val uploaded = request("PUT", apiBaseUrl + apiPath, token, body)
        if (uploaded.statusCode == 200 || uploaded.statusCode == 201) return
        if (uploaded.statusCode == 409 || uploaded.statusCode == 422) {
            val afterConflict = request("GET", getUrl, token)
            if (afterConflict.statusCode == 200 && remoteContentMatches(afterConflict.body, bytes)) return
        }
        throw failureFor(uploaded.statusCode)
    }

    private fun request(method: String, url: String, token: String, body: String? = null): HttpResponse {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("Authorization", "Bearer " + token)
            connection.setRequestProperty("X-GitHub-Api-Version", GITHUB_API_VERSION)
            connection.setRequestProperty("User-Agent", USER_AGENT)
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseBody = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return HttpResponse(status, responseBody)
        } finally {
            connection.disconnect()
        }
    }

    private fun remoteContentMatches(responseBody: String, localBytes: ByteArray): Boolean {
        val encoded = CONTENT_PATTERN.find(responseBody)?.groupValues?.getOrNull(1) ?: return false
        val remoteBytes = runCatching { Base64.getMimeDecoder().decode(encoded) }.getOrNull() ?: return false
        return remoteBytes.contentEquals(localBytes)
    }

    private fun failureFor(statusCode: Int): GitHubUploadException {
        val retryable = statusCode == 408 || statusCode == 425 || statusCode == 429 || statusCode in 500..599
        return GitHubUploadException("GitHub Contents API returned HTTP " + statusCode, retryable)
    }

    private data class HttpResponse(val statusCode: Int, val body: String)

    companion object {
        const val REPOSITORY_OWNER = "I-am-Inso"
        const val REPOSITORY_NAME = "NoNameBelow"
        const val DIAGNOSTICS_BRANCH = "bot-diagnostics"
        private const val DEFAULT_API_BASE_URL = "https://api.github.com"
        private const val GITHUB_API_VERSION = "2022-11-28"
        private const val USER_AGENT = "NoNameBelowBot-Diagnostics"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 20_000
        private const val MAXIMUM_UPLOAD_BYTES = 1024L * 1024L
        private val RUN_ID_PATTERN = Regex("[A-Za-z0-9-]{1,64}")
        private val CONTENT_PATTERN = Regex(""""content"\s*:\s*"([^"]+)"""")
    }
}
