package com.nonamebelow.bot.platform

import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.Closeable
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubDiagnosticsUploaderTest {
    @Test
    fun uploadsOneUniqueRunFileToTheDiagnosticsBranchWithBearerAuth() {
        var requestPath = ""
        var authorization = ""
        var requestBody = ""
        val server = LocalHttpServer { request ->
            if (request.method == "GET") Response(404, "{}") else {
                requestPath = request.path.substringBefore("?")
                authorization = request.headers["authorization"] ?: ""
                requestBody = request.body
                Response(201, """{"content":{"path":"diagnostics/runs/run-123.jsonl"}}""")
            }
        }
        server.start()
        try {
            val file = Files.createTempFile("run-123", ".jsonl").toFile().apply {
                writeText("{\"event\":\"BOT_STOPPED\"}\n")
            }
            GitHubDiagnosticsUploader(server.baseUrl).upload(
                file,
                "run-123",
                "github_pat_test_token_12345678901234567890",
            )

            assertEquals("/repos/I-am-Inso/NoNameBelow/contents/diagnostics/runs/run-123.jsonl", requestPath)
            assertEquals("Bearer github_pat_test_token_12345678901234567890", authorization)
            assertTrue(requestBody.contains("\"branch\":\"bot-diagnostics\""))
            assertTrue(requestBody.contains(Base64.getEncoder().encodeToString(file.readBytes())))
            file.delete()
        } finally {
            server.close()
        }
    }

    @Test
    fun recognizesAnAlreadyUploadedIdenticalRunAfterAnAmbiguousNetworkFailure() {
        val bytes = "{\"runId\":\"run-repeat\"}\n".toByteArray()
        val putCount = AtomicInteger()
        val server = LocalHttpServer { request ->
            if (request.method == "GET") {
                val content = Base64.getEncoder().encodeToString(bytes)
                Response(200, """{"sha":"abc","content":"$content","encoding":"base64"}""")
            } else {
                putCount.incrementAndGet()
                Response(201, "{}")
            }
        }
        server.start()
        try {
            val file = Files.createTempFile("run-repeat", ".jsonl").toFile().apply { writeBytes(bytes) }
            GitHubDiagnosticsUploader(server.baseUrl).upload(file, "run-repeat", "token")
            assertEquals(0, putCount.get())
            file.delete()
        } finally {
            server.close()
        }
    }

    @Test
    fun classifiesServerErrorsAsRetryable() {
        val server = LocalHttpServer { Response(503, "{}") }
        server.start()
        try {
            val file = Files.createTempFile("run-retry", ".jsonl").toFile().apply { writeText("log") }
            val failure = runCatching {
                GitHubDiagnosticsUploader(server.baseUrl).upload(file, "run-retry", "token")
            }.exceptionOrNull()
            assertTrue(failure is GitHubUploadException)
            assertTrue((failure as GitHubUploadException).retryable)
            file.delete()
        } finally {
            server.close()
        }
    }

    @Test
    fun rejectsRunIdsThatCouldChangeTheRemotePath() {
        val failure = runCatching {
            GitHubDiagnosticsUploader("http://127.0.0.1").upload(java.io.File("unused"), "../other", "token")
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    private data class Request(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: String,
    )

    private data class Response(val status: Int, val body: String)

    private class LocalHttpServer(private val respond: (Request) -> Response) : Closeable {
        private val socket = ServerSocket(0)
        val baseUrl: String = "http://127.0.0.1:${socket.localPort}"
        private val thread = Thread {
            while (!socket.isClosed) {
                val client = try { socket.accept() } catch (_: Exception) { break }
                client.use { handle(it) }
            }
        }

        fun start() { thread.start() }

        private fun handle(client: Socket) {
            val input = BufferedInputStream(client.getInputStream())
            val reader = BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            val headers = linkedMapOf<String, String>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                val separator = line.indexOf(':')
                if (separator > 0) headers[line.substring(0, separator).lowercase()] = line.substring(separator + 1).trim()
            }
            val length = headers["content-length"]?.toIntOrNull() ?: 0
            val bodyBytes = ByteArray(length)
            var offset = 0
            while (offset < length) {
                val count = input.read(bodyBytes, offset, length - offset)
                if (count < 0) break
                offset += count
            }
            val response = respond(
                Request(
                    method = parts.getOrElse(0) { "" },
                    path = parts.getOrElse(1) { "" },
                    headers = headers,
                    body = String(bodyBytes, 0, offset, StandardCharsets.UTF_8),
                ),
            )
            val bytes = response.body.toByteArray(StandardCharsets.UTF_8)
            val output = client.getOutputStream()
            output.write(
                "HTTP/1.1 ${response.status} Result\r\nContent-Type: application/json\r\n" +
                    "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                    .toByteArray(StandardCharsets.UTF_8),
            )
            output.write(bytes)
            output.flush()
        }

        override fun close() {
            socket.close()
            thread.join(1_000L)
        }
    }
}
