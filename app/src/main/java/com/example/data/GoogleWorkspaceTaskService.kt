package com.example.data

import android.util.Base64
import com.example.model.EmailSummaryItem
import com.example.model.WorkspaceDocItem
import com.example.model.WorkspaceSheetItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

data class CreatedDocResult(
    val id: String,
    val title: String,
    val url: String
)

data class CreatedSheetResult(
    val id: String,
    val title: String,
    val url: String
)

data class CreatedDraftResult(
    val draftId: String,
    val to: String,
    val subject: String
)

/**
 * Direct REST client for Gmail, Google Docs, and Google Sheets tasks using an OAuth 2.0
 * Bearer token obtained through [GoogleWorkspaceAuthManager].
 *
 * Security:
 * - Enforces HTTPS-only Google endpoints (with an explicit loopback flag solely for unit tests).
 * - Sanitizes CR/LF characters from email headers to prevent MIME header injection.
 * - Never persists or logs OAuth tokens, email bodies, or document contents.
 */
class GoogleWorkspaceTaskService(
    private val gmailBaseUrl: String = DEFAULT_GMAIL_BASE,
    private val docsBaseUrl: String = DEFAULT_DOCS_BASE,
    private val sheetsBaseUrl: String = DEFAULT_SHEETS_BASE,
    private val driveBaseUrl: String = DEFAULT_DRIVE_BASE,
    private val allowInsecureLoopbackForTest: Boolean = false
) {
    companion object {
        const val DEFAULT_GMAIL_BASE = "https://gmail.googleapis.com/gmail/v1/users/me"
        const val DEFAULT_DOCS_BASE = "https://docs.googleapis.com/v1"
        const val DEFAULT_SHEETS_BASE = "https://sheets.googleapis.com/v4"
        const val DEFAULT_DRIVE_BASE = "https://www.googleapis.com/drive/v3"

        private const val DOC_MIME = "application/vnd.google-apps.document"
        private const val SHEET_MIME = "application/vnd.google-apps.spreadsheet"
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val READ_TIMEOUT_MS = 30_000
    }

    init {
        validateUrl(gmailBaseUrl)
        validateUrl(docsBaseUrl)
        validateUrl(sheetsBaseUrl)
        validateUrl(driveBaseUrl)
    }

    // --- Gmail -----------------------------------------------------------------------------------

    suspend fun listRecentEmails(
        accessToken: String,
        query: String = "",
        maxResults: Int = 8
    ): List<EmailSummaryItem> = withContext(Dispatchers.IO) {
        val capped = maxResults.coerceIn(1, 20)
        val qParam = query.trim().takeIf { it.isNotEmpty() }
            ?.let { "&q=${URLEncoder.encode(it, Charsets.UTF_8.name())}" }
            .orEmpty()
        val listJson = request(
            method = "GET",
            url = "$gmailBaseUrl/messages?maxResults=$capped$qParam",
            accessToken = accessToken
        )
        val messages = JSONObject(listJson).optJSONArray("messages") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until minOf(messages.length(), capped)) {
                val id = messages.optJSONObject(i)?.optString("id")?.trim().orEmpty()
                if (id.isEmpty()) continue
                val msgJson = runCatching {
                    request(
                        method = "GET",
                        url = "$gmailBaseUrl/messages/${encode(id)}?format=metadata&metadataHeaders=From&metadataHeaders=Subject&metadataHeaders=Date",
                        accessToken = accessToken
                    )
                }.getOrNull() ?: continue
                val obj = JSONObject(msgJson)
                val headers = obj.optJSONObject("payload")?.optJSONArray("headers") ?: JSONArray()
                var from = ""
                var subject = "(No subject)"
                var date = ""
                for (j in 0 until headers.length()) {
                    val h = headers.optJSONObject(j) ?: continue
                    when (h.optString("name").lowercase()) {
                        "from" -> from = h.optString("value").trim()
                        "subject" -> subject = h.optString("value").trim().ifBlank { "(No subject)" }
                        "date" -> date = h.optString("value").trim().take(22)
                    }
                }
                add(
                    EmailSummaryItem(
                        id = id,
                        threadId = obj.optString("threadId"),
                        from = from.ifBlank { "Unknown sender" },
                        subject = subject,
                        dateLabel = date,
                        snippet = obj.optString("snippet").trim()
                    )
                )
            }
        }
    }

    suspend fun getInboxUnreadCount(accessToken: String): Int = withContext(Dispatchers.IO) {
        val resp = runCatching {
            request(
                method = "GET",
                url = "$gmailBaseUrl/labels/INBOX",
                accessToken = accessToken
            )
        }.getOrNull() ?: return@withContext 0
        JSONObject(resp).optInt("messagesUnread", 0).coerceAtLeast(0)
    }

    suspend fun createDraftEmail(
        accessToken: String,
        to: String,
        subject: String,
        body: String
    ): CreatedDraftResult = withContext(Dispatchers.IO) {
        val cleanTo = sanitizeHeader(to)
        val cleanSubject = sanitizeHeader(subject).ifBlank { "Draft from Dune" }
        require(cleanTo.contains('@') && cleanTo.contains('.')) {
            "Enter a valid recipient email address."
        }
        val mimeMessage = buildString {
            append("To: ").append(cleanTo).append("\r\n")
            append("Subject: ").append(cleanSubject).append("\r\n")
            append("Content-Type: text/plain; charset=\"UTF-8\"\r\n")
            append("\r\n")
            append(body.trim())
        }
        val rawEncoded = Base64.encodeToString(
            mimeMessage.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val payload = JSONObject().put(
            "message",
            JSONObject().put("raw", rawEncoded)
        ).toString()

        val resp = request(
            method = "POST",
            url = "$gmailBaseUrl/drafts",
            accessToken = accessToken,
            body = payload
        )
        val id = JSONObject(resp).optString("id").trim()
        CreatedDraftResult(draftId = id, to = cleanTo, subject = cleanSubject)
    }

    // --- Google Docs -----------------------------------------------------------------------------

    suspend fun listRecentDocs(
        accessToken: String,
        pageSize: Int = 10
    ): List<WorkspaceDocItem> = withContext(Dispatchers.IO) {
        val query = "mimeType = '$DOC_MIME' and trashed = false"
        val url = "$driveBaseUrl/files?q=${encode(query)}&orderBy=modifiedTime%20desc&pageSize=${pageSize.coerceIn(1, 25)}&fields=files(id,name,webViewLink,modifiedTime)"
        val resp = request(method = "GET", url = url, accessToken = accessToken)
        val files = JSONObject(resp).optJSONArray("files") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                val id = f.optString("id").trim()
                if (id.isEmpty()) continue
                add(
                    WorkspaceDocItem(
                        id = id,
                        name = f.optString("name").ifBlank { "Untitled Doc" },
                        webViewLink = f.optString("webViewLink").takeIf { it.isNotBlank() }
                            ?: "https://docs.google.com/document/d/$id/edit",
                        modifiedTime = f.optString("modifiedTime").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
    }

    suspend fun createDocument(
        accessToken: String,
        title: String,
        initialText: String = ""
    ): CreatedDocResult = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim().ifBlank { "Dune Document" }.take(120)
        val createResp = request(
            method = "POST",
            url = "$docsBaseUrl/documents",
            accessToken = accessToken,
            body = JSONObject().put("title", cleanTitle).toString()
        )
        val docId = JSONObject(createResp).optString("documentId").trim()
        if (docId.isEmpty()) throw IOException("Google Docs did not return a document ID.")

        if (initialText.isNotBlank()) {
            val batch = JSONObject().put(
                "requests",
                JSONArray().put(
                    JSONObject().put(
                        "insertText",
                        JSONObject()
                            .put("location", JSONObject().put("index", 1))
                            .put("text", initialText.trim())
                    )
                )
            ).toString()
            request(
                method = "POST",
                url = "$docsBaseUrl/documents/${encode(docId)}:batchUpdate",
                accessToken = accessToken,
                body = batch
            )
        }
        CreatedDocResult(
            id = docId,
            title = cleanTitle,
            url = "https://docs.google.com/document/d/$docId/edit"
        )
    }

    // --- Google Sheets ---------------------------------------------------------------------------

    suspend fun listRecentSpreadsheets(
        accessToken: String,
        pageSize: Int = 10
    ): List<WorkspaceSheetItem> = withContext(Dispatchers.IO) {
        val query = "mimeType = '$SHEET_MIME' and trashed = false"
        val url = "$driveBaseUrl/files?q=${encode(query)}&orderBy=modifiedTime%20desc&pageSize=${pageSize.coerceIn(1, 25)}&fields=files(id,name,webViewLink,modifiedTime)"
        val resp = request(method = "GET", url = url, accessToken = accessToken)
        val files = JSONObject(resp).optJSONArray("files") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                val id = f.optString("id").trim()
                if (id.isEmpty()) continue
                add(
                    WorkspaceSheetItem(
                        id = id,
                        name = f.optString("name").ifBlank { "Untitled Sheet" },
                        webViewLink = f.optString("webViewLink").takeIf { it.isNotBlank() }
                            ?: "https://docs.google.com/spreadsheets/d/$id/edit",
                        modifiedTime = f.optString("modifiedTime").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
    }

    suspend fun createSpreadsheet(
        accessToken: String,
        title: String,
        headers: List<String> = emptyList(),
        initialRow: List<String> = emptyList()
    ): CreatedSheetResult = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim().ifBlank { "Dune Tracker" }.take(120)
        val createResp = request(
            method = "POST",
            url = "$sheetsBaseUrl/spreadsheets",
            accessToken = accessToken,
            body = JSONObject().put(
                "properties",
                JSONObject().put("title", cleanTitle)
            ).toString()
        )
        val obj = JSONObject(createResp)
        val sheetId = obj.optString("spreadsheetId").trim()
        if (sheetId.isEmpty()) throw IOException("Google Sheets did not return a spreadsheet ID.")

        val rows = buildList {
            if (headers.any { it.isNotBlank() }) add(headers.map { it.trim() })
            if (initialRow.any { it.isNotBlank() }) add(initialRow.map { it.trim() })
        }
        if (rows.isNotEmpty()) {
            val valuesArr = JSONArray().apply {
                rows.forEach { row ->
                    put(JSONArray().apply { row.forEach { put(it) } })
                }
            }
            val body = JSONObject()
                .put("range", "Sheet1!A1")
                .put("majorDimension", "ROWS")
                .put("values", valuesArr)
                .toString()
            request(
                method = "PUT",
                url = "$sheetsBaseUrl/spreadsheets/${encode(sheetId)}/values/Sheet1!A1?valueInputOption=USER_ENTERED",
                accessToken = accessToken,
                body = body
            )
        }
        val url = obj.optString("spreadsheetUrl").takeIf { it.isNotBlank() }
            ?: "https://docs.google.com/spreadsheets/d/$sheetId/edit"
        CreatedSheetResult(id = sheetId, title = cleanTitle, url = url)
    }

    suspend fun appendSheetRow(
        accessToken: String,
        spreadsheetId: String,
        values: List<String>,
        range: String = "Sheet1!A:Z"
    ) = withContext(Dispatchers.IO) {
        val cleanId = spreadsheetId.trim()
        require(cleanId.isNotEmpty()) { "Spreadsheet ID is required." }
        val payload = JSONObject()
            .put("majorDimension", "ROWS")
            .put("values", JSONArray().put(JSONArray(values)))
            .toString()
        request(
            method = "POST",
            url = "$sheetsBaseUrl/spreadsheets/${encode(cleanId)}/values/${encode(range)}:append?valueInputOption=USER_ENTERED",
            accessToken = accessToken,
            body = payload
        )
    }

    // --- Transport helpers -----------------------------------------------------------------------

    private fun request(
        method: String,
        url: String,
        accessToken: String,
        body: String? = null
    ): String {
        require(accessToken.isNotBlank()) { "Google Workspace OAuth access token is empty." }
        validateUrl(url)
        val bodyBytes = body?.toByteArray(Charsets.UTF_8)
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
            if (bodyBytes != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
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
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val msg = runCatching {
                    JSONObject(text).optJSONObject("error")?.optString("message")
                }.getOrNull()?.takeIf { !it.isNullOrBlank() }
                throw IOException("Google Workspace API ($code): ${msg ?: text.take(220)}")
            }
            text
        } finally {
            conn.disconnect()
        }
    }

    private fun sanitizeHeader(value: String): String =
        value.replace("\r", " ").replace("\n", " ").trim().take(240)

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun validateUrl(rawUrl: String) {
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
            "Google Workspace requests require HTTPS."
        }
    }
}
