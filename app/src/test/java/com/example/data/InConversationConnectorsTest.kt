package com.example.data

import android.util.Base64
import com.example.model.GitHubRepoSummary
import com.example.model.WorkspaceConnector
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InConversationConnectorsTest {

    private lateinit var server: MockWebServer
    private lateinit var baseUrl: String
    private val recorded = CopyOnWriteArrayList<String>()
    private val sendHits = AtomicInteger(0)
    private val replyHits = AtomicInteger(0)
    private val forwardHits = AtomicInteger(0)
    private val deleteDraftHits = AtomicInteger(0)
    private val driveDeleteHits = AtomicInteger(0)
    private val mergePrHits = AtomicInteger(0)
    private val lastPatchBody = CopyOnWriteArrayList<String>()
    @Volatile private var forceErrorCode: Int? = null
    @Volatile private var forceErrorMsg: String = "Forbidden"

    @Before
    fun setUp() {
        recorded.clear()
        lastPatchBody.clear()
        sendHits.set(0)
        replyHits.set(0)
        forwardHits.set(0)
        deleteDraftHits.set(0)
        driveDeleteHits.set(0)
        mergePrHits.set(0)
        forceErrorCode = null

        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val method = request.method.orEmpty()
                val rawPath = request.path.orEmpty()
                val path = rawPath.substringBefore('?')
                val query = rawPath.substringAfter('?', "")
                val body = request.body.readUtf8()
                recorded.add("$method $path")

                forceErrorCode?.let { code ->
                    return jsonResp(
                        code,
                        JSONObject().put("message", forceErrorMsg)
                            .put("error", JSONObject().put("message", forceErrorMsg)).toString()
                    )
                }

                return when {
                    // --- Gmail ---
                    method == "GET" && path == "/gmail/messages/m-att" -> {
                        val b64Body = b64Url("Hello with PDF attachment.")
                        jsonResp(
                            200,
                            JSONObject()
                                .put("id", "m-att")
                                .put("threadId", "t-att")
                                .put(
                                    "payload",
                                    JSONObject()
                                        .put("mimeType", "multipart/mixed")
                                        .put(
                                            "headers",
                                            JSONArray()
                                                .put(header("From", "alice@example.com"))
                                                .put(header("To", "me@example.com"))
                                                .put(header("Subject", "Q4 Report"))
                                                .put(header("Date", "Mon, 29 Dec 2026 10:00:00 +0000"))
                                                .put(header("Message-ID", "<msg-123@example.com>"))
                                        )
                                        .put(
                                            "parts",
                                            JSONArray()
                                                .put(
                                                    JSONObject()
                                                        .put("mimeType", "text/plain")
                                                        .put("body", JSONObject().put("data", b64Body))
                                                )
                                                .put(
                                                    JSONObject()
                                                        .put("filename", "q4-report.pdf")
                                                        .put("mimeType", "application/pdf")
                                                        .put(
                                                            "body",
                                                            JSONObject()
                                                                .put("attachmentId", "att-001")
                                                                .put("size", 42150)
                                                        )
                                                )
                                        )
                                ).toString()
                        )
                    }
                    method == "GET" && path == "/gmail/threads/t-att" -> {
                        jsonResp(
                            200,
                            JSONObject()
                                .put("id", "t-att")
                                .put(
                                    "messages",
                                    JSONArray()
                                        .put(
                                            JSONObject()
                                                .put("id", "m-att")
                                                .put("threadId", "t-att")
                                                .put(
                                                    "payload",
                                                    JSONObject()
                                                        .put("mimeType", "text/plain")
                                                        .put(
                                                            "headers",
                                                            JSONArray()
                                                                .put(header("From", "alice@example.com"))
                                                                .put(header("Subject", "Q4 Report"))
                                                        )
                                                        .put("body", JSONObject().put("data", b64Url("First message")))
                                                )
                                        )
                                        .put(
                                            JSONObject()
                                                .put("id", "m-att-2")
                                                .put("threadId", "t-att")
                                                .put(
                                                    "payload",
                                                    JSONObject()
                                                        .put("mimeType", "text/plain")
                                                        .put(
                                                            "headers",
                                                            JSONArray()
                                                                .put(header("From", "bob@example.com"))
                                                                .put(header("Subject", "Re: Q4 Report"))
                                                        )
                                                        .put("body", JSONObject().put("data", b64Url("Second reply")))
                                                )
                                        )
                                ).toString()
                        )
                    }
                    method == "POST" && path == "/gmail/drafts" -> {
                        jsonResp(200, JSONObject().put("id", "d-100").toString())
                    }
                    method == "GET" && path == "/gmail/drafts" -> {
                        jsonResp(
                            200,
                            JSONObject().put("drafts", JSONArray().put(JSONObject().put("id", "d-100"))).toString()
                        )
                    }
                    method == "GET" && path == "/gmail/drafts/d-100" -> {
                        jsonResp(
                            200,
                            JSONObject()
                                .put("id", "d-100")
                                .put(
                                    "message",
                                    JSONObject()
                                        .put("id", "m-draft-100")
                                        .put("snippet", "Draft preview")
                                        .put(
                                            "payload",
                                            JSONObject().put(
                                                "headers",
                                                JSONArray()
                                                    .put(header("To", "team@example.com"))
                                                    .put(header("Subject", "Initial Draft"))
                                            )
                                        )
                                ).toString()
                        )
                    }
                    method == "PUT" && path == "/gmail/drafts/d-100" -> {
                        jsonResp(200, JSONObject().put("id", "d-100").toString())
                    }
                    method == "DELETE" && path == "/gmail/drafts/d-100" -> {
                        deleteDraftHits.incrementAndGet()
                        MockResponse().setResponseCode(204)
                    }
                    method == "POST" && path == "/gmail/messages/send" -> {
                        val parsed = JSONObject(body)
                        val thread = parsed.optString("threadId")
                        val rawMime = String(
                            Base64.decode(parsed.optString("raw"), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
                            Charsets.UTF_8
                        )
                        when {
                            thread == "t-att" && rawMime.contains("In-Reply-To:") -> replyHits.incrementAndGet()
                            rawMime.contains("Fwd:") -> forwardHits.incrementAndGet()
                            else -> sendHits.incrementAndGet()
                        }
                        jsonResp(200, JSONObject().put("id", "sent-77").put("threadId", thread.ifBlank { "t-sent" }).toString())
                    }

                    // --- Google Docs ---
                    method == "POST" && path == "/docs/documents" -> {
                        jsonResp(200, JSONObject().put("documentId", "doc-55").put("title", "Plan Doc").toString())
                    }
                    method == "GET" && path == "/docs/documents/doc-55" -> {
                        jsonResp(
                            200,
                            JSONObject()
                                .put("title", "Plan Doc")
                                .put(
                                    "body",
                                    JSONObject().put(
                                        "content",
                                        JSONArray().put(JSONObject().put("endIndex", 12))
                                    )
                                ).toString()
                        )
                    }
                    method == "POST" && path == "/docs/documents/doc-55:batchUpdate" -> {
                        lastPatchBody.add(body)
                        val reqObj = JSONObject(body)
                        val isReplace = reqObj.optJSONArray("requests")?.optJSONObject(0)?.has("replaceAllText") == true
                        val resp = if (isReplace) {
                            JSONObject().put(
                                "replies",
                                JSONArray().put(JSONObject().put("replaceAllText", JSONObject().put("occurrencesChanged", 3)))
                            )
                        } else {
                            JSONObject().put("replies", JSONArray().put(JSONObject()))
                        }
                        jsonResp(200, resp.toString())
                    }

                    // --- Google Sheets ---
                    method == "GET" && path == "/sheets/spreadsheets/sh-1" -> {
                        jsonResp(
                            200,
                            JSONObject()
                                .put("spreadsheetId", "sh-1")
                                .put("spreadsheetUrl", "https://docs.google.com/spreadsheets/d/sh-1/edit")
                                .put("properties", JSONObject().put("title", "Budget 2026"))
                                .put(
                                    "sheets",
                                    JSONArray()
                                        .put(JSONObject().put("properties", JSONObject().put("title", "Summary")))
                                        .put(JSONObject().put("properties", JSONObject().put("title", "Q1")))
                                ).toString()
                        )
                    }
                    method == "POST" && path == "/sheets/spreadsheets/sh-1:batchUpdate" -> {
                        lastPatchBody.add(body)
                        jsonResp(200, JSONObject().put("replies", JSONArray()).toString())
                    }
                    method == "PUT" && path.startsWith("/sheets/spreadsheets/sh-1/values/") -> {
                        lastPatchBody.add(body)
                        jsonResp(200, JSONObject().put("updatedCells", 2).toString())
                    }
                    method == "GET" && path.startsWith("/sheets/spreadsheets/sh-1/values/") -> {
                        jsonResp(
                            200,
                            JSONObject()
                                .put("range", "Summary!A1:B2")
                                .put("values", JSONArray().put(JSONArray(listOf("Item", "Cost"))).put(JSONArray(listOf("API", "20"))))
                                .toString()
                        )
                    }

                    // --- Google Drive ---
                    method == "GET" && path == "/drive/files" -> {
                        val files = JSONArray()
                        when {
                            query.contains("Dune%20Workspace") || query.contains("Dune+Workspace") -> {
                                files.put(JSONObject().put("id", "folder-root").put("name", "Dune Workspace").put("mimeType", "application/vnd.google-apps.folder"))
                            }
                            query.contains("Specs") || query.contains("brief.md") -> {
                                // Empty so ensureFolder / uploadOrUpdateFile proceeds to POST
                            }
                            else -> {
                                files.put(
                                    JSONObject()
                                        .put("id", "file-1")
                                        .put("name", "notes.txt")
                                        .put("mimeType", "text/plain")
                                        .put("webViewLink", "https://drive.google.com/file/d/file-1/view")
                                )
                            }
                        }
                        jsonResp(200, JSONObject().put("files", files).toString())
                    }
                    method == "GET" && path == "/drive/files/doc-55/export" -> {
                        MockResponse().setResponseCode(200).setBody("Exported Google Doc Text")
                    }
                    method == "POST" && path == "/drive/files" -> {
                        jsonResp(200, JSONObject().put("id", "folder-new").put("name", "Specs").toString())
                    }
                    method == "POST" && path == "/upload/drive/files" -> {
                        jsonResp(
                            200,
                            JSONObject()
                                .put("id", "file-up")
                                .put("name", "brief.md")
                                .put("mimeType", "text/markdown")
                                .put("webViewLink", "https://drive.google.com/file/d/file-up/view")
                                .toString()
                        )
                    }
                    method == "POST" && path == "/drive/files/file-1" && request.getHeader("X-HTTP-Method-Override") == "PATCH" -> {
                        lastPatchBody.add(body)
                        jsonResp(
                            200,
                            JSONObject()
                                .put("id", "file-1")
                                .put("name", "renamed.txt")
                                .put("mimeType", "text/plain")
                                .put("webViewLink", "https://drive.google.com/file/d/file-1/view")
                                .toString()
                        )
                    }
                    method == "DELETE" && path == "/drive/files/file-1" -> {
                        driveDeleteHits.incrementAndGet()
                        MockResponse().setResponseCode(204)
                    }

                    // --- GitHub ---
                    method == "GET" && path == "/github/repos/acme/app/contents/README.md" -> {
                        val content = Base64.encodeToString("# Acme App\n".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                        jsonResp(
                            200,
                            JSONObject()
                                .put("type", "file")
                                .put("path", "README.md")
                                .put("sha", "sha123")
                                .put("size", 11)
                                .put("encoding", "base64")
                                .put("content", content)
                                .put("html_url", "https://github.com/acme/app/blob/main/README.md")
                                .toString()
                        )
                    }
                    method == "PATCH" && path == "/github/repos/acme/app/issues/42" -> {
                        lastPatchBody.add(body)
                        jsonResp(
                            200,
                            JSONObject()
                                .put("number", 42)
                                .put("title", "Updated Bug")
                                .put("state", "closed")
                                .put("user", JSONObject().put("login", "dev"))
                                .put("labels", JSONArray().put(JSONObject().put("name", "bug")))
                                .put("html_url", "https://github.com/acme/app/issues/42")
                                .toString()
                        )
                    }
                    method == "PATCH" && path == "/github/repos/acme/app/pulls/7" -> {
                        lastPatchBody.add(body)
                        jsonResp(
                            200,
                            JSONObject()
                                .put("number", 7)
                                .put("title", "Updated PR")
                                .put("state", "open")
                                .put("user", JSONObject().put("login", "dev"))
                                .put("head", JSONObject().put("ref", "feat/x"))
                                .put("base", JSONObject().put("ref", "main"))
                                .put("html_url", "https://github.com/acme/app/pull/7")
                                .toString()
                        )
                    }
                    method == "PUT" && path == "/github/repos/acme/app/pulls/7/merge" -> {
                        mergePrHits.incrementAndGet()
                        lastPatchBody.add(body)
                        jsonResp(
                            200,
                            JSONObject()
                                .put("merged", true)
                                .put("sha", "merged999")
                                .put("message", "Pull Request successfully merged")
                                .toString()
                        )
                    }

                    else -> jsonResp(404, JSONObject().put("message", "Unmocked: $method $path").toString())
                }
            }
        }
        server.start()
        baseUrl = server.url("/").toString().trimEnd('/')
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun workspaceService() = GoogleWorkspaceTaskService(
        gmailBaseUrl = "$baseUrl/gmail",
        docsBaseUrl = "$baseUrl/docs",
        sheetsBaseUrl = "$baseUrl/sheets",
        driveBaseUrl = "$baseUrl/drive",
        allowInsecureLoopbackForTest = true
    )

    private fun driveService() = GoogleDriveWorkspaceService(
        apiBaseUrl = "$baseUrl/drive",
        uploadBaseUrl = "$baseUrl/upload/drive",
        allowInsecureLoopbackForTest = true
    )

    private fun gitHubRest() = GitHubRestClient(
        apiBase = "$baseUrl/github",
        allowLocalHttpForTesting = true
    )

    private fun unwrapJson(raw: String): JSONObject {
        val inner = if (raw.contains("<untrusted_data")) {
            raw.substringAfter('\n').substringBeforeLast("\n</untrusted_data>")
        } else raw
        return JSONObject(inner)
    }

    // 1. Read Gmail message with attachment metadata & thread
    @Test
    fun scenario01_gmailReadMessageAttachmentsAndThread() = runBlocking {
        val gate = ConnectorConfirmationGate()
        val gmail = GoogleWorkspaceConnectorTools.createGmailProvider(
            confirmationGate = gate,
            taskService = workspaceService(),
            tokenProvider = { "tok" }
        )
        val msg = unwrapJson(gmail.execute("gmail_read_email", JSONObject().put("message_id", "m-att")))
        assertEquals("m-att", msg.getString("id"))
        assertEquals("<msg-123@example.com>", msg.getString("message_id_header"))
        val atts = msg.getJSONArray("attachments")
        assertEquals(1, atts.length())
        assertEquals("q4-report.pdf", atts.getJSONObject(0).getString("filename"))
        assertEquals("att-001", atts.getJSONObject(0).getString("attachment_id"))

        val thread = unwrapJson(gmail.execute("gmail_read_thread", JSONObject().put("thread_id", "t-att")))
        assertEquals(2, thread.getInt("count"))
    }

    // 2. Create, list, update, and delete Gmail draft (delete always confirms)
    @Test
    fun scenario02_gmailDraftLifecycleAndAlwaysConfirmDelete() = runBlocking {
        val gate = ConnectorConfirmationGate()
        val perm = ConnectorPermissionManager()
        perm.recordDecision(ConnectorCapability.GMAIL_CREATE_DRAFT, ConnectorPermissionDecision.ALWAYS_ALLOW)
        val gmail = GoogleWorkspaceConnectorTools.createGmailProvider(
            confirmationGate = gate,
            taskService = workspaceService(),
            tokenProvider = { "tok" },
            permissionManager = perm
        )

        val created = unwrapJson(
            gmail.execute(
                "gmail_create_draft",
                JSONObject().put("to", "team@example.com").put("subject", "Initial").put("body", "Hi")
            )
        )
        assertEquals("d-100", created.getString("draft_id"))

        val listed = unwrapJson(gmail.execute("gmail_list_drafts", JSONObject()))
        assertEquals(1, listed.getInt("count"))
        assertEquals("d-100", listed.getJSONArray("drafts").getJSONObject(0).getString("draft_id"))

        val updated = unwrapJson(
            gmail.execute(
                "gmail_update_draft",
                JSONObject().put("draft_id", "d-100").put("to", "team@example.com").put("subject", "Edited").put("body", "Updated")
            )
        )
        assertEquals("d-100", updated.getString("draft_id"))

        // Even attempting ALWAYS_ALLOW for DELETE must never skip confirmation
        perm.recordDecision(ConnectorCapability.GMAIL_DELETE_DRAFT, ConnectorPermissionDecision.ALWAYS_ALLOW)
        val delPending = unwrapJson(gmail.execute("gmail_delete_draft", JSONObject().put("draft_id", "d-100")))
        assertEquals("CONFIRMATION_REQUIRED", delPending.getString("status"))
        assertEquals(0, deleteDraftHits.get())
        assertTrue(gate.approve(delPending.getString("action_id")) is ConnectorToolResult.Ok)
        assertEquals(1, deleteDraftHits.get())
    }

    // 3. Send, reply, and forward Gmail NEVER bypass confirmation even with ALWAYS_ALLOW
    @Test
    fun scenario03_gmailSendReplyForwardAlwaysConfirm() = runBlocking {
        var lastPending: PendingConnectorConfirmationUi? = null
        val gate = ConnectorConfirmationGate(onPendingChanged = { lastPending = it })
        val perm = ConnectorPermissionManager()
        perm.recordDecision(ConnectorCapability.GMAIL_SEND_EMAIL, ConnectorPermissionDecision.ALWAYS_ALLOW)
        perm.recordDecision(ConnectorCapability.GMAIL_REPLY_FORWARD, ConnectorPermissionDecision.ALWAYS_ALLOW)
        val gmail = GoogleWorkspaceConnectorTools.createGmailProvider(
            confirmationGate = gate,
            taskService = workspaceService(),
            tokenProvider = { "tok" },
            permissionManager = perm
        )

        val sendPending = unwrapJson(
            gmail.execute("gmail_send_email", JSONObject().put("to", "a@b.com").put("subject", "Hi").put("body", "Body"))
        )
        assertEquals("CONFIRMATION_REQUIRED", sendPending.getString("status"))
        assertTrue(lastPending!!.alwaysRequireConfirmation)
        assertEquals(0, sendHits.get())
        gate.approve(sendPending.getString("action_id"))
        assertEquals(1, sendHits.get())

        val replyPending = unwrapJson(
            gmail.execute("gmail_reply_email", JSONObject().put("message_id", "m-att").put("body", "I will respond tomorrow."))
        )
        assertEquals("CONFIRMATION_REQUIRED", replyPending.getString("status"))
        assertTrue(lastPending!!.alwaysRequireConfirmation)
        assertEquals(0, replyHits.get())
        gate.approve(replyPending.getString("action_id"))
        assertEquals(1, replyHits.get())

        val fwdPending = unwrapJson(
            gmail.execute("gmail_forward_email", JSONObject().put("message_id", "m-att").put("to", "boss@example.com").put("note", "FYI"))
        )
        assertEquals("CONFIRMATION_REQUIRED", fwdPending.getString("status"))
        assertTrue(lastPending!!.alwaysRequireConfirmation)
        assertEquals(0, forwardHits.get())
        gate.approve(fwdPending.getString("action_id"))
        assertEquals(1, forwardHits.get())
    }

    // 4 & 5. Create & edit Google Doc (insert, replace, append)
    @Test
    fun scenario04_05_googleDocsCreateAndEdit() = runBlocking {
        val gate = ConnectorConfirmationGate()
        val perm = ConnectorPermissionManager()
        perm.recordDecision(ConnectorCapability.DOCS_CREATE, ConnectorPermissionDecision.ALWAYS_ALLOW)
        perm.recordDecision(ConnectorCapability.DOCS_MODIFY, ConnectorPermissionDecision.ALWAYS_ALLOW)
        val docs = GoogleWorkspaceConnectorTools.createDocsProvider(
            confirmationGate = gate,
            taskService = workspaceService(),
            tokenProvider = { "tok" },
            permissionManager = perm
        )

        val created = unwrapJson(docs.execute("docs_create", JSONObject().put("title", "Plan Doc").put("content", "Initial")))
        assertEquals("doc-55", created.getString("id"))

        val inserted = unwrapJson(
            docs.execute("docs_insert_text", JSONObject().put("document_id", "doc-55").put("text", "Intro: ").put("index", 1))
        )
        assertEquals("doc-55", inserted.getString("id"))

        val replaced = unwrapJson(
            docs.execute(
                "docs_replace_text",
                JSONObject().put("document_id", "doc-55").put("find_text", "old").put("replace_with", "new")
            )
        )
        assertEquals(3, replaced.getInt("occurrences_changed"))

        val appended = unwrapJson(
            docs.execute("docs_append_text", JSONObject().put("document_id", "doc-55").put("text", "Appendix"))
        )
        assertEquals("doc-55", appended.getString("id"))
    }

    // 6. Read, metadata, add tab, and update Google Sheet
    @Test
    fun scenario06_googleSheetsMetadataAddTabAndUpdate() = runBlocking {
        val gate = ConnectorConfirmationGate()
        val perm = ConnectorPermissionManager()
        perm.recordDecision(ConnectorCapability.SHEETS_MODIFY, ConnectorPermissionDecision.ALWAYS_ALLOW)
        val sheets = GoogleWorkspaceConnectorTools.createSheetsProvider(
            confirmationGate = gate,
            taskService = workspaceService(),
            tokenProvider = { "tok" },
            permissionManager = perm
        )

        val meta = unwrapJson(sheets.execute("sheets_get_metadata", JSONObject().put("spreadsheet_id", "sh-1")))
        assertEquals("Budget 2026", meta.getString("title"))
        assertEquals(2, meta.getJSONArray("sheet_titles").length())

        val read = unwrapJson(sheets.execute("sheets_read", JSONObject().put("spreadsheet_id", "sh-1").put("range", "Summary!A1:B2")))
        assertEquals(2, read.getInt("row_count"))

        val tab = unwrapJson(sheets.execute("sheets_add_sheet", JSONObject().put("spreadsheet_id", "sh-1").put("sheet_title", "Q2")))
        assertEquals("Q2", tab.getString("sheet_title"))

        val write = unwrapJson(
            sheets.execute(
                "sheets_write_values",
                JSONObject()
                    .put("spreadsheet_id", "sh-1")
                    .put("range", "Summary!A2:B2")
                    .put("rows", JSONArray().put(JSONArray(listOf("Cloud", "50"))))
            )
        )
        assertEquals("Summary!A2:B2", write.getString("range"))
    }

    // 7. Google Drive full lifecycle (search, export read, create folder/file, rename, move, delete always confirms)
    @Test
    fun scenario07_googleDriveLifecycleAndAlwaysConfirmDelete() = runBlocking {
        var lastPending: PendingConnectorConfirmationUi? = null
        val gate = ConnectorConfirmationGate(onPendingChanged = { lastPending = it })
        val perm = ConnectorPermissionManager()
        perm.recordDecision(ConnectorCapability.DRIVE_WRITE, ConnectorPermissionDecision.ALWAYS_ALLOW)
        val drive = GoogleDriveConnectorTools.createProvider(
            confirmationGate = gate,
            driveService = driveService(),
            tokenProvider = { "tok" },
            permissionManager = perm
        )

        val search = unwrapJson(drive.execute("drive_search_files", JSONObject().put("query", "notes")))
        assertEquals(1, search.getInt("count"))

        val exported = unwrapJson(
            drive.execute(
                "drive_read_file",
                JSONObject().put("file_id", "doc-55").put("mime_type", "application/vnd.google-apps.document")
            )
        )
        assertEquals("Exported Google Doc Text", exported.getString("content"))

        val folder = unwrapJson(drive.execute("drive_create_folder", JSONObject().put("name", "Specs").put("parent_id", "folder-root")))
        assertEquals("folder-new", folder.getString("id"))

        val uploaded = unwrapJson(
            drive.execute("drive_create_file", JSONObject().put("name", "brief.md").put("content", "# Brief").put("folder_id", "folder-root"))
        )
        assertEquals("file-up", uploaded.getJSONObject("file").getString("id"))

        val renamed = unwrapJson(drive.execute("drive_rename_file", JSONObject().put("file_id", "file-1").put("new_name", "renamed.txt")))
        assertEquals("renamed.txt", renamed.getJSONObject("file").getString("name"))

        val moved = unwrapJson(
            drive.execute("drive_move_file", JSONObject().put("file_id", "file-1").put("target_folder_id", "folder-new"))
        )
        assertEquals("file-1", moved.getJSONObject("file").getString("id"))

        val delPending = unwrapJson(drive.execute("drive_delete_file", JSONObject().put("file_id", "file-1").put("file_name", "renamed.txt")))
        assertEquals("CONFIRMATION_REQUIRED", delPending.getString("status"))
        assertTrue(lastPending!!.alwaysRequireConfirmation)
        assertEquals(0, driveDeleteHits.get())
        gate.approve(delPending.getString("action_id"))
        assertEquals(1, driveDeleteHits.get())
    }

    // 8. GitHub read file, push file (always confirms), real PATCH update issue/PR, real PUT merge PR (always confirms)
    @Test
    fun scenario08_githubReadUpdatePatchAndMergeAlwaysConfirm() = runBlocking {
        var lastPending: PendingConnectorConfirmationUi? = null
        val gate = ConnectorConfirmationGate(onPendingChanged = { lastPending = it })
        val perm = ConnectorPermissionManager()
        perm.recordDecision(ConnectorCapability.GITHUB_MODIFY_CONTENTS, ConnectorPermissionDecision.ALWAYS_ALLOW)
        perm.recordDecision(ConnectorCapability.GITHUB_CREATE_ISSUES, ConnectorPermissionDecision.ALWAYS_ALLOW)
        perm.recordDecision(ConnectorCapability.GITHUB_MANAGE_PRS, ConnectorPermissionDecision.ALWAYS_ALLOW)
        perm.recordDecision(ConnectorCapability.GITHUB_MERGE_PR, ConnectorPermissionDecision.ALWAYS_ALLOW)

        val gitHubService = GitHubConnectorService()
        val provider = GitHubConnectorTools.createProvider(
            confirmationGate = gate,
            tokenProvider = { "ghp_mock" },
            gitHubService = gitHubService,
            restClient = gitHubRest(),
            defaultRepoProvider = {
                GitHubRepoSummary(
                    id = 1L,
                    fullName = "acme/app",
                    name = "app",
                    owner = "acme",
                    description = "",
                    htmlUrl = "https://github.com/acme/app",
                    defaultBranch = "main",
                    isPrivate = true,
                    language = "Kotlin"
                )
            },
            permissionManager = perm
        )

        val readme = unwrapJson(provider.execute("github_read_file", JSONObject().put("path", "README.md")))
        assertEquals("# Acme App\n", readme.getString("content"))
        assertEquals("sha123", readme.getString("sha"))

        // github_push_file MUST still require confirmation even though GITHUB_MODIFY_CONTENTS is ALWAYS_ALLOW
        val pushPending = unwrapJson(
            provider.execute(
                "github_push_file",
                JSONObject().put("path", "README.md").put("content", "# Updated").put("commit_message", "docs")
            )
        )
        assertEquals("CONFIRMATION_REQUIRED", pushPending.getString("status"))
        assertTrue(lastPending!!.alwaysRequireConfirmation)
        gate.reject(pushPending.getString("action_id"))

        val updatedIssue = unwrapJson(
            provider.execute(
                "github_update_issue",
                JSONObject().put("issue_number", 42).put("title", "Updated Bug").put("state", "closed")
            )
        )
        assertEquals("closed", updatedIssue.getJSONObject("issue").getString("state"))
        assertTrue(recorded.contains("PATCH /github/repos/acme/app/issues/42"))

        val updatedPr = unwrapJson(
            provider.execute(
                "github_update_pr",
                JSONObject().put("pull_number", 7).put("title", "Updated PR")
            )
        )
        assertEquals("Updated PR", updatedPr.getJSONObject("pull_request").getString("title"))
        assertTrue(recorded.contains("PATCH /github/repos/acme/app/pulls/7"))

        val mergePending = unwrapJson(
            provider.execute(
                "github_merge_pr",
                JSONObject().put("pull_number", 7).put("merge_method", "squash")
            )
        )
        assertEquals("CONFIRMATION_REQUIRED", mergePending.getString("status"))
        assertTrue(lastPending!!.alwaysRequireConfirmation)
        assertEquals(0, mergePrHits.get())
        gate.approve(mergePending.getString("action_id"))
        assertEquals(1, mergePrHits.get())
        assertTrue(recorded.contains("PUT /github/repos/acme/app/pulls/7/merge"))
    }

    // 9 & 10. Per-conversation activation blocks execution without disconnecting account; disconnect revokes token
    @Test
    fun scenario09_10_conversationToggleVsAccountDisconnect() = runBlocking {
        var gitHubConnected = true
        val statuses = {
            mapOf(
                ConnectorId.GITHUB to if (gitHubConnected) ConnectorConnectionStatus.CONNECTED else ConnectorConnectionStatus.NOT_CONNECTED,
                ConnectorId.GMAIL to ConnectorConnectionStatus.CONNECTED
            )
        }
        val accountManager = ConnectorAccountManager(statuses)
        val conversationManager = ConversationToolManager(accountManager)
        val gate = ConnectorConfirmationGate()
        val gitHub = GitHubConnectorTools.createProvider(
            confirmationGate = gate,
            tokenProvider = { if (gitHubConnected) "ghp_mock" else null },
            restClient = gitHubRest()
        )
        val registry = ConnectorRegistry(listOf(gitHub))
        val engine = ToolExecutionEngine(registry, accountManager, conversationManager)

        // GitHub turned OFF for this conversation, Gmail ON
        val disabledResult = engine.execute(
            connector = ConnectorId.GITHUB,
            toolName = "github_read_file",
            args = JSONObject().put("owner", "acme").put("repo", "app").put("path", "README.md"),
            activeConnectorIds = setOf(WorkspaceConnector.GMAIL.id)
        )
        assertTrue(disabledResult is ToolExecutionResult.DisabledInConversation)
        assertTrue(accountManager.isConnected(ConnectorId.GITHUB))
        assertTrue(registry.all().isNotEmpty())
        assertTrue(conversationManager.filterProvidersForConversation(registry, setOf(WorkspaceConnector.GMAIL.id)).isEmpty())
        assertEquals(listOf(ConnectorId.GITHUB), conversationManager.disabledButConnected(setOf(WorkspaceConnector.GMAIL.id)))

        // Disconnecting account flips state to AuthRequired
        gitHubConnected = false
        val authResult = engine.execute(
            connector = ConnectorId.GITHUB,
            toolName = "github_read_file",
            args = JSONObject().put("owner", "acme").put("repo", "app").put("path", "README.md"),
            activeConnectorIds = setOf(WorkspaceConnector.GITHUB.id)
        )
        assertTrue(authResult is ToolExecutionResult.AuthRequired)
        assertFalse(accountManager.isConnected(ConnectorId.GITHUB))
    }

    // 11. Denied granular permission blocks HTTP call
    @Test
    fun scenario11_deniedPermissionBlocksHttpCall() = runBlocking {
        val gate = ConnectorConfirmationGate()
        val perm = ConnectorPermissionManager()
        val gmail = GoogleWorkspaceConnectorTools.createGmailProvider(
            confirmationGate = gate,
            taskService = workspaceService(),
            tokenProvider = { "tok" },
            permissionManager = perm,
            readPermissionRequester = { _, _ -> ConnectorPermissionDecision.DENY }
        )
        val out = unwrapJson(gmail.execute("gmail_read_email", JSONObject().put("message_id", "m-att")))
        assertEquals("PERMISSION_DENIED", out.getString("error_code"))
        assertTrue(recorded.isEmpty())
    }

    // 12. Real HTTP errors (403/500) propagate accurately — never fake success
    @Test
    fun scenario12_realHttpErrorsPropagateAccurately() = runBlocking {
        val gate = ConnectorConfirmationGate()
        val provider = GitHubConnectorTools.createProvider(
            confirmationGate = gate,
            tokenProvider = { "ghp_mock" },
            restClient = gitHubRest()
        )
        forceErrorCode = 403
        forceErrorMsg = "Resource not accessible by integration"
        val forbidden = unwrapJson(
            provider.execute("github_read_file", JSONObject().put("owner", "acme").put("repo", "app").put("path", "README.md"))
        )
        assertEquals("PERMISSION_DENIED", forbidden.getString("error_code"))

        forceErrorCode = 500
        forceErrorMsg = "GitHub internal error"
        val serverErr = unwrapJson(
            provider.execute("github_read_file", JSONObject().put("owner", "acme").put("repo", "app").put("path", "README.md"))
        )
        assertEquals("API_ERROR", serverErr.getString("error_code"))
        assertNotNull(serverErr.optString("error"))
    }

    private fun header(name: String, value: String) = JSONObject().put("name", name).put("value", value)

    private fun b64Url(text: String): String = Base64.encodeToString(
        text.toByteArray(Charsets.UTF_8),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    )

    private fun jsonResp(code: Int, body: String): MockResponse =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)
}
