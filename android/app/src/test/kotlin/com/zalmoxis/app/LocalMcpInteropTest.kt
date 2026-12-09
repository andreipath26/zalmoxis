package com.zalmoxis.app

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.mcpStatelessStreamableHttp
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL

class LocalMcpInteropTest {

    private val bearerToken = "a1b2c3d4".repeat(8)

    @Before
    fun setUp() {
        LocalMcpState.resetForTesting()
    }

    @After
    fun tearDown() {
        LocalMcpState.resetForTesting()
    }

    private fun startLoopbackMcpServer() = embeddedServer(CIO, port = 0, host = "127.0.0.1") {
        intercept(ApplicationCallPipeline.Plugins) {
            val origin = call.request.header(HttpHeaders.Origin)
            if (origin != null &&
                !origin.startsWith("http://127.0.0.1") &&
                !origin.startsWith("http://localhost")
            ) {
                call.respondText("Forbidden Origin", status = HttpStatusCode.Forbidden)
                finish()
                return@intercept
            }
            if (!LocalMcpState.allowed(call.request.header(HttpHeaders.Authorization), bearerToken)) {
                call.respondText("Unauthorized", status = HttpStatusCode.Unauthorized)
                finish()
                return@intercept
            }
            val contentLength = call.request.header(HttpHeaders.ContentLength)?.toLongOrNull() ?: 0L
            if (contentLength > 64L * 1024L) {
                call.respondText("Payload Too Large", status = HttpStatusCode.PayloadTooLarge)
                finish()
                return@intercept
            }
            if (!LocalMcpState.allowHttpRequest()) {
                call.respondText("Too Many Requests", status = HttpStatusCode.TooManyRequests)
                finish()
                return@intercept
            }
        }

        val mcpServer = Server(
            serverInfo = Implementation(name = "zalmoxis-local-test", version = "1.0.0"),
            options = ServerOptions(
                capabilities = ServerCapabilities(
                    tools = ServerCapabilities.Tools(listChanged = false),
                ),
            ),
        )
        mcpServer.addTool(
            name = "status",
            description = "Return local Zalmoxis MCP status.",
            inputSchema = ToolSchema(),
        ) { _ ->
            val payload = buildJsonObject {
                put("running", true)
                put("emergencyStop", LocalMcpState.emergencyStopActive)
                put("queued", LocalMcpState.inbox().size)
            }
            CallToolResult(content = listOf(TextContent(payload.toString())))
        }
        mcpServer.addTool(
            name = "submit_task",
            description = "Submit one task to local inbox.",
            inputSchema = ToolSchema(
                properties = buildJsonObject {
                    put("message", buildJsonObject { put("type", "string") })
                },
                required = listOf("message"),
            ),
        ) { req ->
            if (LocalMcpState.emergencyStopActive) {
                CallToolResult(
                    content = listOf(TextContent("Blocked: emergency stop active.")),
                    isError = true,
                )
            } else {
                val msg = req.arguments?.get("message")?.jsonPrimitive?.content.orEmpty()
                val taskId = LocalMcpState.submit(msg)
                CallToolResult(content = listOf(TextContent(buildJsonObject { put("id", taskId) }.toString())))
            }
        }
        mcpServer.addTool(
            name = "read_reply",
            description = "Read reply for a task.",
            inputSchema = ToolSchema(
                properties = buildJsonObject {
                    put("id", buildJsonObject { put("type", "string") })
                },
                required = listOf("id"),
            ),
        ) { req ->
            val id = req.arguments?.get("id")?.jsonPrimitive?.content.orEmpty()
            val task = LocalMcpState.read(id)
            val body = buildJsonObject {
                put("id", id)
                put("found", task != null)
                put("reply", task?.reply.orEmpty())
            }
            CallToolResult(content = listOf(TextContent(body.toString())))
        }

        mcpStatelessStreamableHttp("/mcp") { mcpServer }
    }.start(wait = false)

    private fun postMcp(
        port: Int,
        body: String,
        token: String? = bearerToken,
        origin: String? = null,
    ): Pair<Int, String> {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        if (origin != null) {
            Socket("127.0.0.1", port).use { sock ->
                sock.soTimeout = 5000
                val authLine = if (token != null) "Authorization: Bearer $token\r\n" else ""
                val reqHeader = buildString {
                    append("POST /mcp HTTP/1.1\r\n")
                    append("Host: 127.0.0.1:$port\r\n")
                    append("Content-Type: application/json\r\n")
                    append("Accept: application/json, text/event-stream\r\n")
                    append("Origin: $origin\r\n")
                    append(authLine)
                    append("Content-Length: ${bodyBytes.size}\r\n")
                    append("Connection: close\r\n\r\n")
                }.toByteArray(Charsets.US_ASCII)
                sock.getOutputStream().apply {
                    write(reqHeader)
                    write(bodyBytes)
                    flush()
                }
                val rawResponse = sock.getInputStream().bufferedReader().readText()
                val statusLine = rawResponse.lineSequence().firstOrNull().orEmpty()
                val statusCode = Regex("""HTTP/\S+\s+(\d{3})""").find(statusLine)?.groupValues?.get(1)?.toInt() ?: 0
                val responseBody = rawResponse.substringAfter("\r\n\r\n", "")
                return statusCode to responseBody
            }
        }
        val conn = (URL("http://127.0.0.1:$port/mcp").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setFixedLengthStreamingMode(bodyBytes.size)
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json, text/event-stream")
            if (token != null) {
                setRequestProperty("Authorization", "Bearer $token")
            }
        }
        conn.outputStream.use { it.write(bodyBytes) }
        val status = conn.responseCode
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.readText().orEmpty()
        conn.disconnect()
        return status to text
    }

    private fun extractSseOrJsonRpc(raw: String): JsonObject {
        val line = raw.lines()
            .firstOrNull { it.startsWith("data:") }
            ?.removePrefix("data:")
            ?.trim()
            ?: raw.trim()
        return Json.parseToJsonElement(line).jsonObject
    }

    @Test
    fun loopbackKtorCioEnforcesOriginBearer64KiBEmergencyStopAndTaskLifecycle() {
        val server = startLoopbackMcpServer()
        try {
            val port = runBlocking { server.engine.resolvedConnectors().first().port }
            val initBody = """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"test-client","version":"1.0"}}}"""

            // 1. Forbidden cross-site Origin
            val (originStatus, _) = postMcp(port, initBody, origin = "https://attacker.example")
            assertEquals(403, originStatus)

            // 2. Missing / wrong Bearer token
            val (missingTokenStatus, _) = postMcp(port, initBody, token = null)
            assertEquals(401, missingTokenStatus)
            val (wrongTokenStatus, _) = postMcp(port, initBody, token = "wrong-token")
            assertEquals(401, wrongTokenStatus)

            // 3. Oversized > 64 KiB body
            val hugePayload = """{"jsonrpc":"2.0","id":2,"method":"tools/list","pad":"${"A".repeat(70_000)}"}"""
            val (oversizedStatus, _) = postMcp(port, hugePayload)
            assertEquals(413, oversizedStatus)

            // 4. Valid initialize + submit_task + answer + read_reply lifecycle
            val (initStatus, _) = postMcp(port, initBody)
            assertEquals(200, initStatus)

            val submitBody = """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"submit_task","arguments":{"message":"Draft local summary"}}}"""
            val (submitStatus, submitRaw) = postMcp(port, submitBody)
            assertEquals(200, submitStatus)
            val submitRpc = extractSseOrJsonRpc(submitRaw)
            val submitText = submitRpc["result"]!!.jsonObject["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
            val taskId = Json.parseToJsonElement(submitText).jsonObject["id"]!!.jsonPrimitive.content
            assertTrue(taskId.isNotBlank())
            assertTrue(LocalMcpState.answer(taskId, "Prepared locally on device."))

            val readBody = """{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"read_reply","arguments":{"id":"$taskId"}}}"""
            val (readStatus, readRaw) = postMcp(port, readBody)
            assertEquals(200, readStatus)
            val readRpc = extractSseOrJsonRpc(readRaw)
            val readText = readRpc["result"]!!.jsonObject["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
            assertEquals("Prepared locally on device.", Json.parseToJsonElement(readText).jsonObject["reply"]!!.jsonPrimitive.content)

            // 5. Emergency stop blocks submission
            LocalMcpState.setEmergencyStop(true)
            val (stopStatus, stopRaw) = postMcp(port, submitBody)
            assertEquals(200, stopStatus)
            val stopRpc = extractSseOrJsonRpc(stopRaw)
            assertTrue(stopRpc["result"]!!.jsonObject["isError"]!!.jsonPrimitive.content.toBoolean())
            assertFalse(LocalMcpState.inbox().any { it.message == "Draft local summary" && it.reply == null })
        } finally {
            server.stop(100, 500)
        }
    }

    @Test
    fun updateCheckOutcomeClassifiesAvailableUpToDateAndFailure() {
        val candidate = AppUpdate(
            versionCode = 200042L,
            tag = "v2.0.42",
            name = "Zalmoxis 2.0.42",
            downloadUrl = "https://github.com/andreipath26/zalmoxis/releases/download/v2.0.42/app.apk",
            expectedSha256 = "0".repeat(64),
            sizeBytes = 1024L,
        )
        val avail = GitHubAppUpdates.classifyResult(update = candidate, failureReason = null)
        assertTrue(avail is UpdateCheckOutcome.Available)
        assertEquals(candidate, (avail as UpdateCheckOutcome.Available).update)

        val upToDate = GitHubAppUpdates.classifyResult(update = null, failureReason = null)
        assertEquals(UpdateCheckOutcome.UpToDate, upToDate)

        val failed = GitHubAppUpdates.classifyResult(update = null, failureReason = "Network timeout")
        assertTrue(failed is UpdateCheckOutcome.Failed)
        assertEquals("Network timeout", (failed as UpdateCheckOutcome.Failed).reason)
        assertNotNull(failed.reason)
    }
}
