package com.example.data

import android.content.Context
import com.example.model.CustomConnectorItem
import com.example.model.CustomConnectorProtocol
import com.example.model.CustomConnectorRuntime
import com.example.model.CustomConnectorTool
import com.example.security.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class SavedConnectorMetadata(
    val gitHubUsername: String = "",
    val selectedGitHubRepo: String = "",
    val selectedGitHubBranch: String = "",
    val hasChosenGitHubTarget: Boolean = false,
    val firebaseProjectId: String = "",
    val firebaseCollection: String = "items",
    val mapsLastQuery: String = "",
    val customConnectors: List<CustomConnectorItem> = emptyList()
)

/**
 * Stores ONLY non-secret connector metadata (GitHub username, default repo, Firebase Project ID,
 * and custom connector endpoints/tool schemas) per account. Personal Access Tokens, Firebase keys,
 * Maps API keys, and custom connector auth tokens are NEVER written to disk and live strictly
 * in process memory.
 */
class ConnectorsStore(context: Context) {
    private val dir = File(context.applicationContext.filesDir, DIR_NAME)

    suspend fun load(uid: String?): SavedConnectorMetadata = withContext(Dispatchers.IO) {
        val file = fileFor(uid ?: LOCAL_SCOPE_KEY)
        if (!file.exists()) return@withContext SavedConnectorMetadata()
        try {
            val o = JSONObject(file.readText(Charsets.UTF_8))
            val customArr = o.optJSONArray("customConnectors") ?: JSONArray()
            val customs = ArrayList<CustomConnectorItem>(customArr.length())
            for (i in 0 until customArr.length()) {
                val c = customArr.optJSONObject(i) ?: continue
                val id = c.optString("id").trim()
                val name = c.optString("name").trim()
                val url = c.optString("endpointUrl").trim()
                if (id.isBlank() || name.isBlank() || url.isBlank()) continue
                val protocolId = c.optString("protocol")
                val runtimeId = c.optString("runtime")
                val toolsArr = c.optJSONArray("tools") ?: JSONArray()
                val tools = ArrayList<CustomConnectorTool>(toolsArr.length())
                for (j in 0 until toolsArr.length()) {
                    val t = toolsArr.optJSONObject(j) ?: continue
                    val tName = t.optString("name").trim()
                    if (tName.isBlank()) continue
                    tools.add(
                        CustomConnectorTool(
                            name = tName,
                            description = t.optString("description"),
                            inputSchemaJson = t.optString("inputSchemaJson").ifBlank { "{}" },
                            httpMethod = t.optString("httpMethod").ifBlank { "POST" },
                            path = t.optString("path")
                        )
                    )
                }
                customs.add(
                    CustomConnectorItem(
                        id = id,
                        name = name,
                        endpointUrl = url,
                        protocol = CustomConnectorProtocol.entries.firstOrNull { it.id == protocolId }
                            ?: CustomConnectorProtocol.MCP_JSON_RPC,
                        runtime = CustomConnectorRuntime.entries.firstOrNull { it.id == runtimeId }
                            ?: CustomConnectorRuntime.NODE_JS,
                        authHeaderName = c.optString("authHeaderName").ifBlank { "Authorization" },
                        hasTokenInSession = false,
                        isConnected = false,
                        serverLabel = c.optString("serverLabel"),
                        tools = tools
                    )
                )
            }
            SavedConnectorMetadata(
                gitHubUsername = o.optString("gitHubUsername").trim(),
                selectedGitHubRepo = o.optString("selectedGitHubRepo").trim(),
                selectedGitHubBranch = o.optString("selectedGitHubBranch").trim(),
                hasChosenGitHubTarget = o.optBoolean("hasChosenGitHubTarget", false) ||
                    o.optString("selectedGitHubRepo").trim().isNotBlank(),
                firebaseProjectId = o.optString("firebaseProjectId").trim(),
                firebaseCollection = o.optString("firebaseCollection").trim().ifBlank { "items" },
                mapsLastQuery = o.optString("mapsLastQuery").trim(),
                customConnectors = customs
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "Failed to load connector metadata: ${e.javaClass.simpleName}")
            SavedConnectorMetadata()
        }
    }

    suspend fun save(uid: String?, meta: SavedConnectorMetadata) = withContext(Dispatchers.IO) {
        try {
            dir.mkdirs()
            val customArr = JSONArray()
            meta.customConnectors.forEach { item ->
                val toolsArr = JSONArray()
                item.tools.forEach { t ->
                    toolsArr.put(
                        JSONObject()
                            .put("name", t.name)
                            .put("description", t.description)
                            .put("inputSchemaJson", t.inputSchemaJson)
                            .put("httpMethod", t.httpMethod)
                            .put("path", t.path)
                    )
                }
                customArr.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("name", item.name)
                        .put("endpointUrl", item.endpointUrl)
                        .put("protocol", item.protocol.id)
                        .put("runtime", item.runtime.id)
                        .put("authHeaderName", item.authHeaderName.ifBlank { "Authorization" })
                        .put("serverLabel", item.serverLabel)
                        .put("tools", toolsArr)
                )
            }
            val o = JSONObject()
                .put("gitHubUsername", meta.gitHubUsername)
                .put("selectedGitHubRepo", meta.selectedGitHubRepo)
                .put("selectedGitHubBranch", meta.selectedGitHubBranch)
                .put("hasChosenGitHubTarget", meta.hasChosenGitHubTarget)
                .put("firebaseProjectId", meta.firebaseProjectId)
                .put("firebaseCollection", meta.firebaseCollection.ifBlank { "items" })
                .put("mapsLastQuery", meta.mapsLastQuery)
                .put("customConnectors", customArr)
            val target = fileFor(uid ?: LOCAL_SCOPE_KEY)
            val tmp = File(dir, target.name + ".tmp")
            tmp.writeText(o.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Failed to save connector metadata: ${e.javaClass.simpleName}")
        }
    }

    suspend fun clear(uid: String?) = withContext(Dispatchers.IO) {
        runCatching { fileFor(uid ?: LOCAL_SCOPE_KEY).delete() }
        Unit
    }

    private fun fileFor(scopeKey: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(scopeKey.toByteArray(Charsets.UTF_8))
        val name = digest.joinToString("") { "%02x".format(it) }.take(40)
        return File(dir, "$name.json")
    }

    companion object {
        private const val TAG = "ConnectorsStore"
        private const val DIR_NAME = "connector_meta"
        private const val LOCAL_SCOPE_KEY = "local_default"
    }
}
