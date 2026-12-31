package com.example.data

import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/**
 * Typed model-driven [TypedConnectorToolProvider] builders for Gmail, Google Docs, and Google Sheets.
 * Reuses [GoogleWorkspaceTaskService] and [GoogleWorkspaceAuthManager]:
 * - Content returned from emails, docs, and sheets is wrapped in [UntrustedDataBoundary].
 * - Send, create, and edit operations require explicit confirmation via [ConnectorConfirmationGate].
 * - HTTP 401 invalidates the TASKS OAuth scope and asks the user to reconnect.
 */
object GoogleWorkspaceConnectorTools {

    private fun statusForTasks(tokenProvider: () -> String?, isExpiredProvider: () -> Boolean): ConnectorConnectionStatus = when {
        !tokenProvider().isNullOrBlank() -> ConnectorConnectionStatus.CONNECTED
        isExpiredProvider() -> ConnectorConnectionStatus.TOKEN_EXPIRED
        else -> ConnectorConnectionStatus.NOT_CONNECTED
    }

    private suspend fun executeWorkspaceCall(
        connector: ConnectorId,
        onTokenExpired: () -> Unit,
        block: suspend () -> ConnectorToolResult
    ): ConnectorToolResult = try {
        block()
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: GoogleWorkspaceHttpException) {
        if (e.status == 401) {
            onTokenExpired()
        }
        mapConnectorException(connector, e)
    } catch (e: Exception) {
        mapConnectorException(connector, e)
    }

    fun createGmailProvider(
        confirmationGate: ConnectorConfirmationGate,
        taskService: GoogleWorkspaceTaskService = GoogleWorkspaceTaskService(),
        tokenProvider: () -> String? = { GoogleWorkspaceAuthManager.getValidCachedTaskToken() },
        isExpiredProvider: () -> Boolean = { GoogleWorkspaceAuthManager.isScopeExpired(WorkspaceAuthScope.TASKS) },
        onTokenExpired: () -> Unit = { GoogleWorkspaceAuthManager.invalidateScope(WorkspaceAuthScope.TASKS) },
        permissionManager: ConnectorPermissionManager? = null,
        readPermissionRequester: (suspend (ConnectorId, String) -> ConnectorPermissionDecision)? = null
    ): TypedConnectorToolProvider {
        val statusProvider = { statusForTasks(tokenProvider, isExpiredProvider) }
        val specs = listOf(
            ConnectorToolSpec(
                name = "gmail_search_emails",
                description = "Search or list recent emails in the user's Gmail inbox using Gmail query syntax (e.g. 'from:sarah', 'is:unread', 'address', or empty for latest).",
                parameters = mapOf(
                    "query" to Schema.string("Optional Gmail search query; leave empty for the latest messages."),
                    "max_results" to Schema.integer("Maximum emails to return (1-20, default 8).")
                ),
                optionalParameters = listOf("query", "max_results"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "gmail",
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GMAIL, "Gmail is not connected.")
                    executeWorkspaceCall(ConnectorId.GMAIL, onTokenExpired) {
                        val query = args.optString("query").trim()
                        val max = args.optInt("max_results", 8).coerceIn(1, 20)
                        val items = taskService.listRecentEmails(token, query = query, maxResults = max)
                        val arr = JSONArray()
                        items.forEach { e ->
                            arr.put(
                                JSONObject()
                                    .put("id", e.id)
                                    .put("thread_id", e.threadId)
                                    .put("from", e.from)
                                    .put("subject", e.subject)
                                    .put("date", e.dateLabel)
                                    .put("snippet", e.snippet)
                            )
                        }
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("query", query)
                                .put("count", arr.length())
                                .put("emails", arr)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "gmail_read_email",
                description = "Read the full headers and text body of a specific Gmail message by ID (for summarizing or extracting addresses/details).",
                parameters = mapOf(
                    "message_id" to Schema.string("Gmail message ID returned by gmail_search_emails.")
                ),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "gmail",
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GMAIL, "Gmail is not connected.")
                    val messageId = args.optString("message_id").trim()
                    if (messageId.isEmpty()) {
                        return@ConnectorToolSpec ConnectorToolResult.Error(ConnectorErrorCode.INVALID_PARAMS, "message_id is required.")
                    }
                    executeWorkspaceCall(ConnectorId.GMAIL, onTokenExpired) {
                        val detail = taskService.readEmail(token, messageId)
                        val attachmentsJson = JSONArray()
                        detail.attachments.forEach { a ->
                            attachmentsJson.put(
                                JSONObject()
                                    .put("attachment_id", a.attachmentId)
                                    .put("filename", a.filename)
                                    .put("mime_type", a.mimeType)
                                    .put("size_bytes", a.sizeBytes)
                            )
                        }
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("id", detail.id)
                                .put("thread_id", detail.threadId)
                                .put("message_id_header", detail.messageIdHeader)
                                .put("from", detail.from)
                                .put("to", detail.to)
                                .put("subject", detail.subject)
                                .put("date", detail.dateLabel)
                                .put("body", detail.body)
                                .put("attachments", attachmentsJson)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "gmail_create_draft",
                description = "Save a draft email in Gmail without sending it (requires user confirmation).",
                parameters = mapOf(
                    "to" to Schema.string("Recipient email address."),
                    "subject" to Schema.string("Email subject line."),
                    "body" to Schema.string("Plain-text email body.")
                ),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Create Gmail draft to ${args.optString("to").trim()}" to
                        "Subject: ${args.optString("subject").trim()}\n\n${args.optString("body").take(400)}"
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GMAIL, "Gmail is not connected.")
                    executeWorkspaceCall(ConnectorId.GMAIL, onTokenExpired) {
                        val draft = taskService.createDraftEmail(
                            accessToken = token,
                            to = args.optString("to"),
                            subject = args.optString("subject"),
                            body = args.optString("body")
                        )
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Saved draft to ${draft.to}")
                                .put("draft_id", draft.draftId)
                                .put("to", draft.to)
                                .put("subject", draft.subject)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "gmail_send_email",
                description = "Send an email immediately from the user's Gmail account (always requires explicit user confirmation).",
                parameters = mapOf(
                    "to" to Schema.string("Recipient email address."),
                    "subject" to Schema.string("Email subject line."),
                    "body" to Schema.string("Plain-text email body.")
                ),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                alwaysRequireConfirmation = true,
                summarizeAction = { args ->
                    "Send email to ${args.optString("to").trim()}" to
                        "Subject: ${args.optString("subject").trim()}\n\n${args.optString("body").take(400)}"
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GMAIL, "Gmail is not connected.")
                    executeWorkspaceCall(ConnectorId.GMAIL, onTokenExpired) {
                        val sent = taskService.sendEmail(
                            accessToken = token,
                            to = args.optString("to"),
                            subject = args.optString("subject"),
                            body = args.optString("body")
                        )
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Sent email to ${sent.to}")
                                .put("message_id", sent.messageId)
                                .put("thread_id", sent.threadId)
                                .put("to", sent.to)
                                .put("subject", sent.subject)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "gmail_read_thread",
                description = "Read all messages and attachment metadata in a Gmail conversation thread.",
                parameters = mapOf(
                    "thread_id" to Schema.string("Gmail thread ID returned by gmail_search_emails or gmail_read_email.")
                ),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "gmail",
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GMAIL, "Gmail is not connected.")
                    val threadId = args.optString("thread_id").trim()
                    if (threadId.isEmpty()) {
                        return@ConnectorToolSpec ConnectorToolResult.Error(ConnectorErrorCode.INVALID_PARAMS, "thread_id is required.")
                    }
                    executeWorkspaceCall(ConnectorId.GMAIL, onTokenExpired) {
                        val messages = taskService.readThread(token, threadId)
                        val arr = JSONArray()
                        messages.forEach { m ->
                            val attArr = JSONArray()
                            m.attachments.forEach { a ->
                                attArr.put(
                                    JSONObject()
                                        .put("attachment_id", a.attachmentId)
                                        .put("filename", a.filename)
                                        .put("mime_type", a.mimeType)
                                        .put("size_bytes", a.sizeBytes)
                                )
                            }
                            arr.put(
                                JSONObject()
                                    .put("id", m.id)
                                    .put("thread_id", m.threadId)
                                    .put("message_id_header", m.messageIdHeader)
                                    .put("from", m.from)
                                    .put("to", m.to)
                                    .put("subject", m.subject)
                                    .put("date", m.dateLabel)
                                    .put("body", m.body)
                                    .put("attachments", attArr)
                            )
                        }
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("thread_id", threadId)
                                .put("count", arr.length())
                                .put("messages", arr)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "gmail_list_drafts",
                description = "List saved Gmail drafts (IDs, recipients, subjects, snippets).",
                parameters = mapOf(
                    "max_results" to Schema.integer("Maximum drafts to return (1-25, default 10).")
                ),
                optionalParameters = listOf("max_results"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "gmail",
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GMAIL, "Gmail is not connected.")
                    executeWorkspaceCall(ConnectorId.GMAIL, onTokenExpired) {
                        val drafts = taskService.listDrafts(token, args.optInt("max_results", 10).coerceIn(1, 25))
                        val arr = JSONArray()
                        drafts.forEach { d ->
                            arr.put(
                                JSONObject()
                                    .put("draft_id", d.draftId)
                                    .put("message_id", d.messageId)
                                    .put("to", d.to)
                                    .put("subject", d.subject)
                                    .put("snippet", d.snippet)
                            )
                        }
                        ConnectorToolResult.Ok(JSONObject().put("count", arr.length()).put("drafts", arr))
                    }
                }
            ),
            ConnectorToolSpec(
                name = "gmail_update_draft",
                description = "Update an existing Gmail draft's recipient, subject, or body (requires user confirmation).",
                parameters = mapOf(
                    "draft_id" to Schema.string("Existing draft ID from gmail_list_drafts or gmail_create_draft."),
                    "to" to Schema.string("Updated recipient email address."),
                    "subject" to Schema.string("Updated email subject line."),
                    "body" to Schema.string("Updated plain-text email body.")
                ),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Update Gmail draft ${args.optString("draft_id").trim()}" to
                        "To: ${args.optString("to").trim()}\nSubject: ${args.optString("subject").trim()}\n\n${args.optString("body").take(350)}"
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GMAIL, "Gmail is not connected.")
                    executeWorkspaceCall(ConnectorId.GMAIL, onTokenExpired) {
                        val draft = taskService.updateDraftEmail(
                            accessToken = token,
                            draftId = args.optString("draft_id"),
                            to = args.optString("to"),
                            subject = args.optString("subject"),
                            body = args.optString("body")
                        )
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Updated draft ${draft.draftId}")
                                .put("draft_id", draft.draftId)
                                .put("to", draft.to)
                                .put("subject", draft.subject)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "gmail_delete_draft",
                description = "Permanently delete a saved Gmail draft (always requires explicit confirmation).",
                parameters = mapOf(
                    "draft_id" to Schema.string("Draft ID to delete.")
                ),
                riskLevel = ToolRiskLevel.DESTRUCTIVE_CONFIRM,
                alwaysRequireConfirmation = true,
                summarizeAction = { args ->
                    "DELETE Gmail draft ${args.optString("draft_id").trim()}" to
                        "This permanently removes the draft from Gmail."
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GMAIL, "Gmail is not connected.")
                    val draftId = args.optString("draft_id").trim()
                    executeWorkspaceCall(ConnectorId.GMAIL, onTokenExpired) {
                        taskService.deleteDraftEmail(token, draftId)
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Deleted draft $draftId")
                                .put("draft_id", draftId)
                                .put("deleted", true)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "gmail_reply_email",
                description = "Reply to an existing Gmail thread/message (always requires explicit user confirmation).",
                parameters = mapOf(
                    "message_id" to Schema.string("Original Gmail message ID to reply to."),
                    "body" to Schema.string("Plain-text reply body.")
                ),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                alwaysRequireConfirmation = true,
                summarizeAction = { args ->
                    "Reply to Gmail message ${args.optString("message_id").trim()}" to
                        args.optString("body").take(400)
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GMAIL, "Gmail is not connected.")
                    executeWorkspaceCall(ConnectorId.GMAIL, onTokenExpired) {
                        val sent = taskService.replyEmail(
                            accessToken = token,
                            messageId = args.optString("message_id"),
                            body = args.optString("body")
                        )
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Replied to ${sent.to}")
                                .put("message_id", sent.messageId)
                                .put("thread_id", sent.threadId)
                                .put("to", sent.to)
                                .put("subject", sent.subject)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "gmail_forward_email",
                description = "Forward an existing Gmail message to a recipient (always requires explicit user confirmation).",
                parameters = mapOf(
                    "message_id" to Schema.string("Original Gmail message ID to forward."),
                    "to" to Schema.string("Recipient email address."),
                    "note" to Schema.string("Optional note prepended before the forwarded message.")
                ),
                optionalParameters = listOf("note"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                alwaysRequireConfirmation = true,
                summarizeAction = { args ->
                    "Forward message ${args.optString("message_id").trim()} to ${args.optString("to").trim()}" to
                        args.optString("note").ifBlank { "Forward original message content." }.take(350)
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GMAIL, "Gmail is not connected.")
                    executeWorkspaceCall(ConnectorId.GMAIL, onTokenExpired) {
                        val sent = taskService.forwardEmail(
                            accessToken = token,
                            messageId = args.optString("message_id"),
                            to = args.optString("to"),
                            note = args.optString("note")
                        )
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Forwarded email to ${sent.to}")
                                .put("message_id", sent.messageId)
                                .put("thread_id", sent.threadId)
                                .put("to", sent.to)
                                .put("subject", sent.subject)
                        )
                    }
                }
            )
        )
        return TypedConnectorToolProvider(
            connector = ConnectorId.GMAIL,
            statusProvider = statusProvider,
            specs = specs,
            confirmationGate = confirmationGate,
            extraPromptRules = "Always call `gmail_read_email` before summarizing an email's full content or extracting an address.",
            permissionManager = permissionManager,
            readPermissionRequester = readPermissionRequester
        )
    }

    fun createDocsProvider(
        confirmationGate: ConnectorConfirmationGate,
        taskService: GoogleWorkspaceTaskService = GoogleWorkspaceTaskService(),
        tokenProvider: () -> String? = { GoogleWorkspaceAuthManager.getValidCachedTaskToken() },
        isExpiredProvider: () -> Boolean = { GoogleWorkspaceAuthManager.isScopeExpired(WorkspaceAuthScope.TASKS) },
        onTokenExpired: () -> Unit = { GoogleWorkspaceAuthManager.invalidateScope(WorkspaceAuthScope.TASKS) },
        permissionManager: ConnectorPermissionManager? = null,
        readPermissionRequester: (suspend (ConnectorId, String) -> ConnectorPermissionDecision)? = null
    ): TypedConnectorToolProvider {
        val statusProvider = { statusForTasks(tokenProvider, isExpiredProvider) }
        val specs = listOf(
            ConnectorToolSpec(
                name = "docs_find",
                description = "Find Google Docs created or opened with Dune (app-granted drive.file scope).",
                parameters = mapOf(
                    "query" to Schema.string("Optional title search text."),
                    "page_size" to Schema.integer("Max docs to return (1-25, default 10).")
                ),
                optionalParameters = listOf("query", "page_size"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "google_docs",
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_DOCS, "Google Docs is not connected.")
                    executeWorkspaceCall(ConnectorId.GOOGLE_DOCS, onTokenExpired) {
                        val docs = taskService.findDocs(token, args.optString("query"), args.optInt("page_size", 10))
                        val arr = JSONArray()
                        docs.forEach { d ->
                            arr.put(
                                JSONObject()
                                    .put("id", d.id)
                                    .put("name", d.name)
                                    .put("url", d.webViewLink)
                                    .put("modified_time", d.modifiedTime ?: JSONObject.NULL)
                            )
                        }
                        ConnectorToolResult.Ok(JSONObject().put("count", arr.length()).put("documents", arr))
                    }
                }
            ),
            ConnectorToolSpec(
                name = "docs_read",
                description = "Read the text contents of a Google Doc by document ID.",
                parameters = mapOf(
                    "document_id" to Schema.string("Google Doc ID returned by docs_find or docs_create.")
                ),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "google_docs",
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_DOCS, "Google Docs is not connected.")
                    val docId = args.optString("document_id").trim()
                    if (docId.isEmpty()) {
                        return@ConnectorToolSpec ConnectorToolResult.Error(ConnectorErrorCode.INVALID_PARAMS, "document_id is required.")
                    }
                    executeWorkspaceCall(ConnectorId.GOOGLE_DOCS, onTokenExpired) {
                        val doc = taskService.readDocument(token, docId)
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("id", doc.id)
                                .put("title", doc.title)
                                .put("truncated", doc.truncated)
                                .put("url", doc.url)
                                .put("content", doc.content)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "docs_create",
                description = "Create a new Google Doc with optional initial text (requires user confirmation).",
                parameters = mapOf(
                    "title" to Schema.string("Document title."),
                    "content" to Schema.string("Optional initial text content.")
                ),
                optionalParameters = listOf("content"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Create Google Doc '${args.optString("title").trim()}'" to args.optString("content").take(400)
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_DOCS, "Google Docs is not connected.")
                    executeWorkspaceCall(ConnectorId.GOOGLE_DOCS, onTokenExpired) {
                        val doc = taskService.createDocument(token, args.optString("title"), args.optString("content"))
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Created doc '${doc.title}'")
                                .put("id", doc.id)
                                .put("title", doc.title)
                                .put("url", doc.url)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "docs_append_text",
                description = "Append text to the end of an existing Google Doc (requires user confirmation).",
                parameters = mapOf(
                    "document_id" to Schema.string("Target Google Doc ID."),
                    "text" to Schema.string("Text to append.")
                ),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Append text to Google Doc ${args.optString("document_id").trim()}" to args.optString("text").take(400)
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_DOCS, "Google Docs is not connected.")
                    executeWorkspaceCall(ConnectorId.GOOGLE_DOCS, onTokenExpired) {
                        val doc = taskService.appendTextToDocument(token, args.optString("document_id"), args.optString("text"))
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Updated doc '${doc.title}'")
                                .put("id", doc.id)
                                .put("title", doc.title)
                                .put("url", doc.url)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "docs_insert_text",
                description = "Insert text at a specific index (default 1 = beginning) in a Google Doc (requires user confirmation).",
                parameters = mapOf(
                    "document_id" to Schema.string("Target Google Doc ID."),
                    "text" to Schema.string("Text to insert."),
                    "index" to Schema.integer("Character index (1-based, default 1).")
                ),
                optionalParameters = listOf("index"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Insert text in Google Doc ${args.optString("document_id").trim()} (index ${args.optInt("index", 1)})" to
                        args.optString("text").take(400)
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_DOCS, "Google Docs is not connected.")
                    executeWorkspaceCall(ConnectorId.GOOGLE_DOCS, onTokenExpired) {
                        val doc = taskService.insertTextInDocument(
                            accessToken = token,
                            documentId = args.optString("document_id"),
                            text = args.optString("text"),
                            index = args.optInt("index", 1)
                        )
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Inserted text into doc '${doc.id}'")
                                .put("id", doc.id)
                                .put("url", doc.url)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "docs_replace_text",
                description = "Find and replace text across a Google Doc (requires user confirmation).",
                parameters = mapOf(
                    "document_id" to Schema.string("Target Google Doc ID."),
                    "find_text" to Schema.string("Exact text to search for."),
                    "replace_with" to Schema.string("Replacement text."),
                    "match_case" to Schema.boolean("Case-sensitive match (default true).")
                ),
                optionalParameters = listOf("match_case"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Replace text in Google Doc ${args.optString("document_id").trim()}" to
                        "Find: '${args.optString("find_text")}'\nReplace: '${args.optString("replace_with")}'"
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_DOCS, "Google Docs is not connected.")
                    executeWorkspaceCall(ConnectorId.GOOGLE_DOCS, onTokenExpired) {
                        val (doc, count) = taskService.replaceTextInDocument(
                            accessToken = token,
                            documentId = args.optString("document_id"),
                            findText = args.optString("find_text"),
                            replaceWith = args.optString("replace_with"),
                            matchCase = args.optBoolean("match_case", true)
                        )
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Replaced $count occurrence(s) in doc '${doc.id}'")
                                .put("id", doc.id)
                                .put("occurrences_changed", count)
                                .put("url", doc.url)
                        )
                    }
                }
            )
        )
        return TypedConnectorToolProvider(
            connector = ConnectorId.GOOGLE_DOCS,
            statusProvider = statusProvider,
            specs = specs,
            confirmationGate = confirmationGate,
            extraPromptRules = "Access is scoped to documents created or opened with Dune (drive.file).",
            permissionManager = permissionManager,
            readPermissionRequester = readPermissionRequester
        )
    }

    fun createSheetsProvider(
        confirmationGate: ConnectorConfirmationGate,
        taskService: GoogleWorkspaceTaskService = GoogleWorkspaceTaskService(),
        tokenProvider: () -> String? = { GoogleWorkspaceAuthManager.getValidCachedTaskToken() },
        isExpiredProvider: () -> Boolean = { GoogleWorkspaceAuthManager.isScopeExpired(WorkspaceAuthScope.TASKS) },
        onTokenExpired: () -> Unit = { GoogleWorkspaceAuthManager.invalidateScope(WorkspaceAuthScope.TASKS) },
        permissionManager: ConnectorPermissionManager? = null,
        readPermissionRequester: (suspend (ConnectorId, String) -> ConnectorPermissionDecision)? = null
    ): TypedConnectorToolProvider {
        val statusProvider = { statusForTasks(tokenProvider, isExpiredProvider) }
        val specs = listOf(
            ConnectorToolSpec(
                name = "sheets_find",
                description = "Find Google Sheets created or opened with Dune (app-granted drive.file scope).",
                parameters = mapOf(
                    "query" to Schema.string("Optional title search text."),
                    "page_size" to Schema.integer("Max spreadsheets to return (1-25, default 10).")
                ),
                optionalParameters = listOf("query", "page_size"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "google_sheets",
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_SHEETS, "Google Sheets is not connected.")
                    executeWorkspaceCall(ConnectorId.GOOGLE_SHEETS, onTokenExpired) {
                        val sheets = taskService.findSpreadsheets(token, args.optString("query"), args.optInt("page_size", 10))
                        val arr = JSONArray()
                        sheets.forEach { s ->
                            arr.put(
                                JSONObject()
                                    .put("id", s.id)
                                    .put("name", s.name)
                                    .put("url", s.webViewLink)
                                    .put("modified_time", s.modifiedTime ?: JSONObject.NULL)
                            )
                        }
                        ConnectorToolResult.Ok(JSONObject().put("count", arr.length()).put("spreadsheets", arr))
                    }
                }
            ),
            ConnectorToolSpec(
                name = "sheets_read",
                description = "Read cell values from a Google Sheet range (e.g. 'Sheet1!A1:Z50').",
                parameters = mapOf(
                    "spreadsheet_id" to Schema.string("Google Spreadsheet ID."),
                    "range" to Schema.string("A1 range notation (default 'Sheet1!A1:Z100').")
                ),
                optionalParameters = listOf("range"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "google_sheets",
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_SHEETS, "Google Sheets is not connected.")
                    val id = args.optString("spreadsheet_id").trim()
                    if (id.isEmpty()) {
                        return@ConnectorToolSpec ConnectorToolResult.Error(ConnectorErrorCode.INVALID_PARAMS, "spreadsheet_id is required.")
                    }
                    executeWorkspaceCall(ConnectorId.GOOGLE_SHEETS, onTokenExpired) {
                        val result = taskService.readSpreadsheetValues(token, id, args.optString("range", "Sheet1!A1:Z100"))
                        val rowsJson = JSONArray()
                        result.values.forEach { row -> rowsJson.put(JSONArray(row)) }
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("id", result.id)
                                .put("range", result.range)
                                .put("row_count", result.values.size)
                                .put("values", rowsJson)
                                .put("url", result.url)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "sheets_create",
                description = "Create a new Google Sheet with optional header and initial row (requires user confirmation).",
                parameters = mapOf(
                    "title" to Schema.string("Spreadsheet title."),
                    "headers" to Schema.array(Schema.string("Column header"), "Optional header row."),
                    "initial_row" to Schema.array(Schema.string("Cell value"), "Optional first data row.")
                ),
                optionalParameters = listOf("headers", "initial_row"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Create Google Sheet '${args.optString("title").trim()}'" to
                        "Headers: ${args.optJSONArray("headers")?.toString() ?: "none"}"
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_SHEETS, "Google Sheets is not connected.")
                    executeWorkspaceCall(ConnectorId.GOOGLE_SHEETS, onTokenExpired) {
                        val headers = readStringList(args.optJSONArray("headers"))
                        val initial = readStringList(args.optJSONArray("initial_row"))
                        val sheet = taskService.createSpreadsheet(token, args.optString("title"), headers, initial)
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Created sheet '${sheet.title}'")
                                .put("id", sheet.id)
                                .put("title", sheet.title)
                                .put("url", sheet.url)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "sheets_write_values",
                description = "Write or overwrite cell values in a Google Sheet range (requires user confirmation).",
                parameters = mapOf(
                    "spreadsheet_id" to Schema.string("Google Spreadsheet ID."),
                    "range" to Schema.string("Target A1 range (e.g. 'Sheet1!A1:C2')."),
                    "rows" to Schema.array(Schema.array(Schema.string("Cell value"), "Row values"), "2D array of rows.")
                ),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Edit Google Sheet ${args.optString("spreadsheet_id").trim()} (${args.optString("range").trim()})" to
                        (args.optJSONArray("rows")?.toString()?.take(400) ?: "[]")
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_SHEETS, "Google Sheets is not connected.")
                    val rows = read2DStringList(args.optJSONArray("rows"))
                    if (rows.isEmpty()) {
                        return@ConnectorToolSpec ConnectorToolResult.Error(ConnectorErrorCode.INVALID_PARAMS, "rows must be a non-empty 2D array.")
                    }
                    executeWorkspaceCall(ConnectorId.GOOGLE_SHEETS, onTokenExpired) {
                        val sheetId = args.optString("spreadsheet_id").trim()
                        val range = args.optString("range").trim()
                        taskService.writeSpreadsheetValues(token, sheetId, range, rows)
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Updated ${rows.size} row(s) in $range")
                                .put("spreadsheet_id", sheetId)
                                .put("range", range)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "sheets_append_row",
                description = "Append a new row to an existing Google Sheet (requires user confirmation).",
                parameters = mapOf(
                    "spreadsheet_id" to Schema.string("Google Spreadsheet ID."),
                    "values" to Schema.array(Schema.string("Cell value"), "Values for the new row."),
                    "range" to Schema.string("Optional range (default 'Sheet1!A:Z').")
                ),
                optionalParameters = listOf("range"),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Append row to Google Sheet ${args.optString("spreadsheet_id").trim()}" to
                        (args.optJSONArray("values")?.toString()?.take(400) ?: "[]")
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_SHEETS, "Google Sheets is not connected.")
                    val values = readStringList(args.optJSONArray("values"))
                    if (values.isEmpty()) {
                        return@ConnectorToolSpec ConnectorToolResult.Error(ConnectorErrorCode.INVALID_PARAMS, "values cannot be empty.")
                    }
                    executeWorkspaceCall(ConnectorId.GOOGLE_SHEETS, onTokenExpired) {
                        val sheetId = args.optString("spreadsheet_id").trim()
                        val range = args.optString("range", "Sheet1!A:Z").trim().ifBlank { "Sheet1!A:Z" }
                        taskService.appendSheetRow(token, sheetId, values, range)
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Appended row to Google Sheet")
                                .put("spreadsheet_id", sheetId)
                                .put("range", range)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "sheets_get_metadata",
                description = "Read a Google Sheet's title, URL, and tab names.",
                parameters = mapOf(
                    "spreadsheet_id" to Schema.string("Google Spreadsheet ID.")
                ),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "google_sheets",
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_SHEETS, "Google Sheets is not connected.")
                    val id = args.optString("spreadsheet_id").trim()
                    if (id.isEmpty()) {
                        return@ConnectorToolSpec ConnectorToolResult.Error(ConnectorErrorCode.INVALID_PARAMS, "spreadsheet_id is required.")
                    }
                    executeWorkspaceCall(ConnectorId.GOOGLE_SHEETS, onTokenExpired) {
                        val meta = taskService.getSpreadsheetMetadata(token, id)
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("id", meta.id)
                                .put("title", meta.title)
                                .put("sheet_titles", JSONArray(meta.sheetTitles))
                                .put("url", meta.url)
                        )
                    }
                }
            ),
            ConnectorToolSpec(
                name = "sheets_add_sheet",
                description = "Add a new worksheet tab to an existing Google Sheet (requires user confirmation).",
                parameters = mapOf(
                    "spreadsheet_id" to Schema.string("Google Spreadsheet ID."),
                    "sheet_title" to Schema.string("Title for the new tab.")
                ),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                summarizeAction = { args ->
                    "Add tab '${args.optString("sheet_title").trim()}' to Sheet ${args.optString("spreadsheet_id").trim()}" to
                        "Creates a new worksheet tab."
                },
                execute = { args ->
                    val token = tokenProvider()?.takeIf { it.isNotBlank() }
                        ?: return@ConnectorToolSpec ConnectorToolResult.AuthRequired(ConnectorId.GOOGLE_SHEETS, "Google Sheets is not connected.")
                    val sheetId = args.optString("spreadsheet_id").trim()
                    val title = args.optString("sheet_title").trim()
                    executeWorkspaceCall(ConnectorId.GOOGLE_SHEETS, onTokenExpired) {
                        val added = taskService.addSheetTab(token, sheetId, title)
                        ConnectorToolResult.Ok(
                            JSONObject()
                                .put("summary", "Added tab '$added' to spreadsheet")
                                .put("spreadsheet_id", sheetId)
                                .put("sheet_title", added)
                        )
                    }
                }
            )
        )
        return TypedConnectorToolProvider(
            connector = ConnectorId.GOOGLE_SHEETS,
            statusProvider = statusProvider,
            specs = specs,
            confirmationGate = confirmationGate,
            extraPromptRules = "Access is scoped to spreadsheets created or opened with Dune (drive.file).",
            permissionManager = permissionManager,
            readPermissionRequester = readPermissionRequester
        )
    }

    private fun readStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return List(arr.length()) { i -> arr.optString(i).trim() }
    }

    private fun read2DStringList(arr: JSONArray?): List<List<String>> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val row = arr.optJSONArray(i) ?: continue
                add(List(row.length()) { c -> row.optString(c) })
            }
        }
    }
}
