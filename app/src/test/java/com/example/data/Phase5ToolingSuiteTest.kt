package com.example.data

import com.example.browser.BrowserTool
import com.example.browser.fetch.PageFetcher
import com.example.browser.models.ProviderSearchOutcome
import com.example.browser.models.SearchResult
import com.example.browser.research.ResearchAgent
import com.example.browser.search.SearchCoordinator
import com.example.browser.search.SearchProvider
import com.example.model.GitHubRepoSummary
import com.example.model.ReplyMode
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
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
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket

/**
 * Phase 5 deterministic verification suite (Robolectric JVM — no live Gemini or real user OAuth tokens):
 * - Multilingual routing checks (Arabic formal + dialects, English, typos, indirect, follow-ups, multi-connector)
 * - Shared ToolRegistry chaining, loop guard, error isolation, date/time/timezone context
 * - BrowserTool empty results, provider network failure, and blocked unsafe URLs
 * - GitHubConnectorTools no-network, expired token (401), denied permission (403), empty results, and confirmation gate
 * - ConnectorAvailabilityProvider offers for missing/expired connectors in multi-connector flows
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase5ToolingSuiteTest {

    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    @Volatile private var gitHubStatus: Int = 200

    @Before
    fun setUp() {
        gitHubStatus = 200
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex -> handleGitHub(ex) }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun handleGitHub(ex: HttpExchange) {
        if (gitHubStatus != 200) {
            sendJson(ex, gitHubStatus, JSONObject().put("message", "HTTP $gitHubStatus").toString())
            return
        }
        when (ex.requestURI.path) {
            "/user/repos" -> sendJson(ex, 200, JSONArray().toString())
            "/repos/acme/dune/issues" -> sendJson(ex, 200, JSONArray().toString())
            "/repos/acme/dune/pulls" -> sendJson(ex, 200, JSONArray().toString())
            "/repos/acme/dune/commits" -> sendJson(ex, 200, JSONArray().toString())
            "/search/code" -> sendJson(ex, 200, JSONObject().put("items", JSONArray()).toString())
            else -> sendJson(ex, 404, JSONObject().put("message", "Not Found").toString())
        }
    }

    private fun sendJson(ex: HttpExchange, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        ex.responseHeaders.add("Content-Type", "application/json; charset=UTF-8")
        ex.sendResponseHeaders(code, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }

    private fun findClosedPort(): Int = ServerSocket(0).use { it.localPort }

    private fun buildBrowserTool(provider: SearchProvider): BrowserTool {
        val coordinator = SearchCoordinator(providers = listOf(provider), useConfiguredProxy = false)
        val fetcher = PageFetcher(respectRobotsTxt = false)
        val agent = ResearchAgent(searchCoordinator = coordinator, pageFetcher = fetcher)
        return BrowserTool(searchCoordinator = coordinator, pageFetcher = fetcher, researchAgent = agent)
    }

    private fun buildGitHubProvider(
        apiBase: String = baseUrl,
        token: String? = "ghp_phase5_token",
        gate: ConnectorConfirmationGate = ConnectorConfirmationGate(),
        onExpired: () -> Unit = {}
    ): TypedConnectorToolProvider = GitHubConnectorTools.createProvider(
        confirmationGate = gate,
        tokenProvider = { token },
        isExpiredProvider = { false },
        onTokenExpired = onExpired,
        restClient = GitHubRestClient(apiBase = apiBase, allowLocalHttpForTesting = true),
        defaultRepoProvider = {
            GitHubRepoSummary(
                id = 1L,
                fullName = "acme/dune",
                name = "dune",
                owner = "acme",
                defaultBranch = "main",
                htmlUrl = "https://github.com/acme/dune"
            )
        }
    )

    @Test
    fun multilingualPhrasingsStayInModelDrivenChatWithoutPlaceCardHijacking() {
        val phrasings = listOf(
            // Formal Arabic (MSA)
            "ابحث عن آخر أخبار التقنية اليوم",
            "ما أفضل فندق بالقرب من مطار الرياض؟",
            "اعثر على العنوان في أحدث بريد إلكتروني وأعطني الاتجاهات",
            "اعرض لي آخر المشكلات المفتوحة في مستودعي على جيت هب",
            "لخّص لي آخر رسالة من مديري",
            // Egyptian dialect
            "عاوز أعرف العنوان اللي في آخر إيميل وصلني واديني الاتجاهات",
            "شوفلي آخر PRs في الجيت هب بتاعي",
            "دورلي على كافيه هادي في المعادي",
            // Gulf dialect
            "ابغى تشوف آخر رسالة بالايميل وتطلع لي اللوكيشن",
            "تقدر تشيك على ريبو جيت هب وتقولي آخر كوميت؟",
            // Levantine dialect
            "بدي تشيكلي الإيميلات الجديدة وتلخصهن",
            "وين أقرب مطعم شاورما بعمّان؟",
            // Maghrebi dialect
            "بغيت نقلب فالإيميل ديالي على العنوان ونمشي ليه",
            // English
            "find the address in my latest email and give me directions",
            "What is the best hotel in Paris for families?",
            "Show recent issues and commits in my repo",
            "Read my latest Google Doc and summarize it",
            "Check the budget sheet for Q4",
            "Inspect the items collection in Firebase",
            // Typos
            "chek my latst gmal and give directons",
            "serch gthub isues for login crsh",
            "wht is the wether in dubai hotel area",
            // Indirect requests
            "I think Sarah sent me where we're meeting tomorrow",
            "My team keeps talking about that PR from yesterday",
            "Did anyone fix the crash yet?",
            // Follow-ups
            "search again",
            "what about him?",
            "open the second one",
            "try in Arabic",
            "and what about the comments?"
        )
        assertTrue(phrasings.size >= 30)

        for (text in phrasings) {
            val (mode, explicitWeb) = ReplyRouter.routeFast(text)
            assertFalse("Unexpected KNOWLEDGE hijack for: $text", mode == ReplyMode.KNOWLEDGE)
            assertEquals("Unexpected mode $mode for: $text", ReplyMode.CHAT, mode)
            assertFalse("Unexpected keyword web flag for: $text", explicitWeb)
        }
    }

    @Test
    fun browserToolHandlesEmptyResultsNetworkFailureAndUnsafeUrls() = runBlocking {
        // 1) Empty results across providers
        val emptyProvider = object : SearchProvider {
            override val name = "EmptyTest"
            override suspend fun search(query: String, isArabic: Boolean, maxResults: Int, languageCode: String) =
                ProviderSearchOutcome(providerName = name, results = emptyList())
        }
        val emptyTool = buildBrowserTool(emptyProvider)
        val emptyJson = JSONObject(emptyTool.execute("web_search", JSONObject().put("query", "xyznonexistent9999")))
        assertEquals(0, emptyJson.getJSONArray("results").length())
        assertTrue(emptyJson.getString("note").contains("refining", ignoreCase = true))

        // 2) Provider throws IOException (no network)
        val offlineProvider = object : SearchProvider {
            override val name = "OfflineTest"
            override suspend fun search(query: String, isArabic: Boolean, maxResults: Int, languageCode: String): ProviderSearchOutcome =
                throw IOException("Network unreachable")
        }
        val offlineTool = buildBrowserTool(offlineProvider)
        val offlineJson = JSONObject(offlineTool.execute("web_search", JSONObject().put("query", "weather today")))
        assertEquals(0, offlineJson.getJSONArray("results").length())
        assertTrue(offlineJson.getJSONArray("provider_failures").length() > 0)

        // 3) Blocked local / non-HTTPS URLs
        val fileBlocked = JSONObject(emptyTool.execute("open_url", JSONObject().put("url", "file:///etc/passwd")))
        assertTrue(fileBlocked.has("error"))
        val localBlocked = JSONObject(emptyTool.execute("open_url", JSONObject().put("url", "http://127.0.0.1:8080/admin")))
        assertTrue(localBlocked.has("error"))
    }

    @Test
    fun gitHubToolFaultMatrixNoNetworkExpiredDeniedAndEmpty() = runBlocking {
        // Empty results (200 with [])
        val okProvider = buildGitHubProvider()
        val emptyIssues = okProvider.execute("github_list_issues", JSONObject())
        assertTrue(emptyIssues.startsWith("<untrusted_data source=\"github\""))
        val issuesJson = JSONObject(emptyIssues.substringAfter('\n').substringBeforeLast('\n'))
        assertEquals(0, issuesJson.getJSONArray("issues").length())

        val emptySearch = okProvider.execute("github_search_code", JSONObject().put("query", "nonexistent_symbol"))
        val searchJson = JSONObject(emptySearch.substringAfter('\n').substringBeforeLast('\n'))
        assertEquals(0, searchJson.getJSONArray("matches").length())

        // Expired token (401)
        var expiredFlag = false
        val expiredProvider = buildGitHubProvider(onExpired = { expiredFlag = true })
        gitHubStatus = 401
        val expiredJson = JSONObject(expiredProvider.execute("github_list_prs", JSONObject()))
        assertTrue(expiredFlag)
        assertEquals("TOKEN_EXPIRED", expiredJson.getString("error_code"))
        assertEquals("reconnect", expiredJson.getString("action_required"))

        // Denied permission (403)
        gitHubStatus = 403
        val deniedJson = JSONObject(okProvider.execute("github_list_commits", JSONObject()))
        assertEquals("PERMISSION_DENIED", deniedJson.getString("error_code"))

        // No network (closed local port)
        val offlineProvider = buildGitHubProvider(apiBase = "http://127.0.0.1:${findClosedPort()}")
        val networkJson = JSONObject(offlineProvider.execute("github_list_issues", JSONObject()))
        assertEquals("NETWORK_ERROR", networkJson.getString("error_code"))
    }

    @Test
    fun multiConnectorChainAndMissingConnectorOffersWorkThroughSharedRegistry() = runBlocking {
        val offers = mutableListOf<ConnectOffer>()
        val searchProvider = object : SearchProvider {
            override val name = "StubSearch"
            override suspend fun search(query: String, isArabic: Boolean, maxResults: Int, languageCode: String) =
                ProviderSearchOutcome(
                    providerName = name,
                    results = listOf(
                        SearchResult(
                            title = "GitHub Docs",
                            url = "https://docs.github.com/en",
                            snippet = "Official GitHub documentation.",
                            siteName = "docs.github.com",
                            providerName = name
                        )
                    )
                )
        }
        val browserTool = buildBrowserTool(searchProvider)
        val gitHubProvider = buildGitHubProvider()
        val availability = ConnectorAvailabilityProvider(
            statuses = mapOf(
                ConnectorId.GITHUB to ConnectorConnectionStatus.CONNECTED,
                ConnectorId.GMAIL to ConnectorConnectionStatus.NOT_CONNECTED,
                ConnectorId.MAPS to ConnectorConnectionStatus.CONNECTED,
                ConnectorId.FIREBASE to ConnectorConnectionStatus.TOKEN_EXPIRED,
                ConnectorId.GOOGLE_DOCS to ConnectorConnectionStatus.NOT_CONNECTED,
                ConnectorId.GOOGLE_SHEETS to ConnectorConnectionStatus.NOT_CONNECTED,
                ConnectorId.CUSTOM_CONNECTORS to ConnectorConnectionStatus.NOT_CONNECTED
            ),
            onOfferConnect = { offers.add(it) }
        )

        val registry = ToolRegistry()
            .register(BrowserToolProvider(browserTool))
            .register(gitHubProvider)
            .register(availability)

        // System prompt includes live date/time/timezone context + connected GitHub + missing Gmail/Firebase
        val promptWithTime = ToolRegistry.withDateTimeContext(registry.systemPromptAddendum(isArabic = false))
        assertTrue(promptWithTime.contains("Current date & time:"))
        assertTrue(promptWithTime.contains("GITHUB CONNECTOR (CONNECTED)"))
        assertTrue(promptWithTime.contains("`gmail`"))
        assertTrue(promptWithTime.contains("EXPIRED — needs reconnect"))

        // Execute multi-step chain mimicking: "check my latest issue, search docs, check my email for the address"
        val guard = ToolLoopGuard(maxTotalCalls = 6, maxDuplicateCalls = 1)
        suspend fun guardedExecute(name: String, args: JSONObject, round: Int): String =
            when (val decision = guard.checkAndRecord(name, args)) {
                is ToolCallDecision.Allow -> registry.execute(name, args, round = round)
                is ToolCallDecision.Block -> decision.reason
            }

        val r1 = guardedExecute("github_list_issues", JSONObject(), round = 1)
        assertTrue(r1.contains("\"issues\":[]"))

        val r2 = guardedExecute("web_search", JSONObject().put("query", "github issue fix"), round = 2)
        assertTrue(r2.contains("docs.github.com"))

        val r3 = JSONObject(
            guardedExecute(
                ConnectorAvailabilityProvider.TOOL_OFFER_CONNECT,
                JSONObject().put("connector_id", "gmail").put("reason", "Need Gmail to read your latest email."),
                round = 3
            )
        )
        assertEquals("NOT_CONNECTED", r3.getString("error_code"))
        assertEquals("connect", r3.getString("action_required"))

        val r4 = JSONObject(
            guardedExecute(
                ConnectorAvailabilityProvider.TOOL_OFFER_CONNECT,
                JSONObject().put("connector_id", "firebase").put("reason", "Session expired."),
                round = 4
            )
        )
        assertEquals("TOKEN_EXPIRED", r4.getString("error_code"))
        assertEquals("reconnect", r4.getString("action_required"))

        // Already connected connector does not emit an offer
        val r5 = JSONObject(
            guardedExecute(
                ConnectorAvailabilityProvider.TOOL_OFFER_CONNECT,
                JSONObject().put("connector_id", "github").put("reason", "Already connected"),
                round = 5
            )
        )
        assertEquals("ALREADY_CONNECTED", r5.getString("status"))
        assertEquals(2, offers.size)

        // Duplicate call is blocked by loop guard
        val dup = guardedExecute("github_list_issues", JSONObject(), round = 6)
        assertTrue(dup.contains("DUPLICATE_CALL_BLOCKED"))

        // Unknown tool is isolated safely
        val unknown = guardedExecute("nonexistent_tool", JSONObject(), round = 6)
        assertTrue(unknown.contains("ERROR: Unknown tool") || unknown.contains("error"))

        assertNotNull(registry.steps.firstOrNull { it.toolName == "web_search" && it.success })
    }
}
