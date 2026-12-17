package com.nonamebelow.bot.platform

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubDiagnosticsUploaderTest {
    @Test
    fun uploadsOneUniqueRunFileToTheDiagnosticsBranchWithBearerAuth() = withServer { server, baseUrl ->
        val requestBody = StringBuilder()
        var requestPath = ""
        var authorization = ""
        server.createContext("/") { exchange ->
            if (exchange.requestMethod == "GET") {
                respond(exchange, 404, "{}")
            } else {
                requestPath = exchange.requestURI.path
                authorization = exchange.requestHeaders.getFirst("Authorization") ?: ""
                requestBody.append(exchange.requestBody.bufferedReader().readText())
                respond(exchange, 201, """{"content":{"path":"diagnostics/runs/run-123.jsonl"}}""")
            }
        }
        server.start()
        val file = Files.createTempFile("run-123", ".jsonl").toFile().apply { writeText("{\"event\":\"BOT_STOPPED\"}\n") }

        GitHubDiagnosticsUploader(baseUrl).upload(file, "run-123", "github_pat_test_token_12345678901234567890")

        assertEquals("/repos/I-am-Inso/NoNameBelow/contents/diagnostics/runs/run-123.jsonl", requestPath)
        assertEquals("Bearer github_pat_test_token_12345678901234567890", authorization)
        assertTrue(requestBody.toString().contains("\"branch\":\"bot-diagnostics\""))
        assertTrue(requestBody.toString().contains(Base64.getEncoder().encodeToString(file.readBytes())))
        file.delete()
    }

    @Test
    fun recognizesAnAlreadyUploadedIdenticalRunAfterAnAmbiguousNetworkFailure() = withServer { server, baseUrl ->
        val bytes = "{\"runId\":\"run-repeat\"}\n".toByteArray()
        var putCount = 0
        server.createContext("/") { exchange ->
            if (exchange.requestMethod == "GET") {
                val content = Base64.getEncoder().encodeToString(bytes)
                respond(exchange, 200, """{"sha":"abc","content":"$content","encoding":"base64"}""")
            } else {
                putCount++
                respond(exchange, 201, "{}")
            }
        }
        server.start()
        val file = Files.createTempFile("run-repeat", ".jsonl").toFile().apply { writeBytes(bytes) }

        GitHubDiagnosticsUploader(baseUrl).upload(file, "run-repeat", "token")

        assertEquals(0, putCount)
        file.delete()
    }

    @Test
    fun classifiesServerErrorsAsRetryable() = withServer { server, baseUrl ->
        server.createContext("/") { exchange -> respond(exchange, 503, "{}") }
        server.start()
        val file = Files.createTempFile("run-retry", ".jsonl").toFile().apply { writeText("log") }

        val failure = runCatching {
            GitHubDiagnosticsUploader(baseUrl).upload(file, "run-retry", "token")
        }.exceptionOrNull()

        assertTrue(failure is GitHubUploadException)
        assertTrue((failure as GitHubUploadException).retryable)
        file.delete()
    }

    @Test
    fun rejectsRunIdsThatCouldChangeTheRemotePath() {
        val failure = runCatching {
            GitHubDiagnosticsUploader("http://127.0.0.1").upload(File("unused"), "../other", "token")
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    private fun withServer(block: (HttpServer, String) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            block(server, "http://127.0.0.1:${server.address.port}")
        } finally {
            server.stop(0)
        }
    }

    private fun respond(exchange: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray()
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }
}
