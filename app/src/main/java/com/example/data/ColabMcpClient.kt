package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.app
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

data class ColabRuntimeInfo(
    val id: String,
    val label: String,
    val accelerator: String = "CPU",
    val state: String = "READY",
    val sessionId: String? = null
)

data class ColabMcpToolSpec(
    val name: String,
    val description: String,
    val parameterNames: Set<String>
)

data class ColabExecutionResult(
    val success: Boolean,
    val stdout: String,
    val stderr: String,
    val errorMessage: String? = null,
    val runtimeId: String? = null,
    val runtimeLabel: String = "Colab Cloud",
    val durationMs: Long = 0L
) {
    fun formattedOutput(): String = buildString {
        if (stdout.isNotBlank()) appendLine(stdout.trimEnd())
        if (stderr.isNotBlank()) {
            if (isNotEmpty()) appendLine()
            appendLine("[stderr]")
            appendLine(stderr.trimEnd())
        }
        if (!errorMessage.isNullOrBlank()) {
            if (isNotEmpty()) appendLine()
            appendLine("[error] $errorMessage")
        }
        if (isEmpty()) {
            append(if (success) "(Completed with no output)" else "Execution failed")
        }
    }.trim()
}

/**
 * Real Model Context Protocol (MCP) JSON-RPC 2.0 client for Google Colab's hosted MCP server
 * (`https://colaboratory.googleapis.com/mcp`). Supports Streamable HTTP (`application/json` and
 * `text/event-stream`), `Mcp-Session-Id` negotiation, `x-goog-user-project` quota routing,
 * dynamic tool schema inspection, runtime lifecycle management, and cloud Python/AI execution.
 */
class ColabMcpClient(
    private val endpointUrl: String = DEFAULT_MCP_ENDPOINT,
    private val allowInsecureLoopbackForTest: Boolean = false,
    private val quotaProjectIdProvider: () -> String? = ::resolveDefaultQuotaProjectId
) {
    companion object {
        const val DEFAULT_MCP_ENDPOINT = "https://colaboratory.googleapis.com/mcp"
        private const val PROTOCOL_VERSION = "2024-11-05"
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val READ_TIMEOUT_MS = 40_000

        internal fun resolveDefaultQuotaProjectId(): String? =
            runCatching { Firebase.app.options.projectId?.trim()?.takeIf { it.isNotEmpty() } }.getOrNull()
    }

    private val requestIdGen = AtomicLong(1L)
    private val sessionMutex = Mutex()

    @Volatile
    private var mcpSessionId: String? = null

    @Volatile
    private var isInitialized: Boolean = false

    @Volatile
    private var initializedTokenHash: Int? = null

    @Volatile
    private var cachedTools: Map<String, ColabMcpToolSpec> = emptyMap()

    init {
        validateEndpointUrl(endpointUrl)
    }

    suspend fun resetSession() {
        sessionMutex.withLock {
            mcpSessionId = null
            isInitialized = false
            initializedTokenHash = null
            cachedTools = emptyMap()
        }
    }

    suspend fun listTools(accessToken: String): List<ColabMcpToolSpec> {
        ensureInitialized(accessToken)
        return fetchToolsInternal(accessToken).values.toList()
    }

    suspend fun listRuntimes(accessToken: String): List<ColabRuntimeInfo> {
        ensureInitialized(accessToken)
        val result = callTool(accessToken, "list_runtimes", JSONObject())
        return parseRuntimes(result)
    }

    suspend fun listRuntimeSpecs(accessToken: String): List<String> {
        ensureInitialized(accessToken)
        val result = callTool(accessToken, "list_runtime_specs", JSONObject())
        val structured = result.optJSONObject("structuredContent")
        val arr = structured?.optJSONArray("runtime_specs")
            ?: structured?.optJSONArray("specs")
            ?: structured?.optJSONArray("items")
        if (arr != null) {
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i)
                    if (obj != null) {
                        val accel = obj.optString("accelerator").ifBlank { obj.optString("accelerator_type") }
                        val variant = obj.optString("variant").ifBlank { obj.optString("name") }
                        add(listOf(variant, accel).filter { it.isNotBlank() }.joinToString(" · "))
                    } else {
                        arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
            }
        }
        val text = extractTextContent(result)
        return if (text.isBlank()) emptyList() else listOf(text)
    }

    suspend fun createRuntime(
        accessToken: String,
        accelerator: String = "CPU"
    ): ColabRuntimeInfo {
        ensureInitialized(accessToken)
        val tools = cachedTools.ifEmpty { fetchToolsInternal(accessToken) }
        val spec = tools["create_runtime"]
        val params = JSONObject()
        val upperAccel = accelerator.uppercase()
        val normalizedAccel = when {
            upperAccel == "NONE" || upperAccel == "CPU" || upperAccel.isBlank() -> "NONE"
            upperAccel.contains("T4") || upperAccel.contains("GPU") -> "NVIDIA_TESLA_T4"
            else -> upperAccel
        }
        val paramNames = spec?.parameterNames.orEmpty()
        when {
            "accelerator" in paramNames -> params.put("accelerator", normalizedAccel)
            "accelerator_type" in paramNames -> params.put("accelerator_type", normalizedAccel)
            normalizedAccel != "NONE" -> params.put("accelerator", normalizedAccel)
        }
        if ("variant" in paramNames) {
            params.put("variant", "STANDARD")
        }

        val result = callTool(accessToken, "create_runtime", params)
        val parsed = parseRuntimes(result).firstOrNull()
        return parsed ?: ColabRuntimeInfo(
            id = extractRuntimeId(result) ?: "colab-runtime",
            label = if (normalizedAccel == "NONE") "Colab CPU" else "Colab $accelerator",
            accelerator = if (normalizedAccel == "NONE") "CPU" else accelerator,
            state = "READY"
        )
    }

    suspend fun deleteRuntime(accessToken: String, runtimeId: String) {
        ensureInitialized(accessToken)
        val tools = cachedTools.ifEmpty { fetchToolsInternal(accessToken) }
        val paramNames = tools["delete_runtime"]?.parameterNames.orEmpty()
        val args = JSONObject().apply {
            val key = when {
                "runtime_id" in paramNames -> "runtime_id"
                "endpoint" in paramNames -> "endpoint"
                else -> "name"
            }
            put(key, runtimeId)
        }
        callTool(accessToken, "delete_runtime", args)
    }

    /**
     * Executes Python code on a real Google Colab cloud runtime via Colab MCP, creating or reusing
     * an active runtime and session as required by the server's tool definitions.
     */
    suspend fun executePython(
        accessToken: String,
        code: String,
        preferredAccelerator: String = "CPU",
        preferredRuntimeId: String? = null
    ): ColabExecutionResult {
        require(code.isNotBlank()) { "Python code cannot be blank." }
        require(code.length <= 64_000) { "Python code exceeds the 64,000 character limit." }
        val started = System.currentTimeMillis()
        ensureInitialized(accessToken)
        val tools = cachedTools.ifEmpty { fetchToolsInternal(accessToken) }

        val targetAccel = preferredAccelerator.uppercase().let {
            if (it.contains("GPU") || it.contains("T4")) "T4" else "CPU"
        }

        val existingRuntimes = if ("list_runtimes" in tools || tools.isEmpty()) {
            try {
                listRuntimes(accessToken)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: GoogleWorkspaceHttpException) {
                if (e.status == 401 || e.status == 403 || e.status == 429) throw e
                emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }
        var activeRuntime = existingRuntimes.firstOrNull { rt ->
            val idMatches = preferredRuntimeId != null && rt.id == preferredRuntimeId
            val accelMatches = rt.accelerator.contains(targetAccel, ignoreCase = true) ||
                (targetAccel == "CPU" && rt.accelerator.equals("NONE", ignoreCase = true))
            idMatches || accelMatches
        } ?: existingRuntimes.firstOrNull()

        if (activeRuntime == null) {
            activeRuntime = createRuntime(accessToken, preferredAccelerator)
        }

        // Create session if the server advertises create_session and runtime lacks a session ID
        var sessionId = activeRuntime.sessionId
        val createSessionSpec = tools["create_session"]
        if (sessionId.isNullOrBlank() && createSessionSpec != null) {
            val sessionArgs = JSONObject().apply {
                val p = createSessionSpec.parameterNames
                when {
                    "runtime_id" in p -> put("runtime_id", activeRuntime.id)
                    "endpoint" in p -> put("endpoint", activeRuntime.id)
                    "runtime_name" in p -> put("runtime_name", activeRuntime.id)
                    else -> put("runtime_id", activeRuntime.id)
                }
            }
            val sessionRes = try {
                callTool(accessToken, "create_session", sessionArgs)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: GoogleWorkspaceHttpException) {
                if (e.status == 401 || e.status == 403 || e.status == 429) throw e
                null
            } catch (_: Exception) {
                null
            }
            sessionId = sessionRes?.let { extractSessionId(it) }
        }

        val executeToolName = when {
            "execute_code" in tools -> "execute_code"
            "run_code" in tools -> "run_code"
            else -> "execute_code"
        }
        val execParamNames = tools[executeToolName]?.parameterNames.orEmpty()
        val execArgs = JSONObject().apply {
            val codeKey = when {
                "code" in execParamNames -> "code"
                "source" in execParamNames -> "source"
                "python_code" in execParamNames -> "python_code"
                else -> "code"
            }
            put(codeKey, code)

            when {
                sessionId != null && "session_id" in execParamNames -> put("session_id", sessionId)
                "runtime_id" in execParamNames -> put("runtime_id", activeRuntime.id)
                "endpoint" in execParamNames -> put("endpoint", activeRuntime.id)
                "runtime_name" in execParamNames -> put("runtime_name", activeRuntime.id)
                sessionId != null -> put("session_id", sessionId)
                else -> put("runtime_id", activeRuntime.id)
            }
        }

        val toolResult = callTool(accessToken, executeToolName, execArgs)
        val elapsed = System.currentTimeMillis() - started
        return parseExecutionResult(
            result = toolResult,
            runtime = activeRuntime,
            durationMs = elapsed
        )
    }

    suspend fun callTool(
        accessToken: String,
        toolName: String,
        arguments: JSONObject
    ): JSONObject {
        val params = JSONObject().apply {
            put("name", toolName)
            put("arguments", arguments)
        }
        val response = executeRpcWithSessionRetry(
            accessToken = accessToken,
            method = "tools/call",
            params = params
        )
        val result = response.optJSONObject("result") ?: response
        if (result.optBoolean("isError", false)) {
            val errMsg = extractTextContent(result).ifBlank { "Colab MCP tool '$toolName' returned an error." }
            throw IOException(errMsg)
        }
        return result
    }

    private suspend fun ensureInitialized(accessToken: String) {
        val tokenHash = accessToken.hashCode()
        if (isInitialized && initializedTokenHash == tokenHash) return

        sessionMutex.withLock {
            if (isInitialized && initializedTokenHash == tokenHash) return
            val initParams = JSONObject().apply {
                put("protocolVersion", PROTOCOL_VERSION)
                put("capabilities", JSONObject())
                put(
                    "clientInfo",
                    JSONObject().apply {
                        put("name", "Dune")
                        put("version", "1.0.0")
                    }
                )
            }
            sendRpcRequest(
                accessToken = accessToken,
                method = "initialize",
                params = initParams,
                isNotification = false
            )
            initializedTokenHash = tokenHash
            isInitialized = true
            runCatching {
                sendRpcRequest(
                    accessToken = accessToken,
                    method = "notifications/initialized",
                    params = JSONObject(),
                    isNotification = true
                )
            }
            runCatching {
                val resp = sendRpcRequest(
                    accessToken = accessToken,
                    method = "tools/list",
                    params = JSONObject(),
                    isNotification = false
                )
                parseAndCacheTools(resp)
            }
        }
    }

    private suspend fun fetchToolsInternal(accessToken: String): Map<String, ColabMcpToolSpec> {
        val resp = executeRpcWithSessionRetry(
            accessToken = accessToken,
            method = "tools/list",
            params = JSONObject()
        )
        return parseAndCacheTools(resp)
    }

    private fun parseAndCacheTools(resp: JSONObject): Map<String, ColabMcpToolSpec> {
        val arr = resp.optJSONObject("result")?.optJSONArray("tools") ?: return emptyMap()
        val parsed = linkedMapOf<String, ColabMcpToolSpec>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val name = item.optString("name").trim()
            if (name.isEmpty()) continue
            val props = item.optJSONObject("inputSchema")?.optJSONObject("properties")
            val keys = buildSet {
                props?.keys()?.forEach { add(it) }
            }
            parsed[name] = ColabMcpToolSpec(
                name = name,
                description = item.optString("description"),
                parameterNames = keys
            )
        }
        cachedTools = parsed
        return parsed
    }

    private suspend fun executeRpcWithSessionRetry(
        accessToken: String,
        method: String,
        params: JSONObject
    ): JSONObject {
        return try {
            sendRpcRequest(accessToken, method, params, isNotification = false)
        } catch (e: McpSessionExpiredException) {
            resetSession()
            ensureInitialized(accessToken)
            sendRpcRequest(accessToken, method, params, isNotification = false)
        }
    }

    private class McpSessionExpiredException(message: String) : IOException(message)

    private suspend fun sendRpcRequest(
        accessToken: String,
        method: String,
        params: JSONObject,
        isNotification: Boolean
    ): JSONObject = withContext(Dispatchers.IO) {
        require(accessToken.isNotBlank()) { "Colab MCP OAuth access token is empty." }
        validateEndpointUrl(endpointUrl)

        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            if (!isNotification) {
                put("id", requestIdGen.getAndIncrement())
            }
            put("method", method)
            put("params", params)
        }.toString().toByteArray(Charsets.UTF_8)

        val quotaProject = quotaProjectIdProvider()?.trim()?.takeIf { it.isNotEmpty() }
        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setFixedLengthStreamingMode(payload.size)
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json, text/event-stream")
            if (quotaProject != null) {
                setRequestProperty("x-goog-user-project", quotaProject)
            }
            mcpSessionId?.takeIf { it.isNotBlank() }?.let { sid ->
                setRequestProperty("Mcp-Session-Id", sid)
            }
        }

        try {
            conn.outputStream.use { out ->
                out.write(payload)
                out.flush()
            }

            conn.getHeaderField("Mcp-Session-Id")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { mcpSessionId = it }

            val status = conn.responseCode
            val contentType = conn.contentType.orEmpty()
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val rawBody = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if ((status == 404 || status == 410) && !mcpSessionId.isNullOrBlank()) {
                throw McpSessionExpiredException("Colab MCP session expired ($status).")
            }
            if (status !in 200..299) {
                val parsedMsg = runCatching {
                    val json = JSONObject(rawBody)
                    json.optJSONObject("error")?.optString("message")
                        ?.takeIf { it.isNotBlank() }
                        ?: json.optString("message").takeIf { it.isNotBlank() }
                }.getOrNull()
                val detail = parsedMsg ?: rawBody.take(240).ifBlank { "HTTP $status" }
                val message = when (status) {
                    401 -> "Colab MCP authorization expired (401). Please reconnect Colab MCP. $detail"
                    403 -> "Colab MCP access denied (403). Enable the Colaboratory API and OAuth scope in Google Cloud Console. $detail"
                    404 -> "Colab MCP endpoint not found (404). Make sure Google Colab MCP / Colaboratory API is enabled for your account. $detail"
                    else -> "Colab MCP HTTP $status: $detail"
                }
                throw GoogleWorkspaceHttpException(status, message.trim())
            }
            if (isNotification || rawBody.isBlank()) {
                return@withContext JSONObject()
            }

            val jsonObj = parseMcpPayload(rawBody, contentType)
            jsonObj.optJSONObject("error")?.let { err ->
                val code = err.optInt("code", -1)
                val msg = err.optString("message").ifBlank { "Colab MCP error ($code)" }
                if (code == -32001 || msg.contains("session", ignoreCase = true)) {
                    throw McpSessionExpiredException(msg)
                }
                throw IOException(msg)
            }
            jsonObj
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseMcpPayload(rawBody: String, contentType: String): JSONObject {
        val trimmed = rawBody.trim()
        if (contentType.contains("text/event-stream", ignoreCase = true) ||
            trimmed.startsWith("event:") ||
            trimmed.startsWith("data:")
        ) {
            val dataEvents = mutableListOf<String>()
            val currentBuffer = StringBuilder()
            rawBody.lineSequence().forEach { line ->
                when {
                    line.startsWith("data:") -> {
                        val slice = line.removePrefix("data:").trimStart()
                        if (currentBuffer.isNotEmpty()) currentBuffer.append('\n')
                        currentBuffer.append(slice)
                    }
                    line.isBlank() -> {
                        if (currentBuffer.isNotEmpty()) {
                            dataEvents += currentBuffer.toString()
                            currentBuffer.clear()
                        }
                    }
                }
            }
            if (currentBuffer.isNotEmpty()) {
                dataEvents += currentBuffer.toString()
            }
            for (candidate in dataEvents.asReversed()) {
                val parsed = runCatching { JSONObject(candidate) }.getOrNull() ?: continue
                if (parsed.has("result") || parsed.has("error")) {
                    return parsed
                }
            }
            dataEvents.lastOrNull()?.let { return JSONObject(it) }
        }
        return JSONObject(trimmed)
    }

    private fun parseExecutionResult(
        result: JSONObject,
        runtime: ColabRuntimeInfo,
        durationMs: Long
    ): ColabExecutionResult {
        val structured = result.optJSONObject("structuredContent")
        var stdout = structured?.optString("stdout").orEmpty()
        var stderr = structured?.optString("stderr").orEmpty()
        var errText = structured?.optString("error")?.takeIf { it.isNotBlank() }

        val textContent = extractTextContent(result)
        if (stdout.isBlank() && textContent.isNotBlank()) {
            // Try parsing JSON-formatted tool text if Colab MCP returned serialized JSON text
            val maybeJson = runCatching { JSONObject(textContent) }.getOrNull()
            if (maybeJson != null) {
                stdout = maybeJson.optString("stdout")
                    .ifBlank { maybeJson.optString("output") }
                    .ifBlank { maybeJson.optString("text") }
                stderr = maybeJson.optString("stderr").ifBlank { stderr }
                errText = maybeJson.optString("error").takeIf { it.isNotBlank() } ?: errText
                val outputsArr = maybeJson.optJSONArray("outputs")
                if (stdout.isBlank() && outputsArr != null) {
                    stdout = collectOutputsArrayText(outputsArr)
                }
            } else {
                stdout = textContent
            }
        }

        val failed = result.optBoolean("isError", false) || !errText.isNullOrBlank()
        return ColabExecutionResult(
            success = !failed,
            stdout = stdout,
            stderr = stderr,
            errorMessage = errText,
            runtimeId = runtime.id,
            runtimeLabel = runtime.label,
            durationMs = durationMs
        )
    }

    private fun collectOutputsArrayText(arr: JSONArray): String = buildString {
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val text = item.optString("text")
                .ifBlank { item.optJSONObject("data")?.optString("text/plain").orEmpty() }
            if (text.isNotBlank()) {
                appendLine(text.trimEnd())
            }
        }
    }.trim()

    private fun parseRuntimes(result: JSONObject): List<ColabRuntimeInfo> {
        val structured = result.optJSONObject("structuredContent")
        val arr = structured?.optJSONArray("runtimes")
            ?: structured?.optJSONArray("items")
            ?: runCatching { JSONObject(extractTextContent(result)).optJSONArray("runtimes") }.getOrNull()

        if (arr != null) {
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("runtime_id")
                        .ifBlank { o.optString("endpoint") }
                        .ifBlank { o.optString("name") }
                        .ifBlank { o.optString("id") }
                    if (id.isNotEmpty()) {
                        val accel = o.optString("accelerator")
                            .ifBlank { o.optString("accelerator_type") }
                            .ifBlank { "CPU" }
                        add(
                            ColabRuntimeInfo(
                                id = id,
                                label = "Colab ${if (accel == "NONE") "CPU" else accel}",
                                accelerator = if (accel == "NONE") "CPU" else accel,
                                state = o.optString("state").ifBlank { "READY" },
                                sessionId = o.optString("session_id").takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
            }
        }

        val singleId = extractRuntimeId(result)
        return if (singleId != null) {
            listOf(ColabRuntimeInfo(id = singleId, label = "Colab Cloud"))
        } else {
            emptyList()
        }
    }

    private fun extractRuntimeId(result: JSONObject): String? {
        val s = result.optJSONObject("structuredContent")
        val fromStructured = s?.optString("runtime_id")?.ifBlank { s.optString("endpoint") }
            ?.ifBlank { s.optString("name") }
            ?.ifBlank { s.optString("id") }
        if (!fromStructured.isNullOrBlank()) return fromStructured

        val text = extractTextContent(result)
        val parsed = runCatching { JSONObject(text) }.getOrNull()
        return parsed?.optString("runtime_id")
            ?.ifBlank { parsed.optString("endpoint") }
            ?.ifBlank { parsed.optString("name") }
            ?.ifBlank { parsed.optString("id") }
            ?.takeIf { it.isNotBlank() }
    }

    private fun extractSessionId(result: JSONObject): String? {
        val s = result.optJSONObject("structuredContent")
        val fromStructured = s?.optString("session_id")?.ifBlank { s.optString("id") }
        if (!fromStructured.isNullOrBlank()) return fromStructured
        val parsed = runCatching { JSONObject(extractTextContent(result)) }.getOrNull()
        return parsed?.optString("session_id")?.ifBlank { parsed.optString("id") }?.takeIf { it.isNotBlank() }
    }

    private fun extractTextContent(result: JSONObject): String {
        val arr = result.optJSONArray("content") ?: return ""
        return buildString {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                if (item.optString("type") == "text") {
                    val txt = item.optString("text")
                    if (txt.isNotBlank()) {
                        if (isNotEmpty()) append('\n')
                        append(txt)
                    }
                }
            }
        }
    }

    private fun validateEndpointUrl(rawUrl: String) {
        val uri = URI(rawUrl)
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase().orEmpty()
        if (allowInsecureLoopbackForTest &&
            scheme == "http" &&
            (host == "127.0.0.1" || host == "localhost" || host == "::1")
        ) {
            return
        }
        require(scheme == "https" && host.isNotEmpty()) {
            "Colab MCP endpoint must use HTTPS."
        }
    }
}
