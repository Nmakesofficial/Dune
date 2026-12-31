package com.example.data

import com.example.security.AppLog
import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

/**
 * Extended Cloud Firestore REST client supporting list, get, create, update (PATCH), and delete.
 * Validates project ID, collection path, and document ID to prevent malformed requests.
 */
class FirebaseRestClient(
    private val apiBase: String = DEFAULT_API_BASE,
    private val allowLocalHttpForTesting: Boolean = false
) {
    private val cleanBase = apiBase.trimEnd('/')

    suspend fun listDocuments(
        projectId: String,
        collection: String,
        oauthToken: String? = null,
        apiKey: String? = null,
        pageSize: Int = 20
    ): ConnectorResult<JSONArray> = withContext(Dispatchers.IO) {
        val cleanProject = projectId.trim()
        val cleanCollection = collection.trim().trim('/')
        if (!PROJECT_ID_REGEX.matches(cleanProject)) {
            return@withContext ConnectorResult.Error("Invalid Firebase project ID.", 400)
        }
        if (!COLLECTION_REGEX.matches(cleanCollection)) {
            return@withContext ConnectorResult.Error("Invalid Firestore collection path.", 400)
        }
        val keyQs = if (oauthToken.isNullOrBlank() && !apiKey.isNullOrBlank()) {
            "&key=${URLEncoder.encode(apiKey.trim(), "UTF-8")}"
        } else ""
        val url = "$cleanBase/projects/$cleanProject/databases/(default)/documents/${encodePath(cleanCollection)}?pageSize=${pageSize.coerceIn(1, 50)}$keyQs"
        execute(url, "GET", oauthToken, null) { body ->
            val docs = JSONObject(body).optJSONArray("documents") ?: JSONArray()
            val out = JSONArray()
            for (i in 0 until docs.length()) {
                val doc = docs.optJSONObject(i) ?: continue
                out.put(parseDocumentJson(doc))
            }
            out
        }
    }

    suspend fun getDocument(
        projectId: String,
        collection: String,
        documentId: String,
        oauthToken: String? = null,
        apiKey: String? = null
    ): ConnectorResult<JSONObject> = withContext(Dispatchers.IO) {
        val cleanProject = projectId.trim()
        val cleanCollection = collection.trim().trim('/')
        val cleanDocId = documentId.trim()
        if (!PROJECT_ID_REGEX.matches(cleanProject) || !COLLECTION_REGEX.matches(cleanCollection) || !DOC_ID_REGEX.matches(cleanDocId)) {
            return@withContext ConnectorResult.Error("Invalid project ID, collection, or document ID.", 400)
        }
        val keyQs = if (oauthToken.isNullOrBlank() && !apiKey.isNullOrBlank()) {
            "?key=${URLEncoder.encode(apiKey.trim(), "UTF-8")}"
        } else ""
        val url = "$cleanBase/projects/$cleanProject/databases/(default)/documents/${encodePath(cleanCollection)}/${URLEncoder.encode(cleanDocId, "UTF-8")}$keyQs"
        execute(url, "GET", oauthToken, null) { body -> parseDocumentJson(JSONObject(body)) }
    }

    suspend fun createDocument(
        projectId: String,
        collection: String,
        documentId: String?,
        fieldsJson: String,
        oauthToken: String? = null,
        apiKey: String? = null
    ): ConnectorResult<JSONObject> = withContext(Dispatchers.IO) {
        val cleanProject = projectId.trim()
        val cleanCollection = collection.trim().trim('/')
        val cleanDocId = documentId?.trim()?.takeIf { it.isNotBlank() }
        if (!PROJECT_ID_REGEX.matches(cleanProject) || !COLLECTION_REGEX.matches(cleanCollection)) {
            return@withContext ConnectorResult.Error("Invalid project ID or collection path.", 400)
        }
        if (cleanDocId != null && !DOC_ID_REGEX.matches(cleanDocId)) {
            return@withContext ConnectorResult.Error("Invalid document ID.", 400)
        }
        val fields = try {
            toFirestoreFields(JSONObject(fieldsJson.trim().ifBlank { "{}" }))
        } catch (_: Exception) {
            return@withContext ConnectorResult.Error("fields_json must be a valid JSON object.", 400)
        }
        val params = mutableListOf<String>()
        if (cleanDocId != null) params += "documentId=${URLEncoder.encode(cleanDocId, "UTF-8")}"
        if (oauthToken.isNullOrBlank() && !apiKey.isNullOrBlank()) {
            params += "key=${URLEncoder.encode(apiKey.trim(), "UTF-8")}"
        }
        val qs = if (params.isEmpty()) "" else "?${params.joinToString("&")}"
        val url = "$cleanBase/projects/$cleanProject/databases/(default)/documents/${encodePath(cleanCollection)}$qs"
        val payload = JSONObject().put("fields", fields).toString()
        execute(url, "POST", oauthToken, payload) { body -> parseDocumentJson(JSONObject(body)) }
    }

    suspend fun updateDocument(
        projectId: String,
        collection: String,
        documentId: String,
        fieldsJson: String,
        oauthToken: String? = null,
        apiKey: String? = null
    ): ConnectorResult<JSONObject> = withContext(Dispatchers.IO) {
        val cleanProject = projectId.trim()
        val cleanCollection = collection.trim().trim('/')
        val cleanDocId = documentId.trim()
        if (!PROJECT_ID_REGEX.matches(cleanProject) || !COLLECTION_REGEX.matches(cleanCollection) || !DOC_ID_REGEX.matches(cleanDocId)) {
            return@withContext ConnectorResult.Error("Invalid project ID, collection, or document ID.", 400)
        }
        val parsed = try {
            JSONObject(fieldsJson.trim())
        } catch (_: Exception) {
            return@withContext ConnectorResult.Error("fields_json must be a valid JSON object.", 400)
        }
        val params = mutableListOf<String>()
        val keys = parsed.keys()
        while (keys.hasNext()) {
            params += "updateMask.fieldPaths=${URLEncoder.encode(keys.next(), "UTF-8")}"
        }
        if (oauthToken.isNullOrBlank() && !apiKey.isNullOrBlank()) {
            params += "key=${URLEncoder.encode(apiKey.trim(), "UTF-8")}"
        }
        val qs = if (params.isEmpty()) "" else "?${params.joinToString("&")}"
        val url = "$cleanBase/projects/$cleanProject/databases/(default)/documents/${encodePath(cleanCollection)}/${URLEncoder.encode(cleanDocId, "UTF-8")}$qs"
        val payload = JSONObject().put("fields", toFirestoreFields(parsed)).toString()
        execute(url, "PATCH", oauthToken, payload) { body -> parseDocumentJson(JSONObject(body)) }
    }

    suspend fun deleteDocument(
        projectId: String,
        collection: String,
        documentId: String,
        oauthToken: String? = null,
        apiKey: String? = null
    ): ConnectorResult<Boolean> = withContext(Dispatchers.IO) {
        val cleanProject = projectId.trim()
        val cleanCollection = collection.trim().trim('/')
        val cleanDocId = documentId.trim()
        if (!PROJECT_ID_REGEX.matches(cleanProject) || !COLLECTION_REGEX.matches(cleanCollection) || !DOC_ID_REGEX.matches(cleanDocId)) {
            return@withContext ConnectorResult.Error("Invalid project ID, collection, or document ID.", 400)
        }
        val keyQs = if (oauthToken.isNullOrBlank() && !apiKey.isNullOrBlank()) {
            "?key=${URLEncoder.encode(apiKey.trim(), "UTF-8")}"
        } else ""
        val url = "$cleanBase/projects/$cleanProject/databases/(default)/documents/${encodePath(cleanCollection)}/${URLEncoder.encode(cleanDocId, "UTF-8")}$keyQs"
        execute(url, "DELETE", oauthToken, null) { true }
    }

    private fun <T> execute(
        urlStr: String,
        method: String,
        oauthToken: String?,
        body: String?,
        parse: (String) -> T
    ): ConnectorResult<T> {
        val allowedLocal = allowLocalHttpForTesting &&
            (urlStr.startsWith("http://127.0.0.1:") || urlStr.startsWith("http://localhost:"))
        require(urlStr.startsWith("https://") || allowedLocal) { "Only HTTPS Firestore endpoints are permitted." }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = if (method == "PATCH") "POST" else method
                if (method == "PATCH") setRequestProperty("X-HTTP-Method-Override", "PATCH")
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                if (!oauthToken.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer ${oauthToken.trim()}")
                }
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
            }
            if (body != null) {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(text).optJSONObject("error")?.optString("message") }
                    .getOrNull()?.takeIf { !it.isNullOrBlank() } ?: "Firestore request failed (HTTP $code)."
                return ConnectorResult.Error(msg.take(220), code)
            }
            ConnectorResult.Success(parse(text.ifBlank { "{}" }))
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: SocketTimeoutException) {
            ConnectorResult.Error("Timed out reaching Firestore.", 0)
        } catch (_: UnknownHostException) {
            ConnectorResult.Error("No internet connection for Firestore.", 0)
        } catch (e: IOException) {
            AppLog.w(TAG, "Firestore IO error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Network error communicating with Firestore.", 0)
        } catch (e: Exception) {
            AppLog.w(TAG, "Firestore error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Firestore operation failed.", 0)
        } finally {
            conn?.disconnect()
        }
    }

    private fun parseDocumentJson(doc: JSONObject): JSONObject {
        val fullName = doc.optString("name")
        val id = fullName.substringAfterLast('/')
        return JSONObject()
            .put("id", id)
            .put("path", fullName)
            .put("fields", fromFirestoreFields(doc.optJSONObject("fields")))
    }

    private fun toFirestoreFields(obj: JSONObject): JSONObject {
        val out = JSONObject()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out.put(k, toFirestoreValue(obj.opt(k)))
        }
        return out
    }

    private fun toFirestoreValue(value: Any?): JSONObject = when (value) {
        null, JSONObject.NULL -> JSONObject().put("nullValue", JSONObject.NULL)
        is Boolean -> JSONObject().put("booleanValue", value)
        is Int, is Long -> JSONObject().put("integerValue", value.toString())
        is Number -> JSONObject().put("doubleValue", value.toDouble())
        is JSONObject -> JSONObject().put("mapValue", JSONObject().put("fields", toFirestoreFields(value)))
        is JSONArray -> {
            val arr = JSONArray()
            for (i in 0 until value.length()) arr.put(toFirestoreValue(value.opt(i)))
            JSONObject().put("arrayValue", JSONObject().put("values", arr))
        }
        else -> JSONObject().put("stringValue", value.toString())
    }

    private fun fromFirestoreFields(fields: JSONObject?): JSONObject {
        val out = JSONObject()
        if (fields == null) return out
        val keys = fields.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out.put(k, fromFirestoreValue(fields.optJSONObject(k)))
        }
        return out
    }

    private fun fromFirestoreValue(v: JSONObject?): Any = when {
        v == null -> JSONObject.NULL
        v.has("stringValue") -> v.optString("stringValue")
        v.has("integerValue") -> v.optString("integerValue").toLongOrNull() ?: v.optString("integerValue")
        v.has("doubleValue") -> v.optDouble("doubleValue")
        v.has("booleanValue") -> v.optBoolean("booleanValue")
        v.has("timestampValue") -> v.optString("timestampValue")
        v.has("mapValue") -> fromFirestoreFields(v.optJSONObject("mapValue")?.optJSONObject("fields"))
        v.has("arrayValue") -> {
            val src = v.optJSONObject("arrayValue")?.optJSONArray("values") ?: JSONArray()
            val out = JSONArray()
            for (i in 0 until src.length()) out.put(fromFirestoreValue(src.optJSONObject(i)))
            out
        }
        else -> JSONObject.NULL
    }

    private fun encodePath(path: String): String =
        path.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }

    companion object {
        const val DEFAULT_API_BASE = "https://firestore.googleapis.com/v1"
        private const val TAG = "FirebaseRestClient"
        private const val TIMEOUT_MS = 15_000
        private val PROJECT_ID_REGEX = Regex("^[a-z0-9][a-z0-9-]{3,38}[a-z0-9]$")
        private val COLLECTION_REGEX = Regex("^[A-Za-z0-9_-]{1,80}(/[A-Za-z0-9_-]{1,80})*$")
        private val DOC_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,80}$")
    }
}

/**
 * Builds the typed Firebase Firestore [TypedConnectorToolProvider] with untrusted data wrapping,
 * confirmation gates for create/update/delete (`DESTRUCTIVE_CONFIRM` for delete), and 401 expiry.
 */
object FirebaseFirestoreTools {
    fun createProvider(
        confirmationGate: ConnectorConfirmationGate,
        restClient: FirebaseRestClient = FirebaseRestClient(),
        defaultProjectIdProvider: () -> String = { "" },
        oauthTokenProvider: () -> String? = { ExternalConnectorCredentials.firebaseToken },
        apiKeyProvider: () -> String? = { ExternalConnectorCredentials.firebaseApiKey },
        isExpiredProvider: () -> Boolean = { ExternalConnectorCredentials.isFirebaseExpired() },
        onTokenExpired: () -> Unit = { ExternalConnectorCredentials.markFirebaseExpired() },
        permissionManager: ConnectorPermissionManager? = null,
        readPermissionRequester: (suspend (ConnectorId, String) -> ConnectorPermissionDecision)? = null
    ): TypedConnectorToolProvider {
        val statusProvider: () -> ConnectorConnectionStatus = {
            when {
                !oauthTokenProvider().isNullOrBlank() || !apiKeyProvider().isNullOrBlank() ->
                    ConnectorConnectionStatus.CONNECTED
                isExpiredProvider() -> ConnectorConnectionStatus.TOKEN_EXPIRED
                else -> ConnectorConnectionStatus.NOT_CONNECTED
            }
        }

        fun resolveProject(args: JSONObject): String =
            args.optString("project_id").trim().ifBlank { defaultProjectIdProvider().trim() }

        fun mapError(code: Int, message: String): ConnectorToolResult = when (code) {
            401 -> {
                onTokenExpired()
                ConnectorToolResult.AuthRequired(
                    ConnectorId.FIREBASE,
                    "Firebase session expired. Please reconnect.",
                    expired = true
                )
            }
            403 -> ConnectorToolResult.Error(ConnectorErrorCode.PERMISSION_DENIED, message)
            404 -> ConnectorToolResult.Error(ConnectorErrorCode.NOT_FOUND, message)
            400 -> ConnectorToolResult.Error(ConnectorErrorCode.INVALID_PARAMS, message)
            429 -> ConnectorToolResult.Error(ConnectorErrorCode.RATE_LIMITED, message)
            0 -> ConnectorToolResult.Error(ConnectorErrorCode.NETWORK_ERROR, message)
            else -> ConnectorToolResult.Error(ConnectorErrorCode.API_ERROR, message)
        }

        val specs = listOf(
            ConnectorToolSpec(
                name = "firebase_list_documents",
                description = "List documents in a Cloud Firestore collection.",
                parameters = mapOf(
                    "collection" to Schema.string("Collection path (e.g. 'items' or 'users/u1/notes')."),
                    "project_id" to Schema.string("Optional Firebase project ID (defaults to connected project)."),
                    "page_size" to Schema.integer("Max documents to return (1-50, default 20).")
                ),
                optionalParameters = listOf("project_id", "page_size"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "firebase",
                execute = { args ->
                    val projectId = resolveProject(args)
                    val collection = args.optString("collection").trim()
                    when (val res = restClient.listDocuments(projectId, collection, oauthTokenProvider(), apiKeyProvider(), args.optInt("page_size", 20))) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("project_id", projectId)
                                .put("collection", collection)
                                .put("count", res.data.length())
                                .put("documents", res.data)
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "firebase_get_document",
                description = "Read a single Cloud Firestore document by collection and document ID.",
                parameters = mapOf(
                    "collection" to Schema.string("Collection path."),
                    "document_id" to Schema.string("Document ID."),
                    "project_id" to Schema.string("Optional Firebase project ID.")
                ),
                optionalParameters = listOf("project_id"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "firebase",
                execute = { args ->
                    val projectId = resolveProject(args)
                    when (val res = restClient.getDocument(projectId, args.optString("collection"), args.optString("document_id"), oauthTokenProvider(), apiKeyProvider())) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(res.data)
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "firebase_create_document",
                description = "Create a new document in Cloud Firestore (requires user confirmation).",
                parameters = mapOf(
                    "collection" to Schema.string("Collection path."),
                    "fields_json" to Schema.string("Valid JSON object of document fields."),
                    "document_id" to Schema.string("Optional custom document ID."),
                    "project_id" to Schema.string("Optional Firebase project ID.")
                ),
                optionalParameters = listOf("document_id", "project_id"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Create Firestore doc in '${args.optString("collection").trim()}'" to args.optString("fields_json").take(400)
                },
                execute = { args ->
                    val projectId = resolveProject(args)
                    val col = args.optString("collection").trim()
                    when (
                        val res = restClient.createDocument(
                            projectId = projectId,
                            collection = col,
                            documentId = args.optString("document_id").takeIf { it.isNotBlank() },
                            fieldsJson = args.optString("fields_json"),
                            oauthToken = oauthTokenProvider(),
                            apiKey = apiKeyProvider()
                        )
                    ) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Created document '${res.data.optString("id")}' in $col")
                                .put("document", res.data)
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "firebase_update_document",
                description = "Update specific fields on an existing Cloud Firestore document (requires user confirmation).",
                parameters = mapOf(
                    "collection" to Schema.string("Collection path."),
                    "document_id" to Schema.string("Target document ID."),
                    "fields_json" to Schema.string("JSON object of fields to update."),
                    "project_id" to Schema.string("Optional Firebase project ID.")
                ),
                optionalParameters = listOf("project_id"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Update Firestore doc '${args.optString("collection").trim()}/${args.optString("document_id").trim()}'" to
                        args.optString("fields_json").take(400)
                },
                execute = { args ->
                    val projectId = resolveProject(args)
                    val col = args.optString("collection").trim()
                    val docId = args.optString("document_id").trim()
                    when (val res = restClient.updateDocument(projectId, col, docId, args.optString("fields_json"), oauthTokenProvider(), apiKeyProvider())) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Updated document '$col/$docId'")
                                .put("document", res.data)
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "firebase_delete_document",
                description = "Permanently delete a document from Cloud Firestore (requires explicit destructive confirmation).",
                parameters = mapOf(
                    "collection" to Schema.string("Collection path."),
                    "document_id" to Schema.string("Document ID to delete."),
                    "project_id" to Schema.string("Optional Firebase project ID.")
                ),
                optionalParameters = listOf("project_id"),
                riskLevel = ToolRiskLevel.DESTRUCTIVE_CONFIRM,
                alwaysRequireConfirmation = true,
                summarizeAction = { args ->
                    "DELETE Firestore doc '${args.optString("collection").trim()}/${args.optString("document_id").trim()}'" to
                        "This permanently removes the document from project '${resolveProject(args)}'."
                },
                execute = { args ->
                    val projectId = resolveProject(args)
                    val col = args.optString("collection").trim()
                    val docId = args.optString("document_id").trim()
                    when (val res = restClient.deleteDocument(projectId, col, docId, oauthTokenProvider(), apiKeyProvider())) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Deleted document '$col/$docId'")
                                .put("deleted", true)
                                .put("path", "$col/$docId")
                        )
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            )
        )
        return TypedConnectorToolProvider(
            connector = ConnectorId.FIREBASE,
            statusProvider = statusProvider,
            specs = specs,
            confirmationGate = confirmationGate,
            extraPromptRules = defaultProjectIdProvider().takeIf { it.isNotBlank() }
                ?.let { "Default connected Firebase project ID: `$it`." }
                .orEmpty(),
            permissionManager = permissionManager,
            readPermissionRequester = readPermissionRequester
        )
    }
}
