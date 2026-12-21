package com.example.data

import com.example.model.WebsiteMcpTool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * In-memory registry for Website MCP Bearer tokens.
 * Tokens are scoped strictly to the current app process and cleared on sign-out or removal.
 */
object WebsiteMcpTokenRegistry {
    private val tokens = ConcurrentHashMap<String, String>()

    fun putToken(siteId: String, token: String?) {
        val clean = token?.trim().orEmpty()
        if (clean.isEmpty()) {
            tokens.remove(siteId)
        } else {
            tokens[siteId] = clean
        }
    }

    fun getToken(siteId: String): String? = tokens[siteId]?.takeIf { it.isNotBlank() }

    fun hasToken(siteId: String): Boolean = !getToken(siteId).isNullOrBlank()

    fun removeToken(siteId: String) {
        tokens.remove(siteId)
    }

    fun clearAll() {
        tokens.clear()
    }
}

data class WebsiteMcpConnectResult(
    val serverName: String,
    val serverVersion: String,
    val sessionId: String?,
    val tools: List<WebsiteMcpTool>
)

data class WebsiteMcpToolCallResult(
    val success: Boolean,
    val outputText: String,
    val durationMs: Long
)

/**
 * Streamable HTTP JSON-RPC 2.0 client for connecting to and managing user-owned websites
 * that expose an MCP endpoint (e.g. Cloudflare Workers built by Dune's Website + MCP Builder).
 */
class WebsiteMcpClient(
    private val allowInsecureLoopbackForTest: Boolean = false
) {
    companion object {
        private const val PROTOCOL_VERSION = "2024-11-05"
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val READ_TIMEOUT_MS = 45_000
        private const val MAX_RESPONSE_CHARS = 250_000
<<<<<<< HEAD
=======
        private const val MAX_SCHEMA_CHARS = 8_000
        private val DESTRUCTIVE_NAME =
            Regex("(delete|remove|drop|destroy|purge|wipe|erase|truncate)", RegexOption.IGNORE_CASE)
>>>>>>> 953ed56 (Update project with latest changes)
    }

    private val requestIdGen = AtomicLong(1L)
    private val sessionIds = ConcurrentHashMap<String, String>()

    suspend fun connectAndListTools(
        endpointUrl: String,
        bearerToken: String? = null
    ): WebsiteMcpConnectResult {
        val normalized = normalizeAndValidateUrl(endpointUrl)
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
        val initResponse = sendRpc(
            endpointUrl = normalized,
            bearerToken = bearerToken,
            method = "initialize",
            params = initParams,
            isNotification = false
        )
        val initResult = initResponse.optJSONObject("result") ?: JSONObject()
        val serverInfo = initResult.optJSONObject("serverInfo")
        val serverName = serverInfo?.optString("name")?.takeIf { it.isNotBlank() } ?: "Website MCP"
        val serverVersion = serverInfo?.optString("version")?.takeIf { it.isNotBlank() } ?: "1.0"

        runCatching {
            sendRpc(
                endpointUrl = normalized,
                bearerToken = bearerToken,
                method = "notifications/initialized",
                params = JSONObject(),
                isNotification = true
            )
        }

        val listResponse = sendRpc(
            endpointUrl = normalized,
            bearerToken = bearerToken,
            method = "tools/list",
            params = JSONObject(),
            isNotification = false
        )
        val toolsArr = listResponse.optJSONObject("result")?.optJSONArray("tools")
        val tools = buildList {
            if (toolsArr != null) {
                for (i in 0 until toolsArr.length()) {
                    val item = toolsArr.optJSONObject(i) ?: continue
                    val name = item.optString("name").trim()
                    if (name.isEmpty()) continue
                    val props = item.optJSONObject("inputSchema")?.optJSONObject("properties")
                    val paramNames = buildList {
                        props?.keys()?.forEach { add(it) }
                    }
<<<<<<< HEAD
=======
                    val schemaJson = item.optJSONObject("inputSchema")?.toString().orEmpty()
                        .takeIf { it.length <= MAX_SCHEMA_CHARS }.orEmpty()
                    val destructive = item.optJSONObject("annotations")?.optBoolean("destructiveHint", false) == true ||
                        DESTRUCTIVE_NAME.containsMatchIn(name)
>>>>>>> 953ed56 (Update project with latest changes)
                    add(
                        WebsiteMcpTool(
                            name = name,
                            description = item.optString("description").trim(),
<<<<<<< HEAD
                            parameterNames = paramNames
=======
                            parameterNames = paramNames,
                            inputSchemaJson = schemaJson,
                            isDestructive = destructive
>>>>>>> 953ed56 (Update project with latest changes)
                        )
                    )
                }
            }
        }
        return WebsiteMcpConnectResult(
            serverName = serverName,
            serverVersion = serverVersion,
            sessionId = sessionIds[normalized],
            tools = tools
        )
    }

    suspend fun callTool(
        endpointUrl: String,
        toolName: String,
        arguments: JSONObject,
        bearerToken: String? = null
    ): WebsiteMcpToolCallResult {
        val normalized = normalizeAndValidateUrl(endpointUrl)
        val cleanTool = toolName.trim()
        require(cleanTool.isNotEmpty()) { "Tool name cannot be blank." }
        val started = System.currentTimeMillis()
        val params = JSONObject().apply {
            put("name", cleanTool)
            put("arguments", arguments)
        }
        val response = try {
            sendRpc(
                endpointUrl = normalized,
                bearerToken = bearerToken,
                method = "tools/call",
                params = params,
                isNotification = false
            )
        } catch (e: SessionExpiredException) {
            sessionIds.remove(normalized)
            connectAndListTools(normalized, bearerToken)
            sendRpc(
                endpointUrl = normalized,
                bearerToken = bearerToken,
                method = "tools/call",
                params = params,
                isNotification = false
            )
        }
        val result = response.optJSONObject("result") ?: response
        val isError = result.optBoolean("isError", false)
        val output = extractOutputText(result)
        return WebsiteMcpToolCallResult(
            success = !isError,
            outputText = output.ifBlank { if (isError) "Tool reported an error." else "(Completed)" },
            durationMs = (System.currentTimeMillis() - started).coerceAtLeast(1L)
        )
    }

    fun normalizeAndValidateUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        require(trimmed.isNotEmpty()) { "MCP endpoint URL is required." }
        val uri = URI(trimmed)
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        require(host.isNotEmpty()) { "Invalid MCP endpoint host." }

        if (allowInsecureLoopbackForTest &&
            scheme == "http" &&
            (host == "127.0.0.1" || host == "localhost" || host == "::1")
        ) {
            return trimmed.trimEnd('/')
        }

        require(scheme == "https") {
            "Website MCP endpoint must use HTTPS."
        }
        require(uri.userInfo.isNullOrEmpty()) {
            "MCP URL must not embed credentials."
        }
<<<<<<< HEAD
        require(!isBlockedPrivateHost(host)) {
=======
        require(!OutboundUrlGuard.isForbiddenHostLiteral(host)) {
>>>>>>> 953ed56 (Update project with latest changes)
            "Private, local, and link-local addresses are not allowed for Website MCP."
        }
        return trimmed.trimEnd('/')
    }

<<<<<<< HEAD
    private fun isBlockedPrivateHost(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) return true
        // Fast literal check before resolving numeric IPs (avoid blocking normal public domains via DNS delay)
        val ipv4 = host.split('.')
        if (ipv4.size == 4 && ipv4.all { it.toIntOrNull() in 0..255 }) {
            val a = ipv4[0].toInt()
            val b = ipv4[1].toInt()
            return a == 10 ||
                a == 127 ||
                a == 0 ||
                (a == 169 && b == 254) ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168)
        }
        if (host.contains(':')) {
            val stripped = host.trim('[', ']')
            val addr = runCatching { InetAddress.getByName(stripped) }.getOrNull() ?: return true
            return addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress
        }
        return false
    }

=======
>>>>>>> 953ed56 (Update project with latest changes)
    private class SessionExpiredException(message: String) : IOException(message)

    private suspend fun sendRpc(
        endpointUrl: String,
        bearerToken: String?,
        method: String,
        params: JSONObject,
        isNotification: Boolean
    ): JSONObject = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            if (!isNotification) {
                put("id", requestIdGen.getAndIncrement())
            }
            put("method", method)
            put("params", params)
        }.toString().toByteArray(Charsets.UTF_8)

<<<<<<< HEAD
=======
        // Resolve + verify every address right before connecting (blocks DNS rebinding to private ranges).
        val targetUri = URI(endpointUrl)
        val isTestLoopback = allowInsecureLoopbackForTest && targetUri.scheme.equals("http", ignoreCase = true) &&
            targetUri.host.orEmpty().lowercase() in setOf("127.0.0.1", "localhost", "::1")
        if (!isTestLoopback) OutboundUrlGuard.assertPublicHost(targetUri.host.orEmpty())

>>>>>>> 953ed56 (Update project with latest changes)
        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            doOutput = true
            setFixedLengthStreamingMode(payload.size)
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json, text/event-stream")
            bearerToken?.trim()?.takeIf { it.isNotEmpty() }?.let { token ->
                setRequestProperty("Authorization", "Bearer $token")
            }
            sessionIds[endpointUrl]?.takeIf { it.isNotBlank() }?.let { sid ->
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
                ?.let { sessionIds[endpointUrl] = it }

            val status = conn.responseCode
            val contentType = conn.contentType.orEmpty()
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val rawBody = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val buf = CharArray(4096)
                val sb = StringBuilder()
                while (sb.length < MAX_RESPONSE_CHARS) {
                    val read = reader.read(buf)
                    if (read <= 0) break
                    sb.append(buf, 0, minOf(read, MAX_RESPONSE_CHARS - sb.length))
                }
                sb.toString()
            }.orEmpty()

            if (status == 404 || status == 410) {
                throw SessionExpiredException("Website MCP session expired ($status).")
            }
            if (status == 401 || status == 403) {
                throw IOException("Authentication required ($status). Check your MCP Bearer token.")
            }
            if (status !in 200..299) {
                throw IOException("Website MCP HTTP $status: ${rawBody.take(220)}")
            }
            if (isNotification || rawBody.isBlank()) {
                return@withContext JSONObject()
            }

            val jsonObj = parsePayload(rawBody, contentType)
            jsonObj.optJSONObject("error")?.let { err ->
                val code = err.optInt("code", -1)
                val msg = err.optString("message").ifBlank { "MCP error ($code)" }
                if (code == -32001 || msg.contains("session", ignoreCase = true)) {
                    throw SessionExpiredException(msg)
                }
                throw IOException(msg)
            }
            jsonObj
        } finally {
            conn.disconnect()
        }
    }

    internal fun parsePayload(rawBody: String, contentType: String): JSONObject {
        val trimmed = rawBody.trim()
        if (contentType.contains("text/event-stream", ignoreCase = true) ||
            trimmed.startsWith("event:") ||
            trimmed.startsWith("data:")
        ) {
            val events = mutableListOf<String>()
            val current = StringBuilder()
            rawBody.lineSequence().forEach { line ->
                when {
                    line.startsWith("data:") -> {
                        if (current.isNotEmpty()) current.append('\n')
                        current.append(line.removePrefix("data:").trimStart())
                    }
                    line.isBlank() && current.isNotEmpty() -> {
                        events += current.toString()
                        current.clear()
                    }
                }
            }
            if (current.isNotEmpty()) events += current.toString()
            for (candidate in events.asReversed()) {
                val parsed = runCatching { JSONObject(candidate) }.getOrNull() ?: continue
                if (parsed.has("result") || parsed.has("error")) return parsed
            }
            events.lastOrNull()?.let { return JSONObject(it) }
        }
        return JSONObject(trimmed)
    }

    private fun extractOutputText(result: JSONObject): String {
        val arr = result.optJSONArray("content")
        val contentText = buildString {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val txt = item.optString("text")
                    if (txt.isNotBlank()) {
                        if (isNotEmpty()) append('\n')
                        append(txt)
                    }
                }
            }
        }
        if (contentText.isNotBlank()) return contentText
        val structured = result.optJSONObject("structuredContent")
        return structured?.toString(2).orEmpty()
    }
}
