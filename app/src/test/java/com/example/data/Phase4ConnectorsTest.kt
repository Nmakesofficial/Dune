package com.example.data

import android.util.Base64
import com.example.model.CustomConnectorItem
import com.example.model.CustomConnectorProtocol
import com.example.model.CustomConnectorTool
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4ConnectorsTest {

    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val sendEmailHits = AtomicInteger(0)
    private val draftHits = AtomicInteger(0)
    private val docCreateHits = AtomicInteger(0)
    private val sheetWriteHits = AtomicInteger(0)
    private val firestoreWriteHits = AtomicInteger(0)
    private val firestoreDeleteHits = AtomicInteger(0)
    @Volatile private var forceStatus: Int? = null

    @Before
    fun setUp() {
        sendEmailHits.set(0)
        draftHits.set(0)
        docCreateHits.set(0)
        sheetWriteHits.set(0)
        firestoreWriteHits.set(0)
        firestoreDeleteHits.set(0)
        forceStatus = null

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex -> handle(ex) }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun handle(ex: HttpExchange) {
        val forced = forceStatus
        if (forced != null) {
            sendJson(ex, forced, JSONObject().put("error", JSONObject().put("message", "Forced $forced")).toString())
            return
        }
        val method = ex.requestMethod
        val path = ex.requestURI.path
        val reqBody = ex.requestBody.bufferedReader(Charsets.UTF_8).use { it.readText() }

        when {
            // Gmail
            method == "GET" && path == "/gmail/messages" -> {
                sendJson(ex, 200, JSONObject().put("messages", JSONArray().put(JSONObject().put("id", "m1").put("threadId", "t1"))).toString())
            }
            method == "GET" && path == "/gmail/messages/m1" -> {
                val query = ex.requestURI.query.orEmpty()
                if (query.contains("format=full")) {
                    val bodyB64 = Base64.encodeToString(
                        "Meet at 123 Palm Ave, Riyadh".toByteArray(Charsets.UTF_8),
                        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                    )
                    sendJson(
                        ex, 200,
                        JSONObject()
                            .put("id", "m1")
                            .put("threadId", "t1")
                            .put("snippet", "Meet at 123 Palm Ave")
                            .put(
                                "payload", JSONObject()
                                    .put("mimeType", "text/plain")
                                    .put("headers", JSONArray()
                                        .put(JSONObject().put("name", "From").put("value", "sarah@example.com"))
                                        .put(JSONObject().put("name", "To").put("value", "me@example.com"))
                                        .put(JSONObject().put("name", "Subject").put("value", "Meeting address"))
                                        .put(JSONObject().put("name", "Date").put("value", "Tue, 29 Dec 2026")))
                                    .put("body", JSONObject().put("data", bodyB64))
                            )
                            .toString()
                    )
                } else {
                    sendJson(
                        ex, 200,
                        JSONObject()
                            .put("id", "m1")
                            .put("threadId", "t1")
                            .put("snippet", "Meet at 123 Palm Ave")
                            .put("payload", JSONObject().put("headers", JSONArray()
                                .put(JSONObject().put("name", "From").put("value", "sarah@example.com"))
                                .put(JSONObject().put("name", "Subject").put("value", "Meeting address"))))
                            .toString()
                    )
                }
            }
            method == "POST" && path == "/gmail/drafts" -> {
                draftHits.incrementAndGet()
                sendJson(ex, 200, JSONObject().put("id", "draft_1").toString())
            }
            method == "POST" && path == "/gmail/messages/send" -> {
                sendEmailHits.incrementAndGet()
                sendJson(ex, 200, JSONObject().put("id", "sent_1").put("threadId", "t2").toString())
            }
            // Drive files (Docs / Sheets)
            method == "GET" && path == "/drive/files" -> {
                val isSheet = ex.requestURI.query.orEmpty().contains("spreadsheet")
                val id = if (isSheet) "sheet1" else "doc1"
                val name = if (isSheet) "Q4 Budget" else "Project Notes"
                sendJson(ex, 200, JSONObject().put("files", JSONArray().put(JSONObject().put("id", id).put("name", name))).toString())
            }
            // Docs
            method == "GET" && path == "/docs/documents/doc1" -> {
                sendJson(
                    ex, 200,
                    JSONObject()
                        .put("title", "Project Notes")
                        .put("body", JSONObject().put("content", JSONArray().put(
                            JSONObject().put("endIndex", 18).put("paragraph", JSONObject().put("elements", JSONArray().put(
                                JSONObject().put("textRun", JSONObject().put("content", "Hello Dune Notes\n"))
                            )))
                        )))
                        .toString()
                )
            }
            method == "POST" && path == "/docs/documents" -> {
                docCreateHits.incrementAndGet()
                sendJson(ex, 200, JSONObject().put("documentId", "doc_new").toString())
            }
            method == "POST" && path == "/docs/documents/doc1:batchUpdate" -> {
                docCreateHits.incrementAndGet()
                sendJson(ex, 200, JSONObject().toString())
            }
            // Sheets
            method == "GET" && path.startsWith("/sheets/spreadsheets/sheet1/values/") -> {
                sendJson(
                    ex, 200,
                    JSONObject()
                        .put("range", "Sheet1!A1:B2")
                        .put("values", JSONArray().put(JSONArray().put("Item").put("Cost")).put(JSONArray().put("Coffee").put("15")))
                        .toString()
                )
            }
            method == "PUT" && path.startsWith("/sheets/spreadsheets/sheet1/values/") -> {
                sheetWriteHits.incrementAndGet()
                sendJson(ex, 200, JSONObject().toString())
            }
            method == "POST" && path.endsWith(":append") -> {
                sheetWriteHits.incrementAndGet()
                sendJson(ex, 200, JSONObject().toString())
            }
            // Maps Overpass, Nominatim & OSRM
            method == "GET" && path == "/overpass/api/interpreter" -> {
                sendJson(ex, 200, JSONObject().put("elements", JSONArray()).toString())
            }
            method == "GET" && path == "/nominatim/search" -> {
                val arr = JSONArray().put(
                    JSONObject()
                        .put("name", "Cafe Dune")
                        .put("display_name", "Cafe Dune, Riyadh")
                        .put("lat", "24.7136")
                        .put("lon", "46.6753")
                        .put("type", "cafe")
                )
                sendJson(ex, 200, arr.toString())
            }
            method == "GET" && path.startsWith("/osrm/route/v1/") -> {
                val route = JSONObject()
                    .put("distance", 4200.0)
                    .put("duration", 660.0)
                    .put("legs", JSONArray().put(JSONObject().put("steps", JSONArray().put(
                        JSONObject().put("name", "King Fahd Rd").put("distance", 1200.0).put("maneuver", JSONObject().put("type", "turn").put("modifier", "right"))
                    ))))
                sendJson(ex, 200, JSONObject().put("routes", JSONArray().put(route)).toString())
            }
            // Firestore
            method == "GET" && path == "/firestore/projects/my-proj-1/databases/(default)/documents/items" -> {
                val doc = JSONObject()
                    .put("name", "projects/my-proj-1/databases/(default)/documents/items/item1")
                    .put("fields", JSONObject().put("title", JSONObject().put("stringValue", "Alpha")))
                sendJson(ex, 200, JSONObject().put("documents", JSONArray().put(doc)).toString())
            }
            method == "GET" && path == "/firestore/projects/my-proj-1/databases/(default)/documents/items/item1" -> {
                val doc = JSONObject()
                    .put("name", "projects/my-proj-1/databases/(default)/documents/items/item1")
                    .put("fields", JSONObject().put("title", JSONObject().put("stringValue", "Alpha")))
                sendJson(ex, 200, doc.toString())
            }
            method == "POST" && path == "/firestore/projects/my-proj-1/databases/(default)/documents/items" -> {
                firestoreWriteHits.incrementAndGet()
                val doc = JSONObject()
                    .put("name", "projects/my-proj-1/databases/(default)/documents/items/new1")
                    .put("fields", JSONObject(reqBody).optJSONObject("fields") ?: JSONObject())
                sendJson(ex, 200, doc.toString())
            }
            method == "POST" && path == "/firestore/projects/my-proj-1/databases/(default)/documents/items/item1" -> {
                firestoreWriteHits.incrementAndGet()
                val doc = JSONObject()
                    .put("name", "projects/my-proj-1/databases/(default)/documents/items/item1")
                    .put("fields", JSONObject(reqBody).optJSONObject("fields") ?: JSONObject())
                sendJson(ex, 200, doc.toString())
            }
            method == "DELETE" && path == "/firestore/projects/my-proj-1/databases/(default)/documents/items/item1" -> {
                firestoreDeleteHits.incrementAndGet()
                sendJson(ex, 200, JSONObject().toString())
            }
            else -> sendJson(ex, 404, JSONObject().put("error", JSONObject().put("message", "Not Found")).toString())
        }
    }

    private fun sendJson(ex: HttpExchange, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        ex.responseHeaders.add("Content-Type", "application/json; charset=UTF-8")
        ex.sendResponseHeaders(code, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }

    private fun buildTaskService() = GoogleWorkspaceTaskService(
        gmailBaseUrl = "$baseUrl/gmail",
        docsBaseUrl = "$baseUrl/docs",
        sheetsBaseUrl = "$baseUrl/sheets",
        driveBaseUrl = "$baseUrl/drive",
        allowInsecureLoopbackForTest = true
    )

    @Test
    fun gmailReadDraftSendConfirmationAnd401Expiry() = runBlocking {
        val gate = ConnectorConfirmationGate()
        var expired = false
        val gmail = GoogleWorkspaceConnectorTools.createGmailProvider(
            confirmationGate = gate,
            taskService = buildTaskService(),
            tokenProvider = { "ya29.test" },
            isExpiredProvider = { false },
            onTokenExpired = { expired = true }
        )

        val listRaw = gmail.execute("gmail_search_emails", JSONObject().put("query", "address"))
        assertTrue(listRaw.startsWith("<untrusted_data source=\"gmail\""))
        assertTrue(listRaw.contains("Meeting address"))

        val readRaw = gmail.execute("gmail_read_email", JSONObject().put("message_id", "m1"))
        assertTrue(readRaw.contains("123 Palm Ave, Riyadh"))

        val sendPending = JSONObject(
            gmail.execute("gmail_send_email", JSONObject().put("to", "sarah@example.com").put("subject", "Re").put("body", "On my way"))
        )
        assertEquals("CONFIRMATION_REQUIRED", sendPending.getString("status"))
        assertEquals(0, sendEmailHits.get())

        val sent = gate.approve(sendPending.getString("action_id"))
        assertTrue(sent is ConnectorToolResult.Ok)
        assertEquals(1, sendEmailHits.get())

        val draftPending = JSONObject(
            gmail.execute("gmail_create_draft", JSONObject().put("to", "a@b.com").put("subject", "Hi").put("body", "Draft"))
        )
        assertEquals("CONFIRMATION_REQUIRED", draftPending.getString("status"))
        assertEquals(0, draftHits.get())
        assertTrue(gate.approve(draftPending.getString("action_id")) is ConnectorToolResult.Ok)
        assertEquals(1, draftHits.get())

        forceStatus = 401
        val expiredResp = JSONObject(gmail.execute("gmail_search_emails", JSONObject()))
        assertTrue(expired)
        assertEquals("TOKEN_EXPIRED", expiredResp.getString("error_code"))
    }

    @Test
    fun docsAndSheetsReadCreateEditWithConfirmation() = runBlocking {
        val gate = ConnectorConfirmationGate()
        val taskSvc = buildTaskService()
        val docs = GoogleWorkspaceConnectorTools.createDocsProvider(gate, taskSvc, { "tok" }, { false }, {})
        val sheets = GoogleWorkspaceConnectorTools.createSheetsProvider(gate, taskSvc, { "tok" }, { false }, {})

        val foundDocs = docs.execute("docs_find", JSONObject().put("query", "Project"))
        assertTrue(foundDocs.startsWith("<untrusted_data source=\"google_docs\""))
        assertTrue(foundDocs.contains("Project Notes"))

        val docRead = docs.execute("docs_read", JSONObject().put("document_id", "doc1"))
        assertTrue(docRead.contains("Hello Dune Notes"))

        val appendPending = JSONObject(docs.execute("docs_append_text", JSONObject().put("document_id", "doc1").put("text", "Added line")))
        assertEquals("CONFIRMATION_REQUIRED", appendPending.getString("status"))
        assertEquals(0, docCreateHits.get())
        assertTrue(gate.approve(appendPending.getString("action_id")) is ConnectorToolResult.Ok)
        assertEquals(1, docCreateHits.get())

        val foundSheets = sheets.execute("sheets_find", JSONObject())
        assertTrue(foundSheets.contains("Q4 Budget"))

        val sheetRead = sheets.execute("sheets_read", JSONObject().put("spreadsheet_id", "sheet1"))
        assertTrue(sheetRead.contains("Coffee"))

        val writePending = JSONObject(
            sheets.execute(
                "sheets_write_values",
                JSONObject()
                    .put("spreadsheet_id", "sheet1")
                    .put("range", "Sheet1!A1:B1")
                    .put("rows", JSONArray().put(JSONArray().put("Tea").put("10")))
            )
        )
        assertEquals("CONFIRMATION_REQUIRED", writePending.getString("status"))
        assertEquals(0, sheetWriteHits.get())
        assertTrue(gate.approve(writePending.getString("action_id")) is ConnectorToolResult.Ok)
        assertEquals(1, sheetWriteHits.get())
    }

    @Test
    fun mapsHandlesLocationPermissionDeniedNearbyAndDirections() = runBlocking {
        val gate = ConnectorConfirmationGate()
        val geo = MapsGeoClient(
            nominatimBaseUrl = "$baseUrl/nominatim",
            osrmBaseUrl = "$baseUrl/osrm",
            overpassBaseUrl = "$baseUrl/overpass",
            allowLocalHttpForTesting = true
        )
        val deniedProvider = MapsConnectorTools.createProvider(
            confirmationGate = gate,
            geoClient = geo,
            locationProvider = { DeviceLocationOutcome.PermissionDenied }
        )

        val deniedNearby = JSONObject(deniedProvider.execute("maps_nearby_places", JSONObject().put("query", "coffee")))
        assertEquals("PERMISSION_DENIED", deniedNearby.getString("error_code"))

        val explicitNearby = deniedProvider.execute("maps_nearby_places", JSONObject().put("query", "coffee").put("near", "Riyadh"))
        assertTrue(explicitNearby.startsWith("<untrusted_data source=\"maps\""))
        assertTrue(explicitNearby.contains("Cafe Dune"))

        val grantedProvider = MapsConnectorTools.createProvider(
            confirmationGate = gate,
            geoClient = geo,
            locationProvider = { DeviceLocationOutcome.Granted(DeviceCoords(24.70, 46.67)) }
        )
        val dirRaw = grantedProvider.execute("maps_get_directions", JSONObject().put("destination", "24.72,46.69"))
        assertTrue(dirRaw.contains("King Fahd Rd"))
        assertTrue(dirRaw.contains("4.2"))

        val timeRaw = grantedProvider.execute("maps_travel_time", JSONObject().put("destination", "24.72,46.69"))
        assertTrue(timeRaw.contains("\"duration_minutes\":11"))
    }

    @Test
    fun firebaseFirestoreCrudConfirmationAnd401() = runBlocking {
        val gate = ConnectorConfirmationGate()
        var expired = false
        val fb = FirebaseFirestoreTools.createProvider(
            confirmationGate = gate,
            restClient = FirebaseRestClient(apiBase = "$baseUrl/firestore", allowLocalHttpForTesting = true),
            defaultProjectIdProvider = { "my-proj-1" },
            oauthTokenProvider = { "fb_tok" },
            apiKeyProvider = { null },
            isExpiredProvider = { false },
            onTokenExpired = { expired = true }
        )

        val listRaw = fb.execute("firebase_list_documents", JSONObject().put("collection", "items"))
        assertTrue(listRaw.startsWith("<untrusted_data source=\"firebase\""))
        assertTrue(listRaw.contains("Alpha"))

        val createPending = JSONObject(
            fb.execute("firebase_create_document", JSONObject().put("collection", "items").put("fields_json", "{\"title\":\"Beta\"}"))
        )
        assertEquals("CONFIRMATION_REQUIRED", createPending.getString("status"))
        assertEquals(0, firestoreWriteHits.get())
        assertTrue(gate.approve(createPending.getString("action_id")) is ConnectorToolResult.Ok)
        assertEquals(1, firestoreWriteHits.get())

        val updatePending = JSONObject(
            fb.execute("firebase_update_document", JSONObject().put("collection", "items").put("document_id", "item1").put("fields_json", "{\"title\":\"Gamma\"}"))
        )
        assertEquals("CONFIRMATION_REQUIRED", updatePending.getString("status"))
        assertTrue(gate.approve(updatePending.getString("action_id")) is ConnectorToolResult.Ok)
        assertEquals(2, firestoreWriteHits.get())

        val deletePending = JSONObject(
            fb.execute("firebase_delete_document", JSONObject().put("collection", "items").put("document_id", "item1"))
        )
        assertEquals("CONFIRMATION_REQUIRED", deletePending.getString("status"))
        assertEquals(0, firestoreDeleteHits.get())
        assertTrue(gate.currentPending()?.isDestructive == true)
        assertTrue(gate.approve(deletePending.getString("action_id")) is ConnectorToolResult.Ok)
        assertEquals(1, firestoreDeleteHits.get())

        forceStatus = 401
        val expiredResp = JSONObject(fb.execute("firebase_list_documents", JSONObject().put("collection", "items")))
        assertTrue(expired)
        assertEquals("TOKEN_EXPIRED", expiredResp.getString("error_code"))
    }

    @Test
    fun customConnectorsHideWhenEmptyListAndGateToolCalls() = runBlocking {
        val gate = ConnectorConfirmationGate()
        val emptyProvider = CustomConnectorTools.createProvider(gate, connectorsProvider = { emptyList() })
        assertTrue(emptyProvider.declarations.isEmpty())

        val item = CustomConnectorItem(
            id = "c1",
            name = "MyService",
            endpointUrl = "https://example.com/mcp",
            protocol = CustomConnectorProtocol.MCP_JSON_RPC,
            isConnected = true,
            tools = listOf(CustomConnectorTool(name = "ping", description = "Ping server"))
        )
        val provider = CustomConnectorTools.createProvider(gate, connectorsProvider = { listOf(item) })
        assertFalse(provider.declarations.isEmpty())

        val listed = provider.execute("custom_list_connectors", JSONObject())
        assertTrue(listed.startsWith("<untrusted_data source=\"custom_connector\""))
        assertTrue(listed.contains("MyService"))
        assertTrue(listed.contains("ping"))

        val callPending = JSONObject(
            provider.execute("custom_call_tool", JSONObject().put("connector", "c1").put("tool_name", "ping").put("arguments_json", "{}"))
        )
        assertEquals("CONFIRMATION_REQUIRED", callPending.getString("status"))
    }
}
