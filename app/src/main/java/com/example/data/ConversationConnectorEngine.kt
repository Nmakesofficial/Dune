package com.example.data

import com.example.model.WorkspaceConnector
import org.json.JSONObject

/**
 * Reusable in-conversation connector execution architecture connecting Dune's existing
 * service clients, OAuth managers, permission store, and confirmation gate without
 * rewriting the chat system whenever a new connector is added.
 */

typealias ActionConfirmationManager = ConnectorConfirmationGate

sealed interface ToolExecutionResult {
    data class Succeeded(
        val connector: ConnectorId,
        val toolName: String,
        val rawPayload: String
    ) : ToolExecutionResult

    data class DisabledInConversation(
        val connector: ConnectorId,
        val message: String
    ) : ToolExecutionResult

    data class AuthRequired(
        val connector: ConnectorId,
        val expired: Boolean,
        val message: String
    ) : ToolExecutionResult

    data class ConfirmationRequired(
        val connector: ConnectorId,
        val actionId: String,
        val summary: String,
        val preview: String,
        val rawPayload: String
    ) : ToolExecutionResult

    data class PermissionDenied(
        val connector: ConnectorId,
        val message: String
    ) : ToolExecutionResult

    data class Failed(
        val connector: ConnectorId,
        val errorCode: String,
        val message: String,
        val rawPayload: String
    ) : ToolExecutionResult
}

/** Registry mapping canonical [ConnectorId] entries to live [TypedConnectorToolProvider] instances. */
class ConnectorRegistry(providers: List<TypedConnectorToolProvider> = emptyList()) {
    private val byId = LinkedHashMap<ConnectorId, TypedConnectorToolProvider>()

    init {
        providers.forEach { register(it) }
    }

    fun register(provider: TypedConnectorToolProvider) {
        byId[provider.connector] = provider
    }

    fun get(connector: ConnectorId): TypedConnectorToolProvider? = byId[connector]

    fun all(): List<TypedConnectorToolProvider> = byId.values.toList()

    fun findByToolName(toolName: String): TypedConnectorToolProvider? =
        byId.values.firstOrNull { toolName in it.toolNames }
}

/** Unified facade over Google Workspace OAuth scopes, invalidation, and disconnect revocation. */
object OAuthManager {
    fun getAccessToken(scope: WorkspaceAuthScope): String? = when (scope) {
        WorkspaceAuthScope.DRIVE_AND_COLAB -> GoogleWorkspaceAuthManager.getValidCachedToken()
        WorkspaceAuthScope.DRIVE_ONLY -> GoogleWorkspaceAuthManager.getValidCachedDriveToken()
        WorkspaceAuthScope.COLAB_ONLY -> GoogleWorkspaceAuthManager.getValidCachedColabToken()
        WorkspaceAuthScope.TASKS -> GoogleWorkspaceAuthManager.getValidCachedTaskToken()
    }

    fun isScopeExpired(scope: WorkspaceAuthScope): Boolean =
        GoogleWorkspaceAuthManager.isScopeExpired(scope)

    fun invalidate(scope: WorkspaceAuthScope) {
        GoogleWorkspaceAuthManager.invalidateScope(scope)
    }

    fun revokeAllWorkspaceTokens() {
        GoogleWorkspaceAuthManager.clearCachedToken(clearVault = true)
    }
}

/** Tracks account connection state independently from per-conversation toggle switches. */
class ConnectorAccountManager(
    private val statusProvider: () -> Map<ConnectorId, ConnectorConnectionStatus>
) {
    fun statuses(): Map<ConnectorId, ConnectorConnectionStatus> = statusProvider()

    fun statusOf(connector: ConnectorId): ConnectorConnectionStatus =
        statusProvider()[connector] ?: ConnectorConnectionStatus.NOT_CONNECTED

    fun isConnected(connector: ConnectorId): Boolean =
        statusOf(connector) == ConnectorConnectionStatus.CONNECTED

    fun disconnect(connector: ConnectorId) {
        when (connector) {
            ConnectorId.GITHUB -> ExternalConnectorCredentials.clearGitHub()
            ConnectorId.FIREBASE -> ExternalConnectorCredentials.clearFirebase()
            ConnectorId.GMAIL,
            ConnectorId.GOOGLE_DOCS,
            ConnectorId.GOOGLE_SHEETS,
            ConnectorId.GOOGLE_DRIVE,
            ConnectorId.COLAB_MCP -> OAuthManager.revokeAllWorkspaceTokens()
            ConnectorId.MAPS -> ExternalConnectorCredentials.clearGoogleMapsKey()
            ConnectorId.WEBSITE_MCP -> WebsiteMcpTokenRegistry.clearAll()
            ConnectorId.CUSTOM_CONNECTORS -> Unit
        }
    }
}

/**
 * Separates per-conversation tool activation (`activeConnectorIds`) from account connection state.
 * Disabling a connector inside a conversation hides its tools for that conversation ONLY and
 * never disconnects the user's account or revokes stored tokens.
 */
class ConversationToolManager(
    private val accountManager: ConnectorAccountManager
) {
    fun isEnabledInConversation(
        connector: ConnectorId,
        activeConnectorIds: Set<String>
    ): Boolean = when (connector) {
        // Maps & device location work automatically in fresh conversations unless explicitly removed
        // when the user is actively managing connectors; all account-backed services require explicit enablement.
        ConnectorId.MAPS -> true
        ConnectorId.CUSTOM_CONNECTORS -> accountManager.isConnected(connector) &&
            (CUSTOM_CONVERSATION_KEY in activeConnectorIds || activeConnectorIds.isEmpty())
        else -> {
            val wsId = workspaceIdFor(connector)
            wsId != null && wsId in activeConnectorIds
        }
    }

    fun filterProvidersForConversation(
        registry: ConnectorRegistry,
        activeConnectorIds: Set<String>
    ): List<TypedConnectorToolProvider> = registry.all().filter { provider ->
        isEnabledInConversation(provider.connector, activeConnectorIds) &&
            accountManager.isConnected(provider.connector)
    }

    fun disabledButConnected(activeConnectorIds: Set<String>): List<ConnectorId> =
        accountManager.statuses()
            .filter { (id, status) ->
                status == ConnectorConnectionStatus.CONNECTED &&
                    !isEnabledInConversation(id, activeConnectorIds) &&
                    id != ConnectorId.MAPS &&
                    id != ConnectorId.CUSTOM_CONNECTORS
            }
            .keys
            .toList()

    companion object {
        const val CUSTOM_CONVERSATION_KEY = "custom_connectors"

        fun workspaceIdFor(connector: ConnectorId): String? = when (connector) {
            ConnectorId.GITHUB -> WorkspaceConnector.GITHUB.id
            ConnectorId.GMAIL -> WorkspaceConnector.GMAIL.id
            ConnectorId.GOOGLE_DOCS -> WorkspaceConnector.DOCS.id
            ConnectorId.GOOGLE_SHEETS -> WorkspaceConnector.SHEETS.id
            ConnectorId.GOOGLE_DRIVE -> WorkspaceConnector.DRIVE.id
            ConnectorId.FIREBASE -> WorkspaceConnector.FIREBASE.id
            ConnectorId.MAPS -> WorkspaceConnector.MAPS.id
            ConnectorId.COLAB_MCP -> WorkspaceConnector.COLAB_MCP.id
            ConnectorId.WEBSITE_MCP -> WorkspaceConnector.WEBSITE_MCP.id
            ConnectorId.CUSTOM_CONNECTORS -> CUSTOM_CONVERSATION_KEY
        }
    }
}

/**
 * Single typed execution entry point enforcing:
 * 1) Per-conversation activation check
 * 2) Account authentication status check
 * 3) Exact granular permission & always-confirm check (inside [TypedConnectorToolProvider])
 * 4) Real REST/SDK operation returning a structured [ToolExecutionResult]
 */
class ToolExecutionEngine(
    private val registry: ConnectorRegistry,
    private val accountManager: ConnectorAccountManager,
    private val conversationToolManager: ConversationToolManager
) {
    suspend fun execute(
        connector: ConnectorId,
        toolName: String,
        args: JSONObject,
        activeConnectorIds: Set<String>
    ): ToolExecutionResult {
        if (!conversationToolManager.isEnabledInConversation(connector, activeConnectorIds)) {
            return ToolExecutionResult.DisabledInConversation(
                connector = connector,
                message = "${connector.displayName} is turned off for this conversation. Your account is still connected — turn it on in Connectors to use it here."
            )
        }
        val status = accountManager.statusOf(connector)
        if (status != ConnectorConnectionStatus.CONNECTED) {
            val expired = status == ConnectorConnectionStatus.TOKEN_EXPIRED
            return ToolExecutionResult.AuthRequired(
                connector = connector,
                expired = expired,
                message = if (expired) {
                    "${connector.displayName} session expired. Please reconnect."
                } else {
                    "${connector.displayName} is not connected."
                }
            )
        }
        val provider = registry.get(connector)
            ?: return ToolExecutionResult.Failed(
                connector = connector,
                errorCode = ConnectorErrorCode.NOT_FOUND.name,
                message = "Connector '${connector.displayName}' is not registered.",
                rawPayload = ""
            )

        val raw = provider.execute(toolName, args)
        val innerJsonText = if (raw.contains("<untrusted_data")) {
            raw.substringAfter('\n').substringBeforeLast("\n</untrusted_data>")
        } else {
            raw
        }
        val parsed = runCatching { JSONObject(innerJsonText) }.getOrNull()
        if (parsed != null) {
            if (parsed.optString("status") == "CONFIRMATION_REQUIRED") {
                return ToolExecutionResult.ConfirmationRequired(
                    connector = connector,
                    actionId = parsed.optString("action_id"),
                    summary = parsed.optString("summary"),
                    preview = parsed.optString("preview"),
                    rawPayload = raw
                )
            }
            val errCode = parsed.optString("error_code")
            if (errCode.isNotBlank()) {
                val msg = parsed.optString("error").ifBlank { "Operation failed." }
                return when (errCode) {
                    ConnectorErrorCode.PERMISSION_DENIED.name -> ToolExecutionResult.PermissionDenied(connector, msg)
                    ConnectorErrorCode.NOT_CONNECTED.name -> ToolExecutionResult.AuthRequired(connector, expired = false, message = msg)
                    ConnectorErrorCode.TOKEN_EXPIRED.name -> ToolExecutionResult.AuthRequired(connector, expired = true, message = msg)
                    else -> ToolExecutionResult.Failed(connector, errCode, msg, raw)
                }
            }
        }
        return ToolExecutionResult.Succeeded(connector = connector, toolName = toolName, rawPayload = raw)
    }
}
