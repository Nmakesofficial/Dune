package com.example.data

import android.util.Base64
import com.example.model.DevFileItem
import com.example.model.FirebaseDocItem
import com.example.model.GitHubRepoSummary
import com.example.model.MapsPlaceResult
import com.example.security.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Process-memory-only credentials vault for external connectors.
 * Tokens and API keys are NEVER written to disk, SharedPreferences, DataStore, or logs.
 * Always cleared on disconnect, sign-out, and account deletion.
 */
object ExternalConnectorCredentials {
    private val store = ConcurrentHashMap<String, String>()

    private const val KEY_GITHUB_TOKEN = "github_pat"
    private const val KEY_FIREBASE_TOKEN = "firebase_oauth"
    private const val KEY_FIREBASE_API_KEY = "firebase_api_key"
    private const val KEY_MAPS_API_KEY = "maps_api_key"

    var gitHubToken: String?
        get() = store[KEY_GITHUB_TOKEN]?.takeIf { it.isNotBlank() }
        set(value) {
            if (value.isNullOrBlank()) store.remove(KEY_GITHUB_TOKEN)
            else store[KEY_GITHUB_TOKEN] = value.trim()
        }

    var firebaseToken: String?
        get() = store[KEY_FIREBASE_TOKEN]?.takeIf { it.isNotBlank() }
        set(value) {
            if (value.isNullOrBlank()) store.remove(KEY_FIREBASE_TOKEN)
            else store[KEY_FIREBASE_TOKEN] = value.trim()
        }

    var firebaseApiKey: String?
        get() = store[KEY_FIREBASE_API_KEY]?.takeIf { it.isNotBlank() }
        set(value) {
            if (value.isNullOrBlank()) store.remove(KEY_FIREBASE_API_KEY)
            else store[KEY_FIREBASE_API_KEY] = value.trim()
        }

    var googleMapsApiKey: String?
        get() = store[KEY_MAPS_API_KEY]?.takeIf { it.isNotBlank() }
        set(value) {
            if (value.isNullOrBlank()) store.remove(KEY_MAPS_API_KEY)
            else store[KEY_MAPS_API_KEY] = value.trim()
        }

    fun clearAll() {
        store.clear()
    }
}

sealed class ConnectorResult<out T> {
    data class Success<T>(val data: T) : ConnectorResult<T>()
    data class Error(val message: String, val code: Int = 0) : ConnectorResult<Nothing>()
}

private fun readHttpBody(conn: HttpURLConnection): String {
    val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
    if (stream == null) return ""
    return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
}

private fun openHttps(urlStr: String, method: String, timeoutMs: Int = 15_000): HttpURLConnection {
    require(urlStr.startsWith("https://")) { "Only HTTPS endpoints are permitted." }
    val conn = URL(urlStr).openConnection() as HttpURLConnection
    conn.instanceFollowRedirects = false
    conn.requestMethod = method
    conn.connectTimeout = timeoutMs
    conn.readTimeout = timeoutMs
    conn.setRequestProperty("Accept", "application/json")
    return conn
}

private fun sanitizeErrorMessage(raw: String, fallback: String): String {
    if (raw.isBlank()) return fallback
    return runCatching {
        val obj = JSONObject(raw)
        obj.optString("message")
            .ifBlank { obj.optJSONObject("error")?.optString("message").orEmpty() }
            .ifBlank { fallback }
    }.getOrDefault(fallback).take(220)
}

data class GitHubUserProfile(
    val login: String,
    val name: String,
    val avatarUrl: String,
    val htmlUrl: String
)

data class GitHubPushOutcome(
    val repoFullName: String,
    val repoUrl: String,
    val pushedCount: Int,
    val branch: String
)

/**
 * Real HTTPS REST client for GitHub API (api.github.com).
 * Supports verifying tokens, listing repositories, creating repositories, and pushing project files.
 */
class GitHubConnectorService {

    suspend fun verifyAndGetUser(token: String): ConnectorResult<GitHubUserProfile> = withContext(Dispatchers.IO) {
        val clean = token.trim()
        if (clean.length < 10) {
            return@withContext ConnectorResult.Error("Enter a valid GitHub Personal Access Token.")
        }
        var conn: HttpURLConnection? = null
        try {
            conn = openHttps("$API_BASE/user", "GET")
            applyAuthHeaders(conn, clean)
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return@withContext ConnectorResult.Error(
                    sanitizeErrorMessage(body, "GitHub authentication failed (HTTP $code)."),
                    code
                )
            }
            val obj = JSONObject(body)
            ConnectorResult.Success(
                GitHubUserProfile(
                    login = obj.optString("login"),
                    name = obj.optString("name").ifBlank { obj.optString("login") },
                    avatarUrl = obj.optString("avatar_url"),
                    htmlUrl = obj.optString("html_url")
                )
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "verifyAndGetUser error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Could not reach GitHub API. Check your connection.")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun listRepos(token: String, perPage: Int = 25): ConnectorResult<List<GitHubRepoSummary>> =
        withContext(Dispatchers.IO) {
            val clean = token.trim()
            if (clean.isBlank()) return@withContext ConnectorResult.Error("GitHub is not connected.")
            var conn: HttpURLConnection? = null
            try {
                val limit = perPage.coerceIn(1, 50)
                conn = openHttps("$API_BASE/user/repos?sort=updated&per_page=$limit&affiliation=owner,collaborator", "GET")
                applyAuthHeaders(conn, clean)
                val code = conn.responseCode
                val body = readHttpBody(conn)
                if (code !in 200..299) {
                    return@withContext ConnectorResult.Error(
                        sanitizeErrorMessage(body, "Failed to list repositories (HTTP $code)."),
                        code
                    )
                }
                val arr = JSONArray(body)
                val out = ArrayList<GitHubRepoSummary>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val ownerObj = o.optJSONObject("owner")
                    out.add(
                        GitHubRepoSummary(
                            id = o.optLong("id"),
                            fullName = o.optString("full_name"),
                            name = o.optString("name"),
                            owner = ownerObj?.optString("login").orEmpty(),
                            description = o.optString("description"),
                            defaultBranch = o.optString("default_branch").ifBlank { "main" },
                            htmlUrl = o.optString("html_url"),
                            isPrivate = o.optBoolean("private", false),
                            language = o.optString("language")
                        )
                    )
                }
                ConnectorResult.Success(out)
            } catch (e: Exception) {
                AppLog.w(TAG, "listRepos error: ${e.javaClass.simpleName}")
                ConnectorResult.Error("Unable to load GitHub repositories.")
            } finally {
                conn?.disconnect()
            }
        }

    suspend fun createRepo(
        token: String,
        name: String,
        description: String = "",
        isPrivate: Boolean = true
    ): ConnectorResult<GitHubRepoSummary> = withContext(Dispatchers.IO) {
        val safeName = sanitizeRepoName(name)
            ?: return@withContext ConnectorResult.Error("Use letters, numbers, hyphens, or underscores for the repo name.")
        var conn: HttpURLConnection? = null
        try {
            conn = openHttps("$API_BASE/user/repos", "POST")
            applyAuthHeaders(conn, token.trim())
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.doOutput = true
            val payload = JSONObject()
                .put("name", safeName)
                .put("description", description.trim().take(200))
                .put("private", isPrivate)
                .put("auto_init", true)
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return@withContext ConnectorResult.Error(
                    sanitizeErrorMessage(body, "Failed to create repository (HTTP $code)."),
                    code
                )
            }
            val o = JSONObject(body)
            ConnectorResult.Success(
                GitHubRepoSummary(
                    id = o.optLong("id"),
                    fullName = o.optString("full_name"),
                    name = o.optString("name"),
                    owner = o.optJSONObject("owner")?.optString("login").orEmpty(),
                    description = o.optString("description"),
                    defaultBranch = o.optString("default_branch").ifBlank { "main" },
                    htmlUrl = o.optString("html_url"),
                    isPrivate = o.optBoolean("private", false),
                    language = o.optString("language")
                )
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "createRepo error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Unable to create GitHub repository.")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun pushFiles(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        files: List<DevFileItem>,
        commitMessage: String = "Add files generated with Dune"
    ): ConnectorResult<GitHubPushOutcome> = withContext(Dispatchers.IO) {
        if (!SAFE_SEGMENT_REGEX.matches(owner) || !SAFE_SEGMENT_REGEX.matches(repo)) {
            return@withContext ConnectorResult.Error("Invalid repository owner or name.")
        }
        val cleanBranch = branch.trim().ifBlank { "main" }
        val encodedBranch = URLEncoder.encode(cleanBranch, "UTF-8")
        var pushed = 0
        try {
            for (file in files) {
                val safePath = sanitizeRepoPath(file.path) ?: continue
                val existingSha = fetchFileSha(token.trim(), owner, repo, safePath, encodedBranch)
                val encodedPath = safePath.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
                var conn: HttpURLConnection? = null
                try {
                    conn = openHttps("$API_BASE/repos/$owner/$repo/contents/$encodedPath", "PUT")
                    applyAuthHeaders(conn, token.trim())
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    conn.doOutput = true
                    val encodedContent = Base64.encodeToString(
                        file.content.toByteArray(Charsets.UTF_8),
                        Base64.NO_WRAP
                    )
                    val payload = JSONObject()
                        .put("message", commitMessage.take(120))
                        .put("content", encodedContent)
                        .put("branch", cleanBranch)
                    if (!existingSha.isNullOrBlank()) {
                        payload.put("sha", existingSha)
                    }
                    conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                    val code = conn.responseCode
                    val body = readHttpBody(conn)
                    if (code !in 200..299) {
                        return@withContext ConnectorResult.Error(
                            sanitizeErrorMessage(body, "Failed pushing $safePath (HTTP $code)."),
                            code
                        )
                    }
                    pushed++
                } finally {
                    conn?.disconnect()
                }
            }
            if (pushed == 0) {
                return@withContext ConnectorResult.Error("No valid project files to push.")
            }
            ConnectorResult.Success(
                GitHubPushOutcome(
                    repoFullName = "$owner/$repo",
                    repoUrl = "https://github.com/$owner/$repo",
                    pushedCount = pushed,
                    branch = cleanBranch
                )
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "pushFiles error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Could not push files to GitHub.")
        }
    }

    private fun fetchFileSha(token: String, owner: String, repo: String, path: String, encodedBranch: String): String? {
        val encodedPath = path.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
        var conn: HttpURLConnection? = null
        return try {
            conn = openHttps("$API_BASE/repos/$owner/$repo/contents/$encodedPath?ref=$encodedBranch", "GET")
            applyAuthHeaders(conn, token)
            if (conn.responseCode == 200) {
                val body = readHttpBody(conn)
                JSONObject(body).optString("sha").takeIf { it.isNotBlank() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun applyAuthHeaders(conn: HttpURLConnection, token: String) {
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        conn.setRequestProperty("User-Agent", "DuneAndroidApp/1.0")
    }

    companion object {
        private const val TAG = "GitHubConnector"
        private const val API_BASE = "https://api.github.com"
        private val SAFE_SEGMENT_REGEX = Regex("^[A-Za-z0-9._-]{1,100}$")

        fun sanitizeRepoName(raw: String): String? {
            val cleaned = raw.trim()
                .lowercase()
                .replace(Regex("[^a-z0-9._-]+"), "-")
                .trim('-', '.')
                .take(80)
            return cleaned.takeIf { it.length >= 2 && SAFE_SEGMENT_REGEX.matches(it) }
        }

        private fun sanitizeRepoPath(raw: String): String? {
            val normalized = raw.trim().replace('\\', '/').trimStart('/')
            if (normalized.isBlank() || normalized.contains("..") || normalized.contains('\u0000')) {
                return null
            }
            return normalized.take(240)
        }
    }
}

/**
 * Real HTTPS REST client for Cloud Firestore (firestore.googleapis.com/v1).
 * Works with either an OAuth Bearer token or a Firebase Web API Key for public/rule-scoped projects.
 */
class FirebaseConnectorService {

    suspend fun listDocuments(
        projectId: String,
        collection: String,
        oauthToken: String? = null,
        apiKey: String? = null,
        pageSize: Int = 20
    ): ConnectorResult<List<FirebaseDocItem>> = withContext(Dispatchers.IO) {
        val cleanProject = projectId.trim()
        val cleanCollection = collection.trim().trim('/')
        if (!PROJECT_ID_REGEX.matches(cleanProject)) {
            return@withContext ConnectorResult.Error("Enter a valid Firebase Project ID (lowercase letters, digits, hyphens).")
        }
        if (!COLLECTION_REGEX.matches(cleanCollection)) {
            return@withContext ConnectorResult.Error("Enter a valid Firestore collection name.")
        }
        var conn: HttpURLConnection? = null
        try {
            val keySuffix = if (oauthToken.isNullOrBlank() && !apiKey.isNullOrBlank()) {
                "&key=${URLEncoder.encode(apiKey.trim(), "UTF-8")}"
            } else ""
            val encodedCollection = cleanCollection.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
            val url = "$API_BASE/projects/$cleanProject/databases/(default)/documents/$encodedCollection?pageSize=${pageSize.coerceIn(1, 50)}$keySuffix"
            conn = openHttps(url, "GET")
            if (!oauthToken.isNullOrBlank()) {
                conn.setRequestProperty("Authorization", "Bearer ${oauthToken.trim()}")
            }
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return@withContext ConnectorResult.Error(
                    sanitizeErrorMessage(body, "Firestore request failed (HTTP $code). Check project ID, rules, or token."),
                    code
                )
            }
            val obj = JSONObject(body)
            val docs = obj.optJSONArray("documents") ?: JSONArray()
            val out = ArrayList<FirebaseDocItem>(docs.length())
            for (i in 0 until docs.length()) {
                val doc = docs.optJSONObject(i) ?: continue
                val fullName = doc.optString("name")
                val docId = fullName.substringAfterLast('/')
                val fields = doc.optJSONObject("fields")
                out.add(
                    FirebaseDocItem(
                        path = fullName,
                        id = docId,
                        fieldsPreview = summarizeFirestoreFields(fields)
                    )
                )
            }
            ConnectorResult.Success(out)
        } catch (e: Exception) {
            AppLog.w(TAG, "listDocuments error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Unable to reach Firestore REST API.")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun createDocument(
        projectId: String,
        collection: String,
        docId: String?,
        jsonFields: String,
        oauthToken: String? = null,
        apiKey: String? = null
    ): ConnectorResult<FirebaseDocItem> = withContext(Dispatchers.IO) {
        val cleanProject = projectId.trim()
        val cleanCollection = collection.trim().trim('/')
        if (!PROJECT_ID_REGEX.matches(cleanProject)) {
            return@withContext ConnectorResult.Error("Invalid Firebase Project ID.")
        }
        if (!COLLECTION_REGEX.matches(cleanCollection)) {
            return@withContext ConnectorResult.Error("Invalid Firestore collection name.")
        }
        val cleanDocId = docId?.trim()?.takeIf { it.isNotBlank() }
        if (cleanDocId != null && !DOC_ID_REGEX.matches(cleanDocId)) {
            return@withContext ConnectorResult.Error("Document ID can only contain letters, digits, hyphens, and underscores.")
        }
        val fieldsJson = try {
            val parsed = JSONObject(jsonFields.trim().ifBlank { "{}" })
            toFirestoreFields(parsed)
        } catch (_: Exception) {
            return@withContext ConnectorResult.Error("Document JSON must be a valid JSON object, e.g. {\"title\":\"Hello\"}.")
        }
        var conn: HttpURLConnection? = null
        try {
            val params = mutableListOf<String>()
            if (cleanDocId != null) params += "documentId=${URLEncoder.encode(cleanDocId, "UTF-8")}"
            if (oauthToken.isNullOrBlank() && !apiKey.isNullOrBlank()) {
                params += "key=${URLEncoder.encode(apiKey.trim(), "UTF-8")}"
            }
            val qs = if (params.isEmpty()) "" else "?${params.joinToString("&")}"
            val encodedCollection = cleanCollection.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
            val url = "$API_BASE/projects/$cleanProject/databases/(default)/documents/$encodedCollection$qs"
            conn = openHttps(url, "POST")
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            if (!oauthToken.isNullOrBlank()) {
                conn.setRequestProperty("Authorization", "Bearer ${oauthToken.trim()}")
            }
            conn.doOutput = true
            val payload = JSONObject().put("fields", fieldsJson)
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return@withContext ConnectorResult.Error(
                    sanitizeErrorMessage(body, "Failed creating Firestore document (HTTP $code)."),
                    code
                )
            }
            val doc = JSONObject(body)
            val fullName = doc.optString("name")
            ConnectorResult.Success(
                FirebaseDocItem(
                    path = fullName,
                    id = fullName.substringAfterLast('/'),
                    fieldsPreview = summarizeFirestoreFields(doc.optJSONObject("fields"))
                )
            )
        } catch (e: Exception) {
            AppLog.w(TAG, "createDocument error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Unable to write document to Firestore.")
        } finally {
            conn?.disconnect()
        }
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

    private fun summarizeFirestoreFields(fields: JSONObject?): String {
        if (fields == null || fields.length() == 0) return "(empty document)"
        val parts = mutableListOf<String>()
        val keys = fields.keys()
        while (keys.hasNext() && parts.size < 4) {
            val k = keys.next()
            val vObj = fields.optJSONObject(k) ?: continue
            val vStr = when {
                vObj.has("stringValue") -> vObj.optString("stringValue")
                vObj.has("integerValue") -> vObj.optString("integerValue")
                vObj.has("doubleValue") -> vObj.optDouble("doubleValue").toString()
                vObj.has("booleanValue") -> vObj.optBoolean("booleanValue").toString()
                vObj.has("timestampValue") -> vObj.optString("timestampValue")
                vObj.has("mapValue") -> "{...}"
                vObj.has("arrayValue") -> "[...]"
                else -> "null"
            }
            parts += "$k: ${vStr.take(40)}"
        }
        return parts.joinToString(" • ")
    }

    companion object {
        private const val TAG = "FirebaseConnector"
        private const val API_BASE = "https://firestore.googleapis.com/v1"
        private val PROJECT_ID_REGEX = Regex("^[a-z0-9][a-z0-9-]{3,38}[a-z0-9]$")
        private val COLLECTION_REGEX = Regex("^[A-Za-z0-9_-]{1,80}(/[A-Za-z0-9_-]{1,80})*$")
        private val DOC_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,80}$")
    }
}

data class MapsSearchOutcome(
    val providerLabel: String,
    val results: List<MapsPlaceResult>
)

/**
 * Live place & location search connector.
 * Uses Google Places API v1 when the user supplies a Google Maps API key in session,
 * or falls back transparently to live OpenStreetMap Nominatim results without needing a key.
 */
class MapsConnectorService {

    suspend fun searchPlaces(
        query: String,
        googleMapsApiKey: String? = null
    ): ConnectorResult<MapsSearchOutcome> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) {
            return@withContext ConnectorResult.Error("Enter a place, address, or city to search.")
        }
        if (!googleMapsApiKey.isNullOrBlank()) {
            val googleResult = searchGooglePlaces(clean, googleMapsApiKey.trim())
            if (googleResult is ConnectorResult.Success) return@withContext googleResult
            return@withContext googleResult
        }
        searchNominatim(clean)
    }

    private fun searchGooglePlaces(query: String, apiKey: String): ConnectorResult<MapsSearchOutcome> {
        var conn: HttpURLConnection? = null
        return try {
            conn = openHttps("https://places.googleapis.com/v1/places:searchText", "POST")
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.setRequestProperty("X-Goog-Api-Key", apiKey)
            conn.setRequestProperty(
                "X-Goog-FieldMask",
                "places.displayName,places.formattedAddress,places.location,places.googleMapsUri,places.rating,places.primaryTypeDisplayName"
            )
            conn.doOutput = true
            val payload = JSONObject()
                .put("textQuery", query)
                .put("maxResultCount", 8)
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return ConnectorResult.Error(
                    sanitizeErrorMessage(body, "Google Places error (HTTP $code)."),
                    code
                )
            }
            val arr = JSONObject(body).optJSONArray("places") ?: JSONArray()
            val results = ArrayList<MapsPlaceResult>(arr.length())
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                val loc = p.optJSONObject("location")
                val lat = loc?.optDouble("latitude") ?: 0.0
                val lon = loc?.optDouble("longitude") ?: 0.0
                val name = p.optJSONObject("displayName")?.optString("text").orEmpty().ifBlank { query }
                val address = p.optString("formattedAddress")
                val mapsUri = p.optString("googleMapsUri")
                    .takeIf { it.startsWith("https://") }
                    ?: buildGoogleMapsSearchUrl("$name $address")
                val rating = if (p.has("rating")) "★ ${p.optDouble("rating")}" else ""
                val category = p.optJSONObject("primaryTypeDisplayName")?.optString("text").orEmpty()
                results.add(
                    MapsPlaceResult(
                        name = name,
                        address = address,
                        latitude = lat,
                        longitude = lon,
                        mapsUrl = mapsUri,
                        category = category,
                        ratingLabel = rating
                    )
                )
            }
            ConnectorResult.Success(MapsSearchOutcome("Google Places", results))
        } catch (e: Exception) {
            AppLog.w(TAG, "searchGooglePlaces error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Could not reach Google Places API.")
        } finally {
            conn?.disconnect()
        }
    }

    private fun searchNominatim(query: String): ConnectorResult<MapsSearchOutcome> {
        var conn: HttpURLConnection? = null
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            conn = openHttps("https://nominatim.openstreetmap.org/search?format=jsonv2&q=$encoded&limit=8&addressdetails=0", "GET")
            conn.setRequestProperty("User-Agent", "DuneAndroidApp/1.0")
            val code = conn.responseCode
            val body = readHttpBody(conn)
            if (code !in 200..299) {
                return ConnectorResult.Error("Maps search failed (HTTP $code).", code)
            }
            val arr = JSONArray(body)
            val results = ArrayList<MapsPlaceResult>(arr.length())
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                val lat = p.optString("lat").toDoubleOrNull() ?: 0.0
                val lon = p.optString("lon").toDoubleOrNull() ?: 0.0
                val displayName = p.optString("display_name")
                val name = p.optString("name").ifBlank { displayName.substringBefore(',').trim() }
                val type = p.optString("type").replace('_', ' ').replaceFirstChar { it.uppercase() }
                results.add(
                    MapsPlaceResult(
                        name = name.ifBlank { query },
                        address = displayName,
                        latitude = lat,
                        longitude = lon,
                        mapsUrl = buildGoogleMapsSearchUrl("$lat,$lon"),
                        category = type
                    )
                )
            }
            ConnectorResult.Success(MapsSearchOutcome("OpenStreetMap Live", results))
        } catch (e: Exception) {
            AppLog.w(TAG, "searchNominatim error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Unable to reach live maps search. Check your connection.")
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        private const val TAG = "MapsConnector"

        fun buildGoogleMapsSearchUrl(query: String): String =
            "https://www.google.com/maps/search/?api=1&query=${URLEncoder.encode(query.trim(), "UTF-8")}"

        fun buildGoogleMapsDirectionsUrl(destination: String): String =
            "https://www.google.com/maps/dir/?api=1&destination=${URLEncoder.encode(destination.trim(), "UTF-8")}"
    }
}
