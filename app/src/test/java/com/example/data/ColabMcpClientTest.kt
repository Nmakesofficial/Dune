package com.example.data

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ColabMcpClientTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInsecureEndpointByDefault() {
        ColabMcpClient(
            endpointUrl = "http://colaboratory.example.com/mcp",
            allowInsecureLoopbackForTest = false
        )
    }

    @Test
    fun executePythonNegotiatesMcpSessionCreatesRuntimeAndParsesJsonResult() = runTest {
        val client = ColabMcpClient(
            endpointUrl = server.url("/mcp").toString(),
            allowInsecureLoopbackForTest = true
        )

        // 1. initialize -> returns Mcp-Session-Id header
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Mcp-Session-Id", "sess-abc-123")
                .setHeader("Content-Type", "application/json")
                .setBody("""{"jsonrpc":"2.0","id":1,"result":{"protocolVersion":"2024-11-05","capabilities":{"tools":{}}}}""")
        )
        // 2. notifications/initialized -> 202 empty
        server.enqueue(MockResponse().setResponseCode(202))
        // 3. tools/list inside ensureInitialized
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(buildToolsListRpcJson())
        )
        // 4. list_runtimes -> empty
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"jsonrpc":"2.0","id":3,"result":{"structuredContent":{"runtimes":[]}}}""")
        )
        // 5. create_runtime -> rt-gpu-1
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"jsonrpc":"2.0","id":4,"result":{"structuredContent":{"runtime_id":"rt-gpu-1","accelerator":"NVIDIA_TESLA_T4"}}}""")
        )
        // 6. create_session -> py-sess-7
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"jsonrpc":"2.0","id":5,"result":{"structuredContent":{"session_id":"py-sess-7"}}}""")
        )
        // 7. execute_code -> stdout
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"jsonrpc":"2.0","id":6,"result":{"structuredContent":{"stdout":"42.0\n","stderr":""}}}""")
        )

        val result = client.executePython(
            accessToken = "colab-tok-1",
            code = "print(6 * 7)",
            preferredAccelerator = "T4 GPU"
        )

        assertTrue(result.success)
        assertEquals("42.0\n", result.stdout)
        assertEquals("rt-gpu-1", result.runtimeId)

        val initReq = server.takeRequest()
        assertEquals("Bearer colab-tok-1", initReq.getHeader("Authorization"))
        assertTrue(initReq.body.readUtf8().contains("\"method\":\"initialize\""))

        server.takeRequest() // notifications/initialized
        val toolsReq = server.takeRequest()
        assertEquals("sess-abc-123", toolsReq.getHeader("Mcp-Session-Id"))

        server.takeRequest() // list_runtimes
        val createRtReq = server.takeRequest()
        val createRtBody = createRtReq.body.readUtf8()
        assertTrue(createRtBody.contains("NVIDIA_TESLA_T4"))

        server.takeRequest() // create_session
        val execReq = server.takeRequest()
        val execBody = execReq.body.readUtf8()
        assertTrue(execBody.contains("execute_code"))
        assertTrue(execBody.contains("py-sess-7"))
        assertTrue(execBody.contains("print(6 * 7)"))
    }

    @Test
    fun handlesSseStreamResponseAndSessionExpiryRetry() = runTest {
        val client = ColabMcpClient(
            endpointUrl = server.url("/mcp").toString(),
            allowInsecureLoopbackForTest = true
        )

        // Initial handshake
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Mcp-Session-Id", "sess-old")
                .setBody("""{"jsonrpc":"2.0","id":1,"result":{"protocolVersion":"2024-11-05"}}""")
        )
        server.enqueue(MockResponse().setResponseCode(202))
        server.enqueue(MockResponse().setResponseCode(200).setBody(buildToolsListRpcJson()))

        // First executePython triggers list_runtimes -> 404 expired session!
        server.enqueue(MockResponse().setResponseCode(404).setBody("Session expired"))

        // Automatic re-init handshake
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Mcp-Session-Id", "sess-fresh")
                .setBody("""{"jsonrpc":"2.0","id":3,"result":{"protocolVersion":"2024-11-05"}}""")
        )
        server.enqueue(MockResponse().setResponseCode(202))
        server.enqueue(MockResponse().setResponseCode(200).setBody(buildToolsListRpcJson()))

        // Retry list_runtimes succeeds with an existing runtime & session
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"jsonrpc":"2.0","id":5,"result":{"structuredContent":{"runtimes":[{"runtime_id":"rt-cpu-9","accelerator":"CPU","session_id":"s-9"}]}}}""")
        )
        // execute_code responds as text/event-stream SSE
        val sseBody = """
            event: message
            data: {"jsonrpc":"2.0","id":6,"result":{"content":[{"type":"text","text":"SSE Python OK"}]}}

        """.trimIndent()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(sseBody)
        )

        val result = client.executePython(
            accessToken = "colab-tok-2",
            code = "print('SSE Python OK')",
            preferredAccelerator = "CPU"
        )

        assertTrue(result.success)
        assertEquals("SSE Python OK", result.stdout)
        assertEquals("rt-cpu-9", result.runtimeId)
    }

    @Test
    fun extractsRunnablePythonFromNotebookCells() {
        val notebookJson = JSONObject().apply {
            put("nbformat", 4)
            put("nbformat_minor", 5)
            put(
                "cells",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("cell_type", "markdown")
                            put("source", JSONArray().put("# Ignore markdown"))
                        }
                    )
                    put(
                        JSONObject().apply {
                            put("cell_type", "code")
                            put("source", JSONArray().put("import math\n").put("x = math.sqrt(16)"))
                        }
                    )
                    put(
                        JSONObject().apply {
                            put("cell_type", "code")
                            put("source", "print(x)")
                        }
                    )
                }
            )
        }.toString()

        val extracted = NotebookFormatConverter.extractRunnablePython("demo.ipynb", notebookJson)
        assertFalse(extracted.contains("Ignore markdown"))
        assertTrue(extracted.contains("import math"))
        assertTrue(extracted.contains("print(x)"))
    }

    private fun buildToolsListRpcJson(): String {
        val tools = JSONArray().apply {
            put(toolSchema("list_runtimes", emptyList()))
            put(toolSchema("create_runtime", listOf("accelerator", "variant")))
            put(toolSchema("create_session", listOf("runtime_id")))
            put(toolSchema("execute_code", listOf("session_id", "code")))
        }
        return JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", 2)
            .put("result", JSONObject().put("tools", tools))
            .toString()
    }

    private fun toolSchema(name: String, propNames: List<String>): JSONObject {
        val props = JSONObject()
        propNames.forEach { p -> props.put(p, JSONObject().put("type", "string")) }
        return JSONObject()
            .put("name", name)
            .put("description", name)
            .put("inputSchema", JSONObject().put("type", "object").put("properties", props))
    }
}
