package com.example.data

import com.example.model.DevAgentProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

data class DriveFileEntry(
    val id: String,
    val name: String,
    val mimeType: String,
    val webViewLink: String? = null,
    val modifiedTime: String? = null,
    val sizeBytes: Long? = null
)

data class DriveWorkspaceSyncResult(
    val workspaceFolderId: String,
    val projectFolderId: String,
    val projectFolderUrl: String,
    val syncedFilesCount: Int,
    val notebookFileId: String? = null,
    val notebookName: String? = null,
    val colabUrl: String? = null
)

/**
 * Real Google Drive REST API v3 client for storing, listing, and reading cloud workspaces,
 * Python modules, and `.ipynb` notebooks instead of keeping a local device runtime.
 */
class GoogleDriveWorkspaceService(
    private val apiBaseUrl: String = DEFAULT_API_BASE_URL,
    private val uploadBaseUrl: String = DEFAULT_UPLOAD_BASE_URL,
    private val allowInsecureLoopbackForTest: Boolean = false
) {
    companion object {
        const val DEFAULT_API_BASE_URL = "https://www.googleapis.com/drive/v3"
        const val DEFAULT_UPLOAD_BASE_URL = "https://www.googleapis.com/upload/drive/v3"
        const val WORKSPACE_ROOT_FOLDER = "Dune Workspace"
        private const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
        private const val IPYNB_MIME_TYPE = "application/x-ipynb+json"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
    }

    init {
        validateEndpointUrl(apiBaseUrl)
        validateEndpointUrl(uploadBaseUrl)
    }

    suspend fun ensureWorkspaceFolder(accessToken: String): String =
        ensureFolder(accessToken = accessToken, folderName = WORKSPACE_ROOT_FOLDER, parentId = null)

    suspend fun ensureFolder(
        accessToken: String,
        folderName: String,
        parentId: String? = null
    ): String = withContext(Dispatchers.IO) {
        val cleanName = folderName.trim().ifBlank { WORKSPACE_ROOT_FOLDER }
        val escapedName = escapeDriveQueryLiteral(cleanName)
        val query = buildString {
            append("name = '$escapedName'")
            append(" and mimeType = '$FOLDER_MIME_TYPE'")
            append(" and trashed = false")
            if (!parentId.isNullOrBlank()) {
                append(" and '${escapeDriveQueryLiteral(parentId)}' in parents")
            }
        }
        val encodedQ = URLEncoder.encode(query, Charsets.UTF_8.name())
        val searchJson = executeJsonRequest(
            method = "GET",
            urlString = "$apiBaseUrl/files?q=$encodedQ&spaces=drive&pageSize=1&fields=files(id,name,webViewLink)",
            accessToken = accessToken,
            bodyBytes = null,
            contentType = null
        )
        val existing = JSONObject(searchJson).optJSONArray("files")?.optJSONObject(0)
        val existingId = existing?.optString("id")?.trim().orEmpty()
        if (existingId.isNotEmpty()) {
            return@withContext existingId
        }

        val payload = JSONObject().apply {
            put("name", cleanName)
            put("mimeType", FOLDER_MIME_TYPE)
            if (!parentId.isNullOrBlank()) {
                put("parents", JSONArray().put(parentId))
            }
        }.toString()

        val createdJson = executeJsonRequest(
            method = "POST",
            urlString = "$apiBaseUrl/files?fields=id,name,webViewLink",
            accessToken = accessToken,
            bodyBytes = payload.toByteArray(Charsets.UTF_8),
            contentType = "application/json; charset=UTF-8"
        )
        JSONObject(createdJson).optString("id").trim().also { id ->
            if (id.isEmpty()) throw IOException("Google Drive did not return a folder ID.")
        }
    }

    suspend fun uploadOrUpdateFile(
        accessToken: String,
        fileName: String,
        content: String,
        mimeType: String,
        parentFolderId: String
    ): DriveFileEntry = withContext(Dispatchers.IO) {
        val cleanName = fileName.trim().ifBlank { "untitled.txt" }
        val existingId = findFileIdInFolder(accessToken, cleanName, parentFolderId)
        val boundary = "dune_drive_${UUID.randomUUID().toString().replace("-", "")}"

        val metadata = JSONObject().apply {
            put("name", cleanName)
            put("mimeType", mimeType)
            if (existingId == null) {
                put("parents", JSONArray().put(parentFolderId))
            }
        }.toString()

        val multipartBody = buildString {
            append("--").append(boundary).append("\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata).append("\r\n")
            append("--").append(boundary).append("\r\n")
            append("Content-Type: ").append(mimeType).append("; charset=UTF-8\r\n\r\n")
            append(content).append("\r\n")
            append("--").append(boundary).append("--\r\n")
        }.toByteArray(Charsets.UTF_8)

        val url = if (existingId == null) {
            "$uploadBaseUrl/files?uploadType=multipart&fields=id,name,mimeType,webViewLink,modifiedTime,size"
        } else {
            "$uploadBaseUrl/files/${URLEncoder.encode(existingId, Charsets.UTF_8.name())}?uploadType=multipart&fields=id,name,mimeType,webViewLink,modifiedTime,size"
        }

        val responseJson = executeJsonRequest(
            method = if (existingId == null) "POST" else "PATCH",
            urlString = url,
            accessToken = accessToken,
            bodyBytes = multipartBody,
            contentType = "multipart/related; boundary=$boundary"
        )
        parseDriveFileEntry(JSONObject(responseJson))
    }

    suspend fun syncDevProject(
        accessToken: String,
        project: DevAgentProject
    ): DriveWorkspaceSyncResult {
        val workspaceId = ensureWorkspaceFolder(accessToken)
        val projectFolderName = project.projectName
            .replace(Regex("[\\\\/:*?\"<>|]+"), "_")
            .trim()
            .ifBlank { "DuneProject" }
            .take(48)
        val projectFolderId = ensureFolder(
            accessToken = accessToken,
            folderName = projectFolderName,
            parentId = workspaceId
        )

        var uploadedCount = 0
        var primaryNotebookEntry: DriveFileEntry? = null

        for (file in project.files) {
            val flattenedPath = file.path.trimStart('/').replace('/', '_')
                .ifBlank { "source.txt" }
            val mime = guessMimeType(flattenedPath)
            val entry = uploadOrUpdateFile(
                accessToken = accessToken,
                fileName = flattenedPath,
                content = file.content,
                mimeType = mime,
                parentFolderId = projectFolderId
            )
            uploadedCount++
            if (flattenedPath.endsWith(".ipynb", ignoreCase = true) && primaryNotebookEntry == null) {
                primaryNotebookEntry = entry
            }
        }

        if (primaryNotebookEntry == null && NotebookFormatConverter.isPythonOrNotebookProject(project)) {
            val slug = projectFolderName.lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "dune_notebook" }
                .take(32)
            val notebookName = "$slug.ipynb"
            val notebookJson = NotebookFormatConverter.fromDevProject(project)
            primaryNotebookEntry = uploadOrUpdateFile(
                accessToken = accessToken,
                fileName = notebookName,
                content = notebookJson,
                mimeType = IPYNB_MIME_TYPE,
                parentFolderId = projectFolderId
            )
            uploadedCount++
        }

        val notebookId = primaryNotebookEntry?.id
        return DriveWorkspaceSyncResult(
            workspaceFolderId = workspaceId,
            projectFolderId = projectFolderId,
            projectFolderUrl = "https://drive.google.com/drive/folders/$projectFolderId",
            syncedFilesCount = uploadedCount,
            notebookFileId = notebookId,
            notebookName = primaryNotebookEntry?.name,
            colabUrl = notebookId?.let { NotebookFormatConverter.buildColabUrl(it) }
        )
    }

    suspend fun listWorkspaceFiles(
        accessToken: String,
        folderId: String? = null,
        pageSize: Int = 25
    ): List<DriveFileEntry> = withContext(Dispatchers.IO) {
        val targetFolderId = folderId ?: ensureWorkspaceFolder(accessToken)
        val query = "'${escapeDriveQueryLiteral(targetFolderId)}' in parents and trashed = false"
        val encodedQ = URLEncoder.encode(query, Charsets.UTF_8.name())
        val cappedPage = pageSize.coerceIn(1, 100)
        val json = executeJsonRequest(
            method = "GET",
            urlString = "$apiBaseUrl/files?q=$encodedQ&orderBy=modifiedTime%20desc&pageSize=$cappedPage&fields=files(id,name,mimeType,webViewLink,modifiedTime,size)",
            accessToken = accessToken,
            bodyBytes = null,
            contentType = null
        )
        val arr = JSONObject(json).optJSONArray("files") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(parseDriveFileEntry(obj))
            }
        }
    }

    suspend fun readFileContent(
        accessToken: String,
        fileId: String
    ): String = withContext(Dispatchers.IO) {
        val cleanId = fileId.trim()
        require(cleanId.isNotEmpty()) { "Drive file ID is blank." }
        executeJsonRequest(
            method = "GET",
            urlString = "$apiBaseUrl/files/${URLEncoder.encode(cleanId, Charsets.UTF_8.name())}?alt=media",
            accessToken = accessToken,
            bodyBytes = null,
            contentType = null
        )
    }

    suspend fun searchFiles(
        accessToken: String,
        query: String = "",
        mimeTypeFilter: String? = null,
        pageSize: Int = 20
    ): List<DriveFileEntry> = withContext(Dispatchers.IO) {
        val cleanQuery = escapeDriveQueryLiteral(query.trim())
        val filter = buildString {
            append("trashed = false")
            if (cleanQuery.isNotEmpty()) append(" and name contains '$cleanQuery'")
            if (!mimeTypeFilter.isNullOrBlank()) {
                append(" and mimeType = '${escapeDriveQueryLiteral(mimeTypeFilter.trim())}'")
            }
        }
        val encodedQ = URLEncoder.encode(filter, Charsets.UTF_8.name())
        val cappedPage = pageSize.coerceIn(1, 50)
        val json = executeJsonRequest(
            method = "GET",
            urlString = "$apiBaseUrl/files?q=$encodedQ&orderBy=modifiedTime%20desc&pageSize=$cappedPage&fields=files(id,name,mimeType,webViewLink,modifiedTime,size)",
            accessToken = accessToken,
            bodyBytes = null,
            contentType = null
        )
        val arr = JSONObject(json).optJSONArray("files") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(parseDriveFileEntry(obj))
            }
        }
    }

    suspend fun exportWorkspaceFileText(
        accessToken: String,
        fileId: String,
        exportMimeType: String = "text/plain"
    ): String = withContext(Dispatchers.IO) {
        val cleanId = fileId.trim()
        require(cleanId.isNotEmpty()) { "Drive file ID is blank." }
        val encodedMime = URLEncoder.encode(exportMimeType, Charsets.UTF_8.name())
        executeJsonRequest(
            method = "GET",
            urlString = "$apiBaseUrl/files/${URLEncoder.encode(cleanId, Charsets.UTF_8.name())}/export?mimeType=$encodedMime",
            accessToken = accessToken,
            bodyBytes = null,
            contentType = null
        )
    }

    suspend fun renameFile(
        accessToken: String,
        fileId: String,
        newName: String
    ): DriveFileEntry = withContext(Dispatchers.IO) {
        val cleanId = fileId.trim()
        val cleanName = newName.trim()
        require(cleanId.isNotEmpty() && cleanName.isNotEmpty()) { "File ID and new name are required." }
        val body = JSONObject().put("name", cleanName).toString().toByteArray(Charsets.UTF_8)
        val resp = executeJsonRequest(
            method = "PATCH",
            urlString = "$apiBaseUrl/files/${URLEncoder.encode(cleanId, Charsets.UTF_8.name())}?fields=id,name,mimeType,webViewLink,modifiedTime,size",
            accessToken = accessToken,
            bodyBytes = body,
            contentType = "application/json; charset=UTF-8"
        )
        parseDriveFileEntry(JSONObject(resp))
    }

    suspend fun moveFile(
        accessToken: String,
        fileId: String,
        targetFolderId: String,
        removeParentId: String? = null
    ): DriveFileEntry = withContext(Dispatchers.IO) {
        val cleanId = fileId.trim()
        val cleanTarget = targetFolderId.trim()
        require(cleanId.isNotEmpty() && cleanTarget.isNotEmpty()) { "File ID and target folder ID are required." }
        val params = buildString {
            append("addParents=").append(URLEncoder.encode(cleanTarget, Charsets.UTF_8.name()))
            if (!removeParentId.isNullOrBlank()) {
                append("&removeParents=").append(URLEncoder.encode(removeParentId.trim(), Charsets.UTF_8.name()))
            }
            append("&fields=id,name,mimeType,webViewLink,modifiedTime,size")
        }
        val resp = executeJsonRequest(
            method = "PATCH",
            urlString = "$apiBaseUrl/files/${URLEncoder.encode(cleanId, Charsets.UTF_8.name())}?$params",
            accessToken = accessToken,
            bodyBytes = "{}".toByteArray(Charsets.UTF_8),
            contentType = "application/json; charset=UTF-8"
        )
        parseDriveFileEntry(JSONObject(resp))
    }

    suspend fun deleteFile(
        accessToken: String,
        fileId: String
    ) = withContext(Dispatchers.IO) {
        val cleanId = fileId.trim()
        require(cleanId.isNotEmpty()) { "Drive file ID is blank." }
        executeJsonRequest(
            method = "DELETE",
            urlString = "$apiBaseUrl/files/${URLEncoder.encode(cleanId, Charsets.UTF_8.name())}",
            accessToken = accessToken,
            bodyBytes = null,
            contentType = null
        )
    }

    private fun findFileIdInFolder(
        accessToken: String,
        fileName: String,
        parentFolderId: String
    ): String? {
        val query = "name = '${escapeDriveQueryLiteral(fileName)}' " +
            "and '${escapeDriveQueryLiteral(parentFolderId)}' in parents and trashed = false"
        val encodedQ = URLEncoder.encode(query, Charsets.UTF_8.name())
        val response = executeJsonRequest(
            method = "GET",
            urlString = "$apiBaseUrl/files?q=$encodedQ&spaces=drive&pageSize=1&fields=files(id)",
            accessToken = accessToken,
            bodyBytes = null,
            contentType = null
        )
        return JSONObject(response)
            .optJSONArray("files")
            ?.optJSONObject(0)
            ?.optString("id")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun executeJsonRequest(
        method: String,
        urlString: String,
        accessToken: String,
        bodyBytes: ByteArray?,
        contentType: String?
    ): String {
        require(accessToken.isNotBlank()) { "Google Drive OAuth access token is empty." }
        validateEndpointUrl(urlString)
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = if (method == "PATCH") "POST" else method
            if (method == "PATCH") {
                setRequestProperty("X-HTTP-Method-Override", "PATCH")
            }
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
            if (contentType != null) {
                setRequestProperty("Content-Type", contentType)
            }
            if (bodyBytes != null) {
                doOutput = true
                setFixedLengthStreamingMode(bodyBytes.size)
            }
        }
        return try {
            if (bodyBytes != null) {
                conn.outputStream.use { out ->
                    out.write(bodyBytes)
                    out.flush()
                }
            }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val parsedMsg = runCatching {
                    JSONObject(body).optJSONObject("error")?.optString("message")
                }.getOrNull()?.takeIf { !it.isNullOrBlank() }
                val message = when (status) {
                    401 -> "Google Drive authorization expired (401). Please reconnect Google Drive. ${parsedMsg.orEmpty()}".trim()
                    403 -> "Google Drive access denied (403). Make sure the Google Drive API is enabled in Google Cloud Console. ${parsedMsg.orEmpty()}".trim()
                    else -> "Google Drive API error ($status): ${parsedMsg ?: body.take(240)}"
                }
                throw GoogleWorkspaceHttpException(status, message)
            }
            body
        } finally {
            conn.disconnect()
        }
    }

    private fun parseDriveFileEntry(obj: JSONObject): DriveFileEntry {
        val sizeVal = obj.optString("size").toLongOrNull()
        return DriveFileEntry(
            id = obj.optString("id").trim(),
            name = obj.optString("name").trim(),
            mimeType = obj.optString("mimeType").trim(),
            webViewLink = obj.optString("webViewLink").takeIf { it.isNotBlank() },
            modifiedTime = obj.optString("modifiedTime").takeIf { it.isNotBlank() },
            sizeBytes = sizeVal
        )
    }

    private fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "ipynb" -> IPYNB_MIME_TYPE
            "py" -> "text/x-python"
            "json" -> "application/json"
            "md" -> "text/markdown"
            "html" -> "text/html"
            "css" -> "text/css"
            "js", "ts", "tsx", "jsx" -> "text/javascript"
            "csv" -> "text/csv"
            else -> "text/plain"
        }
    }

    private fun escapeDriveQueryLiteral(value: String): String =
        value.replace("\\", "\\\\").replace("'", "\\'")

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
            "Drive workspace requests require an HTTPS endpoint."
        }
    }
}
