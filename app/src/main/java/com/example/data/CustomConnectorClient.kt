package com.example.data

import com.example.model.CustomConnectorProtocol
import com.example.model.CustomConnectorRuntime
import com.example.model.CustomConnectorTool
import com.example.security.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Process-memory-only vault for Custom Connector auth tokens / API keys.
 * Tokens are NEVER persisted to disk, saved instance state, or logs.
 * Cleared on disconnect, connector removal, sign-out, and account deletion.
 */
object CustomConnectorTokenRegistry {
    private val tokens = ConcurrentHashMap<String, String>()

    fun putToken(connectorId: String, token: String?) {
        val clean = token?.trim().orEmpty()
        if (clean.isEmpty()) tokens.remove(connectorId) else tokens[connectorId] = clean
    }

    fun getToken(connectorId: String): String? = tokens[connectorId]?.takeIf { it.isNotBlank() }

    fun hasToken(connectorId: String): Boolean = !getToken(connectorId).isNullOrBlank()

    fun removeToken(connectorId: String) {
        tokens.remove(connectorId)
    }

    fun clearAll() {
        tokens.clear()
    }
}

data class CustomConnectorProbeResult(
    val serverLabel: String,
    val tools: List<CustomConnectorTool>,
    val rawPreview: String = ""
)

data class CustomConnectorCallResult(
    val success: Boolean,
    val outputText: String,
    val durationMs: Long
)

/**
 * Universal HTTPS client for user-defined custom connectors built in any language
 * (Node.js, Python, Go, Rust, PHP, etc.) over either:
 *  - MCP Streamable HTTP (JSON-RPC 2.0: initialize, tools/list, tools/call)
 *  - REST / OpenAPI JSON (auto-discovers OpenAPI paths or custom `tools` manifests)
 */
class CustomConnectorClient {

    private val requestId = AtomicLong(1L)

    suspend fun probeAndDiscover(
        endpointUrl: String,
        protocol: CustomConnectorProtocol,
        authHeaderName: String,
        token: String?
    ): ConnectorResult<CustomConnectorProbeResult> = withContext(Dispatchers.IO) {
        val safeUrl = try {
            normalizeAndValidateHttpsUrl(endpointUrl)
        } catch (e: IllegalArgumentException) {
            return@withContext ConnectorResult.Error(e.message ?: "Invalid HTTPS endpoint URL.")
        }
        when (protocol) {
            CustomConnectorProtocol.MCP_JSON_RPC -> probeMcp(safeUrl, authHeaderName, token)
            CustomConnectorProtocol.REST_API -> probeRest(safeUrl, authHeaderName, token)
        }
    }

    suspend fun callTool(
        endpointUrl: String,
        protocol: CustomConnectorProtocol,
        tool: CustomConnectorTool,
        argumentsJson: String,
        authHeaderName: String,
        token: String?
    ): ConnectorResult<CustomConnectorCallResult> = withContext(Dispatchers.IO) {
        val safeBaseUrl = try {
            normalizeAndValidateHttpsUrl(endpointUrl)
        } catch (e: IllegalArgumentException) {
            return@withContext ConnectorResult.Error(e.message ?: "Invalid HTTPS endpoint URL.")
        }
        val argsObj = try {
            val trimmed = argumentsJson.trim()
            if (trimmed.isBlank()) JSONObject() else JSONObject(trimmed)
        } catch (_: Exception) {
            return@withContext ConnectorResult.Error("Arguments must be valid JSON, e.g. {\"query\":\"status\"}.")
        }
        when (protocol) {
            CustomConnectorProtocol.MCP_JSON_RPC -> callMcpTool(safeBaseUrl, tool.name, argsObj, authHeaderName, token)
            CustomConnectorProtocol.REST_API -> callRestTool(safeBaseUrl, tool, argsObj, authHeaderName, token)
        }
    }

    private fun probeMcp(
        safeUrl: String,
        authHeaderName: String,
        token: String?
    ): ConnectorResult<CustomConnectorProbeResult> {
        return try {
            val initParams = JSONObject()
                .put("protocolVersion", MCP_PROTOCOL_VERSION)
                .put("capabilities", JSONObject())
                .put("clientInfo", JSONObject().put("name", "Dune").put("version", "1.0.0"))
            val initResp = sendMcpRpc(safeUrl, "initialize", initParams, authHeaderName, token, notification = false)
            val serverInfo = initResp.optJSONObject("result")?.optJSONObject("serverInfo")
            val serverName = serverInfo?.optString("name")?.takeIf { it.isNotBlank() } ?: "Custom MCP"
            val serverVer = serverInfo?.optString("version")?.takeIf { it.isNotBlank() }.orEmpty()
            val serverLabel = listOf(serverName, serverVer).filter { it.isNotBlank() }.joinToString(" v")

            runCatching {
                sendMcpRpc(safeUrl, "notifications/initialized", JSONObject(), authHeaderName, token, notification = true)
            }

            val listResp = sendMcpRpc(safeUrl, "tools/list", JSONObject(), authHeaderName, token, notification = false)
            val arr = listResp.optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()
            val tools = ArrayList<CustomConnectorTool>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim()
                if (name.isBlank()) continue
                tools.add(
                    CustomConnectorTool(
                        name = name,
                        description = o.optString("description").trim(),
                        inputSchemaJson = o.optJSONObject("inputSchema")?.toString() ?: "{}"
                    )
                )
            }
            ConnectorResult.Success(CustomConnectorProbeResult(serverLabel = serverLabel, tools = tools))
        } catch (e: Exception) {
            AppLog.w(TAG, "probeMcp error: ${e.javaClass.simpleName}")
            ConnectorResult.Error(e.message?.take(200) ?: "Failed to connect to MCP endpoint.")
        }
    }

    private fun callMcpTool(
        safeUrl: String,
        toolName: String,
        argsObj: JSONObject,
        authHeaderName: String,
        token: String?
    ): ConnectorResult<CustomConnectorCallResult> {
        val started = System.currentTimeMillis()
        return try {
            val params = JSONObject()
                .put("name", toolName)
                .put("arguments", argsObj)
            val resp = sendMcpRpc(safeUrl, "tools/call", params, authHeaderName, token, notification = false)
            val duration = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            val rpcErr = resp.optJSONObject("error")
            if (rpcErr != null) {
                return ConnectorResult.Success(
                    CustomConnectorCallResult(
                        success = false,
                        outputText = rpcErr.optString("message").ifBlank { rpcErr.toString() },
                        durationMs = duration
                    )
                )
            }
            val result = resp.optJSONObject("result")
            val isErr = result?.optBoolean("isError", false) ?: false
            val text = extractMcpOutputText(result ?: resp)
            ConnectorResult.Success(
                CustomConnectorCallResult(success = !isErr, outputText = text, durationMs = duration)
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "callMcpTool error: ${e.javaClass.simpleName}")
            ConnectorResult.Error(e.message?.take(200) ?: "Tool execution failed.")
        }
    }

    private fun sendMcpRpc(
        safeUrl: String,
        method: String,
        params: JSONObject,
        authHeaderName: String,
        token: String?,
        notification: Boolean
    ): JSONObject {
        val conn = openSafeHttps(safeUrl, "POST")
        try {
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.setRequestProperty("Accept", "application/json, text/event-stream")
            applyAuthHeader(conn, authHeaderName, token)
            conn.doOutput = true
            val payload = JSONObject()
                .put("jsonrpc", "2.0")
                .put("method", method)
                .put("params", params)
            if (!notification) payload.put("id", requestId.getAndIncrement())
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val raw = readBoundedBody(conn)
            if (code !in 200..299) {
                throw IllegalStateException("Endpoint returned HTTP $code.")
            }
            if (notification && raw.isBlank()) return JSONObject()
            val jsonStr = unwrapSseIfNeeded(raw)
            return JSONObject(jsonStr.ifBlank { "{}" })
        } finally {
            conn.disconnect()
        }
    }

    private fun probeRest(
        safeUrl: String,
        authHeaderName: String,
        token: String?
    ): ConnectorResult<CustomConnectorProbeResult> {
        val conn = openSafeHttps(safeUrl, "GET")
        return try {
            applyAuthHeader(conn, authHeaderName, token)
            val code = conn.responseCode
            val body = readBoundedBody(conn)
            if (code !in 200..299) {
                return ConnectorResult.Error("REST endpoint returned HTTP $code.", code)
            }
            val parsedTools = mutableListOf<CustomConnectorTool>()
            var serverLabel = "REST API (HTTP $code)"
            runCatching {
                val obj = JSONObject(body)
                val info = obj.optJSONObject("info")
                if (info != null) {
                    val title = info.optString("title").ifBlank { "OpenAPI" }
                    val ver = info.optString("version")
                    serverLabel = listOf(title, ver).filter { it.isNotBlank() }.joinToString(" v")
                } else if (obj.has("name")) {
                    serverLabel = obj.optString("name").take(60)
                }
                // Support Dune-style tool manifest `{ "tools": [ { "name": "...", "method": "POST", "path": "/..." } ] }`
                val toolsArr = obj.optJSONArray("tools")
                if (toolsArr != null) {
                    for (i in 0 until toolsArr.length().coerceAtMost(25)) {
                        val t = toolsArr.optJSONObject(i) ?: continue
                        val name = t.optString("name").trim()
                        if (name.isBlank()) continue
                        parsedTools.add(
                            CustomConnectorTool(
                                name = name,
                                description = t.optString("description"),
                                httpMethod = t.optString("method").uppercase().ifBlank { "POST" },
                                path = t.optString("path").ifBlank { "/$name" }
                            )
                        )
                    }
                }
                // Support standard OpenAPI `paths`
                val pathsObj = obj.optJSONObject("paths")
                if (parsedTools.isEmpty() && pathsObj != null) {
                    val keys = pathsObj.keys()
                    while (keys.hasNext() && parsedTools.size < 25) {
                        val path = keys.next()
                        val item = pathsObj.optJSONObject(path) ?: continue
                        val method = listOf("get", "post", "put", "patch", "delete")
                            .firstOrNull { item.has(it) } ?: continue
                        val op = item.optJSONObject(method)
                        val opName = op?.optString("operationId")?.takeIf { it.isNotBlank() }
                            ?: "${method.uppercase()} $path"
                        val summary = op?.optString("summary").orEmpty()
                        parsedTools.add(
                            CustomConnectorTool(
                                name = opName,
                                description = summary,
                                httpMethod = method.uppercase(),
                                path = path
                            )
                        )
                    }
                }
            }
            if (parsedTools.isEmpty()) {
                parsedTools.add(
                    CustomConnectorTool(
                        name = "request",
                        description = "Send a GET or POST JSON request to this endpoint",
                        httpMethod = "GET",
                        path = ""
                    )
                )
            }
            ConnectorResult.Success(
                CustomConnectorProbeResult(
                    serverLabel = serverLabel,
                    tools = parsedTools,
                    rawPreview = body.take(400)
                )
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "probeRest error: ${e.javaClass.simpleName}")
            ConnectorResult.Error(e.message?.take(200) ?: "Could not reach REST endpoint.")
        } finally {
            conn.disconnect()
        }
    }

    private fun callRestTool(
        safeBaseUrl: String,
        tool: CustomConnectorTool,
        argsObj: JSONObject,
        authHeaderName: String,
        token: String?
    ): ConnectorResult<CustomConnectorCallResult> {
        val started = System.currentTimeMillis()
        val targetUrl = try {
            val baseUri = URI(safeBaseUrl)
            val resolved = if (tool.path.isBlank()) {
                safeBaseUrl
            } else {
                val origin = "https://${baseUri.host}" + if (baseUri.port > 0) ":${baseUri.port}" else ""
                val cleanPath = if (tool.path.startsWith("/")) tool.path else "/${tool.path}"
                origin + cleanPath
            }
            normalizeAndValidateHttpsUrl(resolved)
        } catch (e: Exception) {
            return ConnectorResult.Error("Invalid tool path URL.")
        }
        val method = tool.httpMethod.uppercase().takeIf { it in setOf("GET", "POST", "PUT", "PATCH", "DELETE") } ?: "POST"
        val conn = openSafeHttps(targetUrl, method)
        return try {
            applyAuthHeader(conn, authHeaderName, token)
            if (method != "GET" && method != "DELETE") {
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                conn.doOutput = true
                conn.outputStream.use { it.write(argsObj.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val raw = readBoundedBody(conn)
            val duration = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            ConnectorResult.Success(
                CustomConnectorCallResult(
                    success = code in 200..299,
                    outputText = "HTTP $code\n${raw.take(4000)}",
                    durationMs = duration
                )
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "callRestTool error: ${e.javaClass.simpleName}")
            ConnectorResult.Error(e.message?.take(200) ?: "REST request failed.")
        } finally {
            conn.disconnect()
        }
    }

    private fun extractMcpOutputText(result: JSONObject): String {
        val contentArr = result.optJSONArray("content")
        if (contentArr != null && contentArr.length() > 0) {
            val parts = mutableListOf<String>()
            for (i in 0 until contentArr.length()) {
                val item = contentArr.optJSONObject(i) ?: continue
                val txt = item.optString("text")
                if (txt.isNotBlank()) parts += txt
            }
            if (parts.isNotEmpty()) return parts.joinToString("\n").take(4000)
        }
        return result.toString(2).take(4000)
    }

    private fun unwrapSseIfNeeded(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{")) return trimmed
        val dataLine = trimmed.lineSequence()
            .firstOrNull { it.startsWith("data:") }
            ?.removePrefix("data:")
            ?.trim()
        return dataLine ?: trimmed
    }

    private fun applyAuthHeader(conn: HttpURLConnection, headerName: String, token: String?) {
        val cleanToken = token?.trim().orEmpty()
        if (cleanToken.isBlank()) return
        val safeHeader = headerName.trim().takeIf { HEADER_NAME_REGEX.matches(it) } ?: "Authorization"
        val value = if (safeHeader.equals("Authorization", ignoreCase = true) && !cleanToken.contains(' ')) {
            "Bearer $cleanToken"
        } else {
            cleanToken
        }
        conn.setRequestProperty(safeHeader, value)
    }

    private fun openSafeHttps(urlStr: String, method: String): HttpURLConnection {
<<<<<<< HEAD
=======
        // Always called from Dispatchers.IO: resolve + verify all addresses right before connecting.
        OutboundUrlGuard.assertPublicHost(java.net.URI(urlStr).host.orEmpty())
>>>>>>> 953ed56 (Update project with latest changes)
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = false
        conn.requestMethod = method
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "DuneAndroidApp/1.0")
        return conn
    }

    private fun readBoundedBody(conn: HttpURLConnection): String {
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        if (stream == null) return ""
        val sb = StringBuilder()
        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            val buf = CharArray(4096)
            while (sb.length < MAX_RESPONSE_CHARS) {
                val n = reader.read(buf)
                if (n <= 0) break
                val take = minOf(n, MAX_RESPONSE_CHARS - sb.length)
                sb.append(buf, 0, take)
            }
        }
        return sb.toString()
    }

    companion object {
        private const val TAG = "CustomConnectorClient"
        private const val MCP_PROTOCOL_VERSION = "2024-11-05"
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val READ_TIMEOUT_MS = 40_000
        private const val MAX_RESPONSE_CHARS = 250_000
        private val HEADER_NAME_REGEX = Regex("^[A-Za-z0-9-]{2,40}$")

        fun normalizeAndValidateHttpsUrl(raw: String): String {
            val trimmed = raw.trim()
            val withScheme = if (trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true)
            ) trimmed else "https://$trimmed"
            val uri = try {
                URI(withScheme)
            } catch (_: Exception) {
                throw IllegalArgumentException("Enter a valid HTTPS URL (e.g. https://api.yoursite.com/mcp).")
            }
            if (!uri.scheme.equals("https", ignoreCase = true)) {
                throw IllegalArgumentException("Only HTTPS endpoints are allowed for custom connectors.")
            }
            val host = uri.host?.lowercase()?.trim()
                ?: throw IllegalArgumentException("Endpoint URL must include a valid domain name.")
<<<<<<< HEAD
            if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
                throw IllegalArgumentException("Localhost and internal network hosts are blocked for safety.")
            }
            // Block literal private / loopback / link-local IP addresses
            val addr = runCatching {
                if (host.matches(Regex("^[0-9.]+$")) || host.contains(":")) InetAddress.getByName(host) else null
            }.getOrNull()
            if (addr != null && (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress)) {
                throw IllegalArgumentException("Private or loopback IP addresses are blocked for safety.")
=======
            if (OutboundUrlGuard.isForbiddenHostLiteral(host)) {
                throw IllegalArgumentException("Localhost, internal and private network hosts are blocked for safety.")
>>>>>>> 953ed56 (Update project with latest changes)
            }
            return uri.toASCIIString()
        }
    }
}

/**
 * Generates clean, copy-ready MCP / REST starter server snippets for any language so users can
 * immediately connect their own app or website to Dune.
 */
object CustomConnectorTemplateBuilder {

    fun starterSnippet(runtime: CustomConnectorRuntime): String = when (runtime) {
        CustomConnectorRuntime.NODE_JS -> """
// Node.js (Express) MCP connector for Dune — deploy over HTTPS
import express from "express";
const app = express();
app.use(express.json());
const TOKEN = process.env.DUNE_CONNECTOR_TOKEN || "";

app.post("/mcp", (req, res) => {
  if (TOKEN && req.headers.authorization !== `Bearer ${'$'}{TOKEN}`) {
    return res.status(401).json({ error: "Unauthorized" });
  }
  const { id, method, params } = req.body || {};
  if (method === "initialize") {
    return res.json({ jsonrpc: "2.0", id, result: { protocolVersion: "2024-11-05", serverInfo: { name: "My Node App", version: "1.0" }, capabilities: { tools: {} } } });
  }
  if (method === "tools/list") {
    return res.json({ jsonrpc: "2.0", id, result: { tools: [{ name: "get_status", description: "Check app health", inputSchema: { type: "object", properties: {} } }] } });
  }
  if (method === "tools/call" && params?.name === "get_status") {
    return res.json({ jsonrpc: "2.0", id, result: { content: [{ type: "text", text: JSON.stringify({ ok: true, runtime: "node" }) }] } });
  }
  return res.json({ jsonrpc: "2.0", id, error: { code: -32601, message: "Unknown method" } });
});
app.listen(process.env.PORT || 3000);
""".trimIndent()

        CustomConnectorRuntime.PYTHON -> """
# Python (FastAPI) MCP connector for Dune — deploy over HTTPS
import os
from fastapi import FastAPI, Request, HTTPException

app = FastAPI()
TOKEN = os.environ.get("DUNE_CONNECTOR_TOKEN", "")

@app.post("/mcp")
async def mcp(req: Request):
    if TOKEN and req.headers.get("authorization") != f"Bearer {TOKEN}":
        raise HTTPException(status_code=401, detail="Unauthorized")
    body = await req.json()
    rid, method, params = body.get("id"), body.get("method"), body.get("params") or {}
    if method == "initialize":
        return {"jsonrpc": "2.0", "id": rid, "result": {"protocolVersion": "2024-11-05", "serverInfo": {"name": "My Python App", "version": "1.0"}, "capabilities": {"tools": {}}}}
    if method == "tools/list":
        return {"jsonrpc": "2.0", "id": rid, "result": {"tools": [{"name": "get_status", "description": "Check app health", "inputSchema": {"type": "object", "properties": {}}}]}}
    if method == "tools/call" and params.get("name") == "get_status":
        return {"jsonrpc": "2.0", "id": rid, "result": {"content": [{"type": "text", "text": '{"ok": true, "runtime": "python"}'}]}}
    return {"jsonrpc": "2.0", "id": rid, "error": {"code": -32601, "message": "Unknown method"}}
""".trimIndent()

        CustomConnectorRuntime.GO -> """
// Go (net/http) MCP connector for Dune — deploy over HTTPS
package main
import ("encoding/json"; "net/http"; "os")
func main() {
    token := os.Getenv("DUNE_CONNECTOR_TOKEN")
    http.HandleFunc("/mcp", func(w http.ResponseWriter, r *http.Request) {
        if token != "" && r.Header.Get("Authorization") != "Bearer "+token { http.Error(w, "Unauthorized", 401); return }
        var req map[string]any; _ = json.NewDecoder(r.Body).Decode(&req)
        w.Header().Set("Content-Type", "application/json")
        switch req["method"] {
        case "initialize": _ = json.NewEncoder(w).Encode(map[string]any{"jsonrpc": "2.0", "id": req["id"], "result": map[string]any{"protocolVersion": "2024-11-05", "serverInfo": map[string]any{"name": "My Go App", "version": "1.0"}}})
        case "tools/list": _ = json.NewEncoder(w).Encode(map[string]any{"jsonrpc": "2.0", "id": req["id"], "result": map[string]any{"tools": []map[string]any{{"name": "get_status", "description": "Check app health"}}}})
        default: _ = json.NewEncoder(w).Encode(map[string]any{"jsonrpc": "2.0", "id": req["id"], "result": map[string]any{"content": []map[string]any{{"type": "text", "text": `{"ok":true,"runtime":"go"}`}}}})
        }
    })
    _ = http.ListenAndServe(":8080", nil)
}
""".trimIndent()

        else -> """
// Expose an HTTPS /mcp (JSON-RPC 2.0) or REST /openapi.json endpoint in ${runtime.label}
// Required MCP methods: initialize, tools/list, tools/call
// Protect with: Authorization: Bearer <your-token> (stored in Dune memory only)
{
  "jsonrpc": "2.0",
  "id": 1,
  "result": {
    "tools": [
      { "name": "get_status", "description": "Return app status JSON" }
    ]
  }
}
""".trimIndent()
    }

    fun buildAiProjectPrompt(runtime: CustomConnectorRuntime, isArabic: Boolean): String =
        if (isArabic) {
            "ابنِ مشروع خادم مخصص كامل بلغة ${runtime.label} يتضمن نقطة نهاية HTTPS /mcp (بروتوكول JSON-RPC 2.0: initialize و tools/list و tools/call) مع مصادقة Bearer Token من متغير بيئة، ونقطة /health، وملف README يوضح كيفية النشر والربط مع Dune."
        } else {
            "Build a complete ${runtime.label} custom connector server project exposing an HTTPS /mcp endpoint (JSON-RPC 2.0: initialize, tools/list, tools/call) protected by a Bearer token environment variable, plus /health and deployment instructions in README so I can connect it directly to Dune."
        }
}
