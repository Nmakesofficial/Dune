package com.example.data

import com.example.model.CustomConnectorItem
import com.example.model.CustomConnectorTool
import com.google.firebase.ai.type.Schema
import org.json.JSONArray
import org.json.JSONObject

/**
 * Exposes user-added HTTPS MCP & REST custom connectors to the shared [ToolRegistry].
 * Lets the model list configured connectors, discover their live tools, and call them.
 * - Responses are wrapped in [UntrustedDataBoundary] so external outputs are strictly data.
 * - Calling a remote tool pauses for user confirmation via [ConnectorConfirmationGate] because
 *   arbitrary third-party MCP/REST endpoints may perform side effects.
 */
object CustomConnectorTools {

    fun createProvider(
        confirmationGate: ConnectorConfirmationGate,
        connectorsProvider: () -> List<CustomConnectorItem>,
        client: CustomConnectorClient = CustomConnectorClient(),
        tokenProvider: (String) -> String? = { id -> CustomConnectorTokenRegistry.getToken(id) },
        onTokenExpired: (String) -> Unit = { id -> CustomConnectorTokenRegistry.markExpired(id) },
        onToolsDiscovered: ((connectorId: String, serverLabel: String, tools: List<CustomConnectorTool>) -> Unit)? = null,
        permissionManager: ConnectorPermissionManager? = null,
        readPermissionRequester: (suspend (ConnectorId, String) -> ConnectorPermissionDecision)? = null
    ): TypedConnectorToolProvider {
        val statusProvider: () -> ConnectorConnectionStatus = {
            if (connectorsProvider().isNotEmpty()) {
                ConnectorConnectionStatus.CONNECTED
            } else {
                ConnectorConnectionStatus.NOT_CONNECTED
            }
        }

        fun findConnector(idOrName: String): CustomConnectorItem? {
            val clean = idOrName.trim()
            if (clean.isEmpty()) return null
            val list = connectorsProvider()
            return list.firstOrNull { it.id.equals(clean, ignoreCase = true) }
                ?: list.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        }

        fun mapError(connectorId: String, code: Int, message: String): ConnectorToolResult = when (code) {
            401 -> {
                onTokenExpired(connectorId)
                ConnectorToolResult.AuthRequired(
                    ConnectorId.CUSTOM_CONNECTORS,
                    "Token for custom connector expired (HTTP 401). Please reconnect.",
                    expired = true
                )
            }
            403 -> ConnectorToolResult.Error(ConnectorErrorCode.PERMISSION_DENIED, message)
            404 -> ConnectorToolResult.Error(ConnectorErrorCode.NOT_FOUND, message)
            429 -> ConnectorToolResult.Error(ConnectorErrorCode.RATE_LIMITED, message)
            0 -> ConnectorToolResult.Error(ConnectorErrorCode.NETWORK_ERROR, message)
            else -> ConnectorToolResult.Error(ConnectorErrorCode.API_ERROR, message)
        }

        val specs = listOf(
            ConnectorToolSpec(
                name = "custom_list_connectors",
                description = "List all user-added custom HTTPS MCP/REST connectors and any already-discovered tools.",
                parameters = emptyMap(),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "custom_connector",
                execute = {
                    val arr = JSONArray()
                    connectorsProvider().forEach { c ->
                        val toolsArr = JSONArray()
                        c.tools.forEach { t ->
                            toolsArr.put(
                                JSONObject()
                                    .put("name", t.name)
                                    .put("description", t.description.take(180))
                                    .put("method", t.httpMethod)
                                    .put("path", t.path)
                                    .put("input_schema", t.inputSchemaJson.take(400))
                            )
                        }
                        arr.put(
                            JSONObject()
                                .put("id", c.id)
                                .put("name", c.name)
                                .put("protocol", c.protocol.id)
                                .put("connected", c.isConnected)
                                .put("server_label", c.serverLabel)
                                .put("tools", toolsArr)
                        )
                    }
                    ConnectorToolResult.Ok(JSONObject().put("count", arr.length()).put("connectors", arr))
                }
            ),
            ConnectorToolSpec(
                name = "custom_discover_tools",
                description = "Probe a custom HTTPS MCP or REST connector to discover its available tools and schemas.",
                parameters = mapOf(
                    "connector" to Schema.string("Custom connector ID or name from custom_list_connectors.")
                ),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "custom_connector",
                execute = { args ->
                    val target = findConnector(args.optString("connector"))
                        ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                            ConnectorErrorCode.NOT_FOUND,
                            "Custom connector not found. Call custom_list_connectors first."
                        )
                    val token = tokenProvider(target.id)
                    when (
                        val res = client.probeAndDiscover(
                            endpointUrl = target.endpointUrl,
                            protocol = target.protocol,
                            authHeaderName = target.authHeaderName,
                            token = token
                        )
                    ) {
                        is ConnectorResult.Success -> {
                            onToolsDiscovered?.invoke(target.id, res.data.serverLabel, res.data.tools)
                            val toolsArr = JSONArray()
                            res.data.tools.forEach { t ->
                                toolsArr.put(
                                    JSONObject()
                                        .put("name", t.name)
                                        .put("description", t.description.take(240))
                                        .put("method", t.httpMethod)
                                        .put("path", t.path)
                                        .put("input_schema", t.inputSchemaJson.take(600))
                                )
                            }
                            ConnectorToolResult.Ok(
                                JSONObject()
                                    .put("connector_id", target.id)
                                    .put("server_label", res.data.serverLabel)
                                    .put("tool_count", toolsArr.length())
                                    .put("tools", toolsArr)
                            )
                        }
                        is ConnectorResult.Error -> mapError(target.id, res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "custom_call_tool",
                description = "Execute a discovered tool on a custom HTTPS MCP/REST connector (requires user confirmation).",
                parameters = mapOf(
                    "connector" to Schema.string("Custom connector ID or name."),
                    "tool_name" to Schema.string("Exact tool name discovered by custom_discover_tools."),
                    "arguments_json" to Schema.string("JSON object string of arguments for the tool.")
                ),
                optionalParameters = listOf("arguments_json"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    val name = args.optString("connector").trim()
                    val tool = args.optString("tool_name").trim()
                    "Run '$tool' on custom connector '$name'" to args.optString("arguments_json").ifBlank { "{}" }.take(400)
                },
                execute = { args ->
                    val target = findConnector(args.optString("connector"))
                        ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                            ConnectorErrorCode.NOT_FOUND,
                            "Custom connector not found."
                        )
                    val toolName = args.optString("tool_name").trim()
                    val toolSpec = target.tools.firstOrNull { it.name.equals(toolName, ignoreCase = true) }
                        ?: return@ConnectorToolSpec ConnectorToolResult.Error(
                            ConnectorErrorCode.NOT_FOUND,
                            "Tool '$toolName' not found on '${target.name}'. Call custom_discover_tools first."
                        )
                    val token = tokenProvider(target.id)
                    when (
                        val res = client.callTool(
                            endpointUrl = target.endpointUrl,
                            protocol = target.protocol,
                            tool = toolSpec,
                            argumentsJson = args.optString("arguments_json", "{}"),
                            authHeaderName = target.authHeaderName,
                            token = token
                        )
                    ) {
                        is ConnectorResult.Success -> {
                            val wrapped = UntrustedDataBoundary.wrap(
                                source = "custom_connector",
                                origin = target.name,
                                content = res.data.outputText
                            )
                            ConnectorToolResult.Ok(
                                JSONObject()
                                    .put("summary", if (res.data.success) "Ran '$toolName' on ${target.name}" else "Tool '$toolName' returned an error")
                                    .put("success", res.data.success)
                                    .put("duration_ms", res.data.durationMs)
                                    .put("output", wrapped)
                            )
                        }
                        is ConnectorResult.Error -> mapError(target.id, res.code, res.message)
                    }
                }
            )
        )
        return TypedConnectorToolProvider(
            connector = ConnectorId.CUSTOM_CONNECTORS,
            statusProvider = statusProvider,
            specs = specs,
            confirmationGate = confirmationGate,
            extraPromptRules = "Call `custom_list_connectors` and `custom_discover_tools` before invoking `custom_call_tool`.",
            permissionManager = permissionManager,
            readPermissionRequester = readPermissionRequester
        )
    }
}
