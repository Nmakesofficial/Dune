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

data class EmailAttachmentMeta(
    val attachmentId: String,
    val filename: String,
    val mimeType: String,
    val sizeBytes: Long
)

data class EmailDraftSummary(
    val draftId: String,
    val messageId: String,
    val to: String,
    val subject: String,
    val snippet: String
)

data class EmailDetailResult(
    val id: String,
    val threadId: String,
    val from: String,
    val to: String,
    val subject: String,
    val dateLabel: String,
    val body: String,
    val messageIdHeader: String = "",
    val attachments: List<EmailAttachmentMeta> = emptyList()
)

data class SpreadsheetMetadataResult(
    val id: String,
    val title: String,
    val sheetTitles: List<String>,
    val url: String
)

data class SentEmailResult(
    val messageId: String,
    val threadId: String,
    val to: String,
    val subject: String
)

data class ReadDocResult(
    val id: String,
    val title: String,
    val content: String,
    val truncated: Boolean,
    val url: String
)

data class ReadSheetResult(
    val id: String,
    val range: String,
    val values: List<List<String>>,
    val url: String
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

    suspend fun readEmail(
        accessToken: String,
        messageId: String
    ): EmailDetailResult = withContext(Dispatchers.IO) {
        val cleanId = messageId.trim()
        require(cleanId.isNotEmpty()) { "Email message ID is required." }
        val resp = request(
            method = "GET",
            url = "$gmailBaseUrl/messages/${encode(cleanId)}?format=full",
            accessToken = accessToken
        )
        parseEmailDetail(JSONObject(resp), cleanId)
    }

    suspend fun readThread(
        accessToken: String,
        threadId: String
    ): List<EmailDetailResult> = withContext(Dispatchers.IO) {
        val cleanId = threadId.trim()
        require(cleanId.isNotEmpty()) { "Gmail thread ID is required." }
        val resp = request(
            method = "GET",
            url = "$gmailBaseUrl/threads/${encode(cleanId)}?format=full",
            accessToken = accessToken
        )
        val messages = JSONObject(resp).optJSONArray("messages") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until minOf(messages.length(), 20)) {
                val msg = messages.optJSONObject(i) ?: continue
                add(parseEmailDetail(msg, msg.optString("id")))
            }
        }
    }

    suspend fun listDrafts(
        accessToken: String,
        maxResults: Int = 10
    ): List<EmailDraftSummary> = withContext(Dispatchers.IO) {
        val capped = maxResults.coerceIn(1, 20)
        val resp = request(
            method = "GET",
            url = "$gmailBaseUrl/drafts?maxResults=$capped",
            accessToken = accessToken
        )
        val drafts = JSONObject(resp).optJSONArray("drafts") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until minOf(drafts.length(), capped)) {
                val d = drafts.optJSONObject(i) ?: continue
                val draftId = d.optString("id").trim()
                if (draftId.isEmpty()) continue
                val detailResp = runCatching {
                    request("GET", "$gmailBaseUrl/drafts/${encode(draftId)}?format=metadata", accessToken)
                }.getOrNull() ?: continue
                val msg = JSONObject(detailResp).optJSONObject("message") ?: continue
                val headers = msg.optJSONObject("payload")?.optJSONArray("headers") ?: JSONArray()
                var to = ""
                var subject = "(No subject)"
                for (j in 0 until headers.length()) {
                    val h = headers.optJSONObject(j) ?: continue
                    when (h.optString("name").lowercase()) {
                        "to" -> to = h.optString("value").trim()
                        "subject" -> subject = h.optString("value").trim().ifBlank { "(No subject)" }
                    }
                }
                add(
                    EmailDraftSummary(
                        draftId = draftId,
                        messageId = msg.optString("id"),
                        to = to,
                        subject = subject,
                        snippet = msg.optString("snippet").trim()
                    )
                )
            }
        }
    }

    suspend fun updateDraftEmail(
        accessToken: String,
        draftId: String,
        to: String,
        subject: String,
        body: String
    ): CreatedDraftResult = withContext(Dispatchers.IO) {
        val cleanDraftId = draftId.trim()
        require(cleanDraftId.isNotEmpty()) { "Draft ID is required." }
        val cleanTo = sanitizeHeader(to)
        val cleanSubject = sanitizeHeader(subject).ifBlank { "Draft from Dune" }
        require(cleanTo.contains('@') && cleanTo.contains('.')) {
            "Enter a valid recipient email address."
        }
        val rawEncoded = buildRawMime(to = cleanTo, subject = cleanSubject, body = body)
        val payload = JSONObject().put(
            "id", cleanDraftId
        ).put(
            "message", JSONObject().put("raw", rawEncoded)
        ).toString()
        val resp = request(
            method = "PUT",
            url = "$gmailBaseUrl/drafts/${encode(cleanDraftId)}",
            accessToken = accessToken,
            body = payload
        )
        val id = JSONObject(resp).optString("id").trim().ifBlank { cleanDraftId }
        CreatedDraftResult(draftId = id, to = cleanTo, subject = cleanSubject)
    }

    suspend fun deleteDraftEmail(
        accessToken: String,
        draftId: String
    ) = withContext(Dispatchers.IO) {
        val cleanDraftId = draftId.trim()
        require(cleanDraftId.isNotEmpty()) { "Draft ID is required." }
        request(
            method = "DELETE",
            url = "$gmailBaseUrl/drafts/${encode(cleanDraftId)}",
            accessToken = accessToken
        )
    }

    suspend fun replyEmail(
        accessToken: String,
        messageId: String,
        body: String,
        overrideTo: String = ""
    ): SentEmailResult = withContext(Dispatchers.IO) {
        val original = readEmail(accessToken, messageId)
        val targetTo = sanitizeHeader(overrideTo.ifBlank { original.from })
        val replySubject = sanitizeHeader(
            if (original.subject.startsWith("Re:", ignoreCase = true)) original.subject else "Re: ${original.subject}"
        )
        require(targetTo.contains('@')) { "Could not determine recipient address for reply." }
        require(body.isNotBlank()) { "Reply body cannot be empty." }
        val rawEncoded = buildRawMime(
            to = targetTo,
            subject = replySubject,
            body = body,
            inReplyTo = original.messageIdHeader
        )
        val payload = JSONObject().put("raw", rawEncoded).apply {
            if (original.threadId.isNotBlank()) put("threadId", original.threadId)
        }.toString()
        val resp = request(
            method = "POST",
            url = "$gmailBaseUrl/messages/send",
            accessToken = accessToken,
            body = payload
        )
        val obj = JSONObject(resp)
        SentEmailResult(
            messageId = obj.optString("id"),
            threadId = obj.optString("threadId", original.threadId),
            to = targetTo,
            subject = replySubject
        )
    }

    suspend fun forwardEmail(
        accessToken: String,
        messageId: String,
        to: String,
        note: String = ""
    ): SentEmailResult = withContext(Dispatchers.IO) {
        val original = readEmail(accessToken, messageId)
        val cleanTo = sanitizeHeader(to)
        require(cleanTo.contains('@') && cleanTo.contains('.')) {
            "Enter a valid recipient email address."
        }
        val fwdSubject = sanitizeHeader(
            if (original.subject.startsWith("Fwd:", ignoreCase = true)) original.subject else "Fwd: ${original.subject}"
        )
        val combinedBody = buildString {
            if (note.isNotBlank()) {
                append(note.trim()).append("\n\n")
            }
            append("---------- Forwarded message ----------\n")
            append("From: ").append(original.from).append('\n')
            if (original.dateLabel.isNotBlank()) append("Date: ").append(original.dateLabel).append('\n')
            append("Subject: ").append(original.subject).append("\n\n")
            append(original.body)
        }
        sendEmail(accessToken = accessToken, to = cleanTo, subject = fwdSubject, body = combinedBody)
    }

    private fun parseEmailDetail(obj: JSONObject, fallbackId: String): EmailDetailResult {
        val payload = obj.optJSONObject("payload")
        val headers = payload?.optJSONArray("headers") ?: JSONArray()
        var from = ""
        var to = ""
        var subject = "(No subject)"
        var date = ""
        var messageIdHeader = ""
        for (i in 0 until headers.length()) {
            val h = headers.optJSONObject(i) ?: continue
            when (h.optString("name").lowercase()) {
                "from" -> from = h.optString("value").trim()
                "to" -> to = h.optString("value").trim()
                "subject" -> subject = h.optString("value").trim().ifBlank { "(No subject)" }
                "date" -> date = h.optString("value").trim().take(32)
                "message-id" -> messageIdHeader = h.optString("value").trim()
            }
        }
        val body = extractGmailBody(payload)
            .ifBlank { obj.optString("snippet").trim() }
            .take(10_000)
        val attachments = mutableListOf<EmailAttachmentMeta>()
        collectAttachments(payload, attachments)
        return EmailDetailResult(
            id = obj.optString("id", fallbackId),
            threadId = obj.optString("threadId"),
            from = from.ifBlank { "Unknown sender" },
            to = to,
            subject = subject,
            dateLabel = date,
            body = body,
            messageIdHeader = messageIdHeader,
            attachments = attachments
        )
    }

    private fun collectAttachments(payload: JSONObject?, out: MutableList<EmailAttachmentMeta>) {
        if (payload == null) return
        val filename = payload.optString("filename").trim()
        val attId = payload.optJSONObject("body")?.optString("attachmentId")?.trim().orEmpty()
        if (filename.isNotEmpty() && attId.isNotEmpty()) {
            out.add(
                EmailAttachmentMeta(
                    attachmentId = attId,
                    filename = filename,
                    mimeType = payload.optString("mimeType", "application/octet-stream"),
                    sizeBytes = payload.optJSONObject("body")?.optLong("size", 0L) ?: 0L
                )
            )
        }
        val parts = payload.optJSONArray("parts") ?: return
        for (i in 0 until parts.length()) {
            collectAttachments(parts.optJSONObject(i), out)
        }
    }

    private fun buildRawMime(
        to: String,
        subject: String,
        body: String,
        inReplyTo: String = ""
    ): String {
        val mimeMessage = buildString {
            append("To: ").append(to).append("\r\n")
            append("Subject: ").append(subject).append("\r\n")
            val cleanReplyTo = sanitizeHeader(inReplyTo)
            if (cleanReplyTo.isNotBlank()) {
                append("In-Reply-To: ").append(cleanReplyTo).append("\r\n")
                append("References: ").append(cleanReplyTo).append("\r\n")
            }
            append("Content-Type: text/plain; charset=\"UTF-8\"\r\n")
            append("\r\n")
            append(body.trim())
        }
        return Base64.encodeToString(
            mimeMessage.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
    }

    suspend fun sendEmail(
        accessToken: String,
        to: String,
        subject: String,
        body: String
    ): SentEmailResult = withContext(Dispatchers.IO) {
        val cleanTo = sanitizeHeader(to)
        val cleanSubject = sanitizeHeader(subject).ifBlank { "Message from Dune" }
        require(cleanTo.contains('@') && cleanTo.contains('.')) {
            "Enter a valid recipient email address."
        }
        require(body.isNotBlank()) { "Email body cannot be empty." }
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
        val payload = JSONObject().put("raw", rawEncoded).toString()
        val resp = request(
            method = "POST",
            url = "$gmailBaseUrl/messages/send",
            accessToken = accessToken,
            body = payload
        )
        val obj = JSONObject(resp)
        SentEmailResult(
            messageId = obj.optString("id"),
            threadId = obj.optString("threadId"),
            to = cleanTo,
            subject = cleanSubject
        )
    }

    private fun extractGmailBody(payload: JSONObject?): String {
        if (payload == null) return ""
        val mime = payload.optString("mimeType").lowercase()
        val data = payload.optJSONObject("body")?.optString("data").orEmpty()
        if (data.isNotBlank() && (mime.startsWith("text/plain") || mime.startsWith("text/html") || payload.optJSONArray("parts") == null)) {
            val decoded = decodeGmailBase64(data)
            return if (mime.startsWith("text/html")) stripSimpleHtml(decoded) else decoded
        }
        val parts = payload.optJSONArray("parts") ?: return ""
        var htmlFallback = ""
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val pMime = part.optString("mimeType").lowercase()
            if (pMime.startsWith("text/plain")) {
                val pData = part.optJSONObject("body")?.optString("data").orEmpty()
                if (pData.isNotBlank()) return decodeGmailBase64(pData)
            }
            if (pMime.startsWith("text/html") && htmlFallback.isEmpty()) {
                val pData = part.optJSONObject("body")?.optString("data").orEmpty()
                if (pData.isNotBlank()) htmlFallback = stripSimpleHtml(decodeGmailBase64(pData))
            }
            if (pMime.startsWith("multipart/")) {
                val nested = extractGmailBody(part)
                if (nested.isNotBlank()) return nested
            }
        }
        return htmlFallback
    }

    private fun decodeGmailBase64(encoded: String): String = runCatching {
        val normalized = encoded.replace('-', '+').replace('_', '/').trim()
        val bytes = Base64.decode(normalized, Base64.DEFAULT)
        String(bytes, Charsets.UTF_8)
    }.getOrDefault("")

    private fun stripSimpleHtml(html: String): String = html
        .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
        .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>"), "\n")
        .replace(Regex("<[^>]+>"), " ")
        .replace(Regex("[ \\t]+"), " ")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()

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

    suspend fun findDocs(
        accessToken: String,
        query: String = "",
        pageSize: Int = 10
    ): List<WorkspaceDocItem> = withContext(Dispatchers.IO) {
        val clean = query.trim().replace("'", "\\'")
        val filter = buildString {
            append("mimeType = '$DOC_MIME' and trashed = false")
            if (clean.isNotEmpty()) append(" and name contains '$clean'")
        }
        val url = "$driveBaseUrl/files?q=${encode(filter)}&orderBy=modifiedTime%20desc&pageSize=${pageSize.coerceIn(1, 25)}&fields=files(id,name,webViewLink,modifiedTime)"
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

    suspend fun readDocument(
        accessToken: String,
        documentId: String
    ): ReadDocResult = withContext(Dispatchers.IO) {
        val cleanId = documentId.trim()
        require(cleanId.isNotEmpty()) { "Document ID is required." }
        val resp = request(
            method = "GET",
            url = "$docsBaseUrl/documents/${encode(cleanId)}",
            accessToken = accessToken
        )
        val obj = JSONObject(resp)
        val title = obj.optString("title").ifBlank { "Untitled Doc" }
        val sb = StringBuilder()
        val bodyContent = obj.optJSONObject("body")?.optJSONArray("content") ?: JSONArray()
        for (i in 0 until bodyContent.length()) {
            val elem = bodyContent.optJSONObject(i) ?: continue
            val para = elem.optJSONObject("paragraph") ?: continue
            val pElements = para.optJSONArray("elements") ?: continue
            for (j in 0 until pElements.length()) {
                val text = pElements.optJSONObject(j)?.optJSONObject("textRun")?.optString("content").orEmpty()
                if (text.isNotEmpty()) sb.append(text)
            }
        }
        val full = sb.toString()
        ReadDocResult(
            id = cleanId,
            title = title,
            content = full.take(10_000),
            truncated = full.length > 10_000,
            url = "https://docs.google.com/document/d/$cleanId/edit"
        )
    }

    suspend fun appendTextToDocument(
        accessToken: String,
        documentId: String,
        text: String
    ): CreatedDocResult = withContext(Dispatchers.IO) {
        val cleanId = documentId.trim()
        require(cleanId.isNotEmpty()) { "Document ID is required." }
        require(text.isNotBlank()) { "Text to append cannot be empty." }
        val docResp = request(
            method = "GET",
            url = "$docsBaseUrl/documents/${encode(cleanId)}",
            accessToken = accessToken
        )
        val obj = JSONObject(docResp)
        val title = obj.optString("title").ifBlank { "Untitled Doc" }
        val bodyContent = obj.optJSONObject("body")?.optJSONArray("content") ?: JSONArray()
        var endIndex = 1
        if (bodyContent.length() > 0) {
            val last = bodyContent.optJSONObject(bodyContent.length() - 1)
            endIndex = (last?.optInt("endIndex", 2) ?: 2) - 1
            if (endIndex < 1) endIndex = 1
        }
        val prefix = if (endIndex > 1) "\n" else ""
        val batch = JSONObject().put(
            "requests",
            JSONArray().put(
                JSONObject().put(
                    "insertText",
                    JSONObject()
                        .put("location", JSONObject().put("index", endIndex))
                        .put("text", prefix + text.trim())
                )
            )
        ).toString()
        request(
            method = "POST",
            url = "$docsBaseUrl/documents/${encode(cleanId)}:batchUpdate",
            accessToken = accessToken,
            body = batch
        )
        CreatedDocResult(
            id = cleanId,
            title = title,
            url = "https://docs.google.com/document/d/$cleanId/edit"
        )
    }

    suspend fun insertTextInDocument(
        accessToken: String,
        documentId: String,
        text: String,
        index: Int = 1
    ): CreatedDocResult = withContext(Dispatchers.IO) {
        val cleanId = documentId.trim()
        require(cleanId.isNotEmpty()) { "Document ID is required." }
        require(text.isNotBlank()) { "Text to insert cannot be empty." }
        val safeIndex = index.coerceAtLeast(1)
        val batch = JSONObject().put(
            "requests",
            JSONArray().put(
                JSONObject().put(
                    "insertText",
                    JSONObject()
                        .put("location", JSONObject().put("index", safeIndex))
                        .put("text", text)
                )
            )
        ).toString()
        request(
            method = "POST",
            url = "$docsBaseUrl/documents/${encode(cleanId)}:batchUpdate",
            accessToken = accessToken,
            body = batch
        )
        CreatedDocResult(
            id = cleanId,
            title = cleanId,
            url = "https://docs.google.com/document/d/$cleanId/edit"
        )
    }

    suspend fun replaceTextInDocument(
        accessToken: String,
        documentId: String,
        findText: String,
        replaceWith: String,
        matchCase: Boolean = true
    ): Pair<CreatedDocResult, Int> = withContext(Dispatchers.IO) {
        val cleanId = documentId.trim()
        require(cleanId.isNotEmpty()) { "Document ID is required." }
        require(findText.isNotEmpty()) { "Text to find cannot be empty." }
        val batch = JSONObject().put(
            "requests",
            JSONArray().put(
                JSONObject().put(
                    "replaceAllText",
                    JSONObject()
                        .put(
                            "containsText",
                            JSONObject()
                                .put("text", findText)
                                .put("matchCase", matchCase)
                        )
                        .put("replaceText", replaceWith)
                )
            )
        ).toString()
        val resp = request(
            method = "POST",
            url = "$docsBaseUrl/documents/${encode(cleanId)}:batchUpdate",
            accessToken = accessToken,
            body = batch
        )
        val count = JSONObject(resp).optJSONArray("replies")
            ?.optJSONObject(0)
            ?.optJSONObject("replaceAllText")
            ?.optInt("occurrencesChanged", 0) ?: 0
        CreatedDocResult(
            id = cleanId,
            title = cleanId,
            url = "https://docs.google.com/document/d/$cleanId/edit"
        ) to count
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

    suspend fun findSpreadsheets(
        accessToken: String,
        query: String = "",
        pageSize: Int = 10
    ): List<WorkspaceSheetItem> = withContext(Dispatchers.IO) {
        val clean = query.trim().replace("'", "\\'")
        val filter = buildString {
            append("mimeType = '$SHEET_MIME' and trashed = false")
            if (clean.isNotEmpty()) append(" and name contains '$clean'")
        }
        val url = "$driveBaseUrl/files?q=${encode(filter)}&orderBy=modifiedTime%20desc&pageSize=${pageSize.coerceIn(1, 25)}&fields=files(id,name,webViewLink,modifiedTime)"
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

    suspend fun readSpreadsheetValues(
        accessToken: String,
        spreadsheetId: String,
        range: String = "Sheet1!A1:Z100"
    ): ReadSheetResult = withContext(Dispatchers.IO) {
        val cleanId = spreadsheetId.trim()
        require(cleanId.isNotEmpty()) { "Spreadsheet ID is required." }
        val cleanRange = range.trim().ifBlank { "Sheet1!A1:Z100" }
        val resp = request(
            method = "GET",
            url = "$sheetsBaseUrl/spreadsheets/${encode(cleanId)}/values/${encode(cleanRange)}",
            accessToken = accessToken
        )
        val obj = JSONObject(resp)
        val rowsArr = obj.optJSONArray("values") ?: JSONArray()
        val rows = buildList {
            for (i in 0 until minOf(rowsArr.length(), 100)) {
                val rowArr = rowsArr.optJSONArray(i) ?: continue
                add(List(minOf(rowArr.length(), 30)) { col -> rowArr.optString(col) })
            }
        }
        ReadSheetResult(
            id = cleanId,
            range = obj.optString("range", cleanRange),
            values = rows,
            url = "https://docs.google.com/spreadsheets/d/$cleanId/edit"
        )
    }

    suspend fun writeSpreadsheetValues(
        accessToken: String,
        spreadsheetId: String,
        range: String,
        rows: List<List<String>>
    ) = withContext(Dispatchers.IO) {
        val cleanId = spreadsheetId.trim()
        require(cleanId.isNotEmpty()) { "Spreadsheet ID is required." }
        val cleanRange = range.trim().ifBlank { "Sheet1!A1" }
        require(rows.isNotEmpty()) { "Provide at least one row of values." }
        val valuesArr = JSONArray().apply {
            rows.forEach { row -> put(JSONArray(row)) }
        }
        val payload = JSONObject()
            .put("range", cleanRange)
            .put("majorDimension", "ROWS")
            .put("values", valuesArr)
            .toString()
        request(
            method = "PUT",
            url = "$sheetsBaseUrl/spreadsheets/${encode(cleanId)}/values/${encode(cleanRange)}?valueInputOption=USER_ENTERED",
            accessToken = accessToken,
            body = payload
        )
    }

    suspend fun getSpreadsheetMetadata(
        accessToken: String,
        spreadsheetId: String
    ): SpreadsheetMetadataResult = withContext(Dispatchers.IO) {
        val cleanId = spreadsheetId.trim()
        require(cleanId.isNotEmpty()) { "Spreadsheet ID is required." }
        val resp = request(
            method = "GET",
            url = "$sheetsBaseUrl/spreadsheets/${encode(cleanId)}?fields=spreadsheetId,properties.title,spreadsheetUrl,sheets.properties.title",
            accessToken = accessToken
        )
        val obj = JSONObject(resp)
        val title = obj.optJSONObject("properties")?.optString("title").orEmpty().ifBlank { "Untitled Sheet" }
        val sheetsArr = obj.optJSONArray("sheets") ?: JSONArray()
        val sheetTitles = buildList {
            for (i in 0 until sheetsArr.length()) {
                val t = sheetsArr.optJSONObject(i)?.optJSONObject("properties")?.optString("title").orEmpty().trim()
                if (t.isNotEmpty()) add(t)
            }
        }
        val url = obj.optString("spreadsheetUrl").takeIf { it.isNotBlank() }
            ?: "https://docs.google.com/spreadsheets/d/$cleanId/edit"
        SpreadsheetMetadataResult(id = cleanId, title = title, sheetTitles = sheetTitles, url = url)
    }

    suspend fun addSheetTab(
        accessToken: String,
        spreadsheetId: String,
        sheetTitle: String
    ): String = withContext(Dispatchers.IO) {
        val cleanId = spreadsheetId.trim()
        val cleanTitle = sheetTitle.trim().take(100)
        require(cleanId.isNotEmpty()) { "Spreadsheet ID is required." }
        require(cleanTitle.isNotEmpty()) { "Sheet tab title is required." }
        val payload = JSONObject().put(
            "requests",
            JSONArray().put(
                JSONObject().put(
                    "addSheet",
                    JSONObject().put("properties", JSONObject().put("title", cleanTitle))
                )
            )
        ).toString()
        request(
            method = "POST",
            url = "$sheetsBaseUrl/spreadsheets/${encode(cleanId)}:batchUpdate",
            accessToken = accessToken,
            body = payload
        )
        cleanTitle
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
                throw GoogleWorkspaceHttpException(code, "Google Workspace API ($code): ${msg ?: text.take(220)}")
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
