package com.example.data

import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PermissionsAndLocationTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun permissionManager_respectsAllowOnceAlwaysAllowDenyAndDeleteGuard() {
        val manager = ConnectorPermissionManager(prefs = null)

        // ALLOW_ONCE never persists
        manager.recordDecision(ConnectorId.MAPS, ConnectorPermissionScope.LOCATION, ConnectorPermissionDecision.ALLOW_ONCE)
        assertFalse(manager.isAlwaysAllowed(ConnectorId.MAPS, ConnectorPermissionScope.LOCATION))

        // DENY never grants
        manager.recordDecision(ConnectorId.GMAIL, ConnectorPermissionScope.READ, ConnectorPermissionDecision.DENY)
        assertFalse(manager.isAlwaysAllowed(ConnectorId.GMAIL, ConnectorPermissionScope.READ))

        // ALWAYS_ALLOW persists for non-destructive scopes
        manager.recordDecision(ConnectorId.MAPS, ConnectorPermissionScope.LOCATION, ConnectorPermissionDecision.ALWAYS_ALLOW)
        manager.recordDecision(ConnectorId.GITHUB, ConnectorPermissionScope.WRITE, ConnectorPermissionDecision.ALWAYS_ALLOW)
        assertTrue(manager.isAlwaysAllowed(ConnectorId.MAPS, ConnectorPermissionScope.LOCATION))
        assertTrue(manager.isAlwaysAllowed(ConnectorId.GITHUB, ConnectorPermissionScope.WRITE))

        // DELETE never persists even if ALWAYS_ALLOW is passed
        manager.recordDecision(ConnectorId.FIREBASE, ConnectorPermissionScope.DELETE, ConnectorPermissionDecision.ALWAYS_ALLOW)
        assertFalse(manager.isAlwaysAllowed(ConnectorId.FIREBASE, ConnectorPermissionScope.DELETE))

        // Revoke & resetAll clean up properly
        manager.revoke(ConnectorId.MAPS, ConnectorPermissionScope.LOCATION)
        assertFalse(manager.isAlwaysAllowed(ConnectorId.MAPS, ConnectorPermissionScope.LOCATION))
        assertEquals(1, manager.allAlwaysAllowed().size)
        manager.resetAll()
        assertTrue(manager.allAlwaysAllowed().isEmpty())
    }

    @Test
    fun typedProvider_enforcesReadPromptsWriteAlwaysAllowAndAlwaysPromptsDelete() = runTest {
        val manager = ConnectorPermissionManager(prefs = null)
        val gate = ConnectorConfirmationGate()
        var readPrompts = 0
        var nextReadDecision = ConnectorPermissionDecision.DENY

        val specs = listOf(
            ConnectorToolSpec(
                name = "test_read",
                description = "Read data",
                parameters = emptyMap(),
                riskLevel = ToolRiskLevel.READ,
                execute = { ConnectorToolResult.Ok(JSONObject().put("ok", true)) }
            ),
            ConnectorToolSpec(
                name = "test_write",
                description = "Write data",
                parameters = emptyMap(),
                riskLevel = ToolRiskLevel.WRITE_CONFIRM,
                execute = { ConnectorToolResult.Ok(JSONObject().put("written", true)) }
            ),
            ConnectorToolSpec(
                name = "test_delete",
                description = "Delete data",
                parameters = emptyMap(),
                riskLevel = ToolRiskLevel.DESTRUCTIVE_CONFIRM,
                execute = { ConnectorToolResult.Ok(JSONObject().put("deleted", true)) }
            )
        )

        val provider = TypedConnectorToolProvider(
            connector = ConnectorId.GMAIL,
            statusProvider = { ConnectorConnectionStatus.CONNECTED },
            specs = specs,
            confirmationGate = gate,
            permissionManager = manager,
            readPermissionRequester = { _, _ ->
                readPrompts++
                nextReadDecision
            }
        )

        // 1) DENY blocks read
        val deniedJson = JSONObject(provider.execute("test_read", JSONObject()))
        assertEquals(ConnectorErrorCode.PERMISSION_DENIED.name, deniedJson.getString("error_code"))
        assertEquals(1, readPrompts)

        // 2) ALLOW_ONCE succeeds once and still prompts next time
        nextReadDecision = ConnectorPermissionDecision.ALLOW_ONCE
        assertTrue(JSONObject(provider.execute("test_read", JSONObject())).getBoolean("ok"))
        assertEquals(2, readPrompts)

        // 3) ALWAYS_ALLOW succeeds and stops prompting on subsequent reads
        nextReadDecision = ConnectorPermissionDecision.ALWAYS_ALLOW
        assertTrue(JSONObject(provider.execute("test_read", JSONObject())).getBoolean("ok"))
        assertTrue(JSONObject(provider.execute("test_read", JSONObject())).getBoolean("ok"))
        assertEquals(3, readPrompts)

        // 4) Write prompts initially, then skips prompt after ALWAYS_ALLOW
        val firstWrite = JSONObject(provider.execute("test_write", JSONObject()))
        assertEquals("CONFIRMATION_REQUIRED", firstWrite.getString("status"))
        gate.reject(firstWrite.getString("action_id"))
        manager.recordDecision(ConnectorId.GMAIL, ConnectorPermissionScope.WRITE, ConnectorPermissionDecision.ALWAYS_ALLOW)
        val secondWrite = JSONObject(provider.execute("test_write", JSONObject()))
        assertTrue(secondWrite.getBoolean("written"))

        // 5) Delete ALWAYS prompts even when WRITE is always allowed
        val deleteRes = JSONObject(provider.execute("test_delete", JSONObject()))
        assertEquals("CONFIRMATION_REQUIRED", deleteRes.getString("status"))
        val pendingDelete = gate.currentPending()
        assertEquals(deleteRes.getString("action_id"), pendingDelete?.id)
        assertEquals(ConnectorPermissionScope.DELETE, pendingDelete?.scope)
        assertTrue(pendingDelete?.isDestructive == true)
    }

    @Test
    fun mapsConnectorTools_autoRequestsDeviceLocation_andSortsClosestRiverViaOverpass() = runTest {
        val base = server.url("").toString().trimEnd('/')
        val geoClient = MapsGeoClient(
            nominatimBaseUrl = base,
            osrmBaseUrl = base,
            overpassBaseUrl = base,
            allowLocalHttpForTesting = true
        )

        // Return two rivers from Overpass (farther one first) to verify haversine sorting + deduplication
        server.enqueue(
            MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(
                """
                {
                  "elements": [
                    {"type": "way", "center": {"lat": 51.5800, "lon": -0.1278}, "tags": {"name": "Far River", "waterway": "river"}},
                    {"type": "way", "center": {"lat": 51.5100, "lon": -0.1278}, "tags": {"name": "Closest River", "waterway": "river"}},
                    {"type": "way", "center": {"lat": 51.5200, "lon": -0.1278}, "tags": {"name": "Closest River", "waterway": "river"}}
                  ]
                }
                """.trimIndent()
            )
        )
        // Second call is Nominatim bounded fallback since limit is 8 > 2
        server.enqueue(
            MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody("[]")
        )

        var requesterCalled = false
        val provider = MapsConnectorTools.createProvider(
            confirmationGate = ConnectorConfirmationGate(),
            geoClient = geoClient,
            locationRequester = {
                requesterCalled = true
                DeviceLocationOutcome.Granted(DeviceCoords(51.5074, -0.1278))
            }
        )

        val rawResult = provider.execute("maps_nearby_places", JSONObject().put("query", "closest river"))
        assertTrue(rawResult.contains("<untrusted_data"))
        val jsonBody = rawResult.substringAfter('\n').substringBeforeLast("\n</untrusted_data>")
        val resultJson = JSONObject(jsonBody)
        assertTrue(requesterCalled)
        assertEquals(2, resultJson.getInt("count"))
        val places = resultJson.getJSONArray("places")
        assertEquals("Closest River", places.getJSONObject(0).getString("name"))
        assertTrue(places.getJSONObject(0).getDouble("distance_km") < places.getJSONObject(1).getDouble("distance_km"))
        assertTrue(places.getJSONObject(0).getString("maps_url").contains("google.com/maps"))

        // When user denies location, tool returns clean PERMISSION_DENIED
        val denyProvider = MapsConnectorTools.createProvider(
            confirmationGate = ConnectorConfirmationGate(),
            geoClient = geoClient,
            locationRequester = { DeviceLocationOutcome.PermissionDenied }
        )
        val denyJson = JSONObject(
            denyProvider.execute("maps_nearby_places", JSONObject().put("query", "closest river"))
        )
        assertEquals(ConnectorErrorCode.PERMISSION_DENIED.name, denyJson.getString("error_code"))
    }

    @Test
    fun permissionManager_enforcesGranularCapabilityIsolationAndExpiringTemporaryGrants() {
        val manager = ConnectorPermissionManager(prefs = null, tempTtlMs = 5_000L)

        // Authorizing gmail:search_emails must NOT authorize gmail:read_email or gmail:send_email
        manager.recordDecision(ConnectorCapability.GMAIL_SEARCH_EMAILS, ConnectorPermissionDecision.ALWAYS_ALLOW)
        assertTrue(manager.isAlwaysAllowed(ConnectorCapability.GMAIL_SEARCH_EMAILS))
        assertFalse(manager.isAlwaysAllowed(ConnectorCapability.GMAIL_READ_EMAIL))
        assertFalse(manager.isAlwaysAllowed(ConnectorCapability.GMAIL_SEND_EMAIL))

        // Authorizing github:read_repos must NOT authorize github:modify_contents or unrelated connectors
        manager.recordDecision(ConnectorCapability.GITHUB_READ_REPOS, ConnectorPermissionDecision.ALWAYS_ALLOW)
        assertTrue(manager.isAlwaysAllowed(ConnectorCapability.GITHUB_READ_REPOS))
        assertFalse(manager.isAlwaysAllowed(ConnectorCapability.GITHUB_MODIFY_CONTENTS))
        assertFalse(manager.isAlwaysAllowed(ConnectorCapability.DOCS_READ))

        // Temporary ALLOW_ONCE grant works once before expiration, then disappears
        manager.grantTemporaryOnce(ConnectorCapability.GMAIL_READ_EMAIL, nowMs = 1_000L)
        assertTrue(manager.consumeTemporaryOnce(ConnectorCapability.GMAIL_READ_EMAIL, nowMs = 2_000L))
        assertFalse(manager.consumeTemporaryOnce(ConnectorCapability.GMAIL_READ_EMAIL, nowMs = 2_500L))

        // Expired temporary grant is rejected
        manager.grantTemporaryOnce(ConnectorCapability.MAPS_LOCATION, nowMs = 1_000L)
        assertFalse(manager.consumeTemporaryOnce(ConnectorCapability.MAPS_LOCATION, nowMs = 6_500L))

        // Revoking one capability leaves others untouched
        manager.revoke(ConnectorCapability.GMAIL_SEARCH_EMAILS)
        assertFalse(manager.isAlwaysAllowed(ConnectorCapability.GMAIL_SEARCH_EMAILS))
        assertTrue(manager.isAlwaysAllowed(ConnectorCapability.GITHUB_READ_REPOS))

        // Verify capability count matches saved grants
        assertEquals(listOf(ConnectorCapability.GITHUB_READ_REPOS), manager.allAlwaysAllowedCapabilities())
    }

    @Test
    fun mapsConnectorTools_supportsAirportAndRestaurantOverpassAndFallsBackToHaversineOnOsrmFailure() = runTest {
        val base = server.url("").toString().trimEnd('/')
        val geoClient = MapsGeoClient(
            nominatimBaseUrl = base,
            osrmBaseUrl = base,
            overpassBaseUrl = base,
            allowLocalHttpForTesting = true
        )

        // 1) Overpass query for closest airport returns aerodrome sorted by Haversine distance
        server.enqueue(
            MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(
                """
                {
                  "elements": [
                    {"type": "node", "lat": 51.4700, "lon": -0.4543, "tags": {"name": "Heathrow Airport", "aeroway": "aerodrome"}},
                    {"type": "node", "lat": 51.5048, "lon": 0.0495, "tags": {"name": "London City Airport", "aeroway": "aerodrome"}}
                  ]
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody("[]")
        )

        val provider = MapsConnectorTools.createProvider(
            confirmationGate = ConnectorConfirmationGate(),
            geoClient = geoClient,
            locationRequester = { DeviceLocationOutcome.Granted(DeviceCoords(51.5074, -0.1278)) }
        )

        val airportRaw = provider.execute("maps_nearby_places", JSONObject().put("query", "closest airport"))
        val airportJson = JSONObject(airportRaw.substringAfter('\n').substringBeforeLast("\n</untrusted_data>"))
        assertEquals("London City Airport", airportJson.getJSONArray("places").getJSONObject(0).getString("name"))
        assertEquals("aerodrome", airportJson.getJSONArray("places").getJSONObject(0).getString("category"))

        // 2) When OSRM returns HTTP 500, directions tool gracefully reports straight-line Haversine distance + Maps URL
        server.enqueue(MockResponse().setResponseCode(500).setBody("server error"))
        val dirRaw = provider.execute(
            "maps_get_directions",
            JSONObject().put("destination", "51.5048,0.0495").put("mode", "driving")
        )
        val dirJson = JSONObject(dirRaw.substringAfter('\n').substringBeforeLast("\n</untrusted_data>"))
        assertTrue(dirJson.getBoolean("routing_unavailable"))
        assertTrue(dirJson.getDouble("straight_line_km") > 10.0)
        assertTrue(dirJson.getString("directions_url").contains("google.com/maps/dir"))
        assertEquals("Haversine fallback", dirJson.getString("provider"))
    }
}
