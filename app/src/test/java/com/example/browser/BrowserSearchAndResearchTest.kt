package com.example.browser

import com.example.browser.fetch.HostResolutionPolicy
import com.example.browser.fetch.PageFetcher
import com.example.browser.fetch.RedirectValidator
import com.example.browser.models.ComparisonNoteKind
import com.example.browser.models.ProviderSearchOutcome
import com.example.browser.models.ResearchDepth
import com.example.browser.models.SearchResult
import com.example.browser.research.EvidenceCollector
import com.example.browser.research.QueryPlanner
import com.example.browser.research.ResearchAgent
import com.example.browser.research.SourceRanker
import com.example.browser.search.DuckDuckGoProvider
import com.example.browser.search.RssProvider
import com.example.browser.search.SearchCoordinator
import com.example.browser.search.SearchLanguage
import com.example.browser.search.SearchProvider
import com.example.browser.search.WikipediaProvider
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
import java.net.InetAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserSearchAndResearchTest {

    private lateinit var server: MockWebServer

    private val loopbackTestPolicy = object : HostResolutionPolicy {
        override fun resolveAndValidate(host: String): List<InetAddress> =
            listOf(InetAddress.getByName("127.0.0.1"))
    }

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
    fun duckDuckGoProvider_parsesHtmlAndUnwrapsUddgAndDetectsCaptcha() = runTest {
        val validator = RedirectValidator(hostPolicy = loopbackTestPolicy, allowHttpScheme = true)
        val fetcher = PageFetcher(redirectValidator = validator, respectRobotsTxt = false)
        val ddg = DuckDuckGoProvider(
            fetcher = fetcher,
            htmlBaseUrl = server.url("/html/").toString(),
            liteBaseUrl = server.url("/lite/").toString()
        )

        val targetUrl = server.url("/kotlin-news").toString()
        val encoded = java.net.URLEncoder.encode(targetUrl, "UTF-8")
        server.enqueue(
            MockResponse().setResponseCode(200).setHeader("Content-Type", "text/html").setBody(
                """
                <html><body>
                  <div class="result">
                    <a class="result__a" href="//duckduckgo.com/l/?uddg=$encoded">Kotlin News 2026</a>
                    <a class="result__snippet">Latest Kotlin compiler and Compose announcements.</a>
                  </div>
                </body></html>
                """.trimIndent()
            )
        )
        val ok = ddg.search("kotlin latest", isArabic = false, maxResults = 5)
        assertTrue(ok.isSuccess)
        assertEquals(1, ok.results.size)
        assertEquals("Kotlin News 2026", ok.results.first().title)
        assertEquals(targetUrl, ok.results.first().url)

        // CAPTCHA detection reports blocked instead of trying to bypass
        server.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Type", "text/html").setBody("<div class='anomaly-modal'>challenge</div>"))
        server.enqueue(MockResponse().setResponseCode(429).setBody("Too many requests"))
        val blocked = ddg.search("android", isArabic = false, maxResults = 5)
        assertFalse(blocked.isSuccess)
        assertTrue(blocked.blocked)
    }

    @Test
    fun rssProvider_parsesRssAndAtomFeeds() = runTest {
        val validator = RedirectValidator(hostPolicy = loopbackTestPolicy, allowHttpScheme = true)
        val fetcher = PageFetcher(redirectValidator = validator, respectRobotsTxt = false)
        val rss = RssProvider(fetcher)

        val article1 = server.url("/rss-story-1").toString()
        val article2 = server.url("/atom-story-2").toString()

        val rssXml = """
            <rss version="2.0"><channel>
              <item>
                <title>Android Studio Release</title>
                <link>$article1</link>
                <description><![CDATA[<p>New tooling improvements for Compose developers.</p>]]></description>
                <pubDate>Mon, 12 Oct 2026 09:00:00 GMT</pubDate>
                <source>Tech Feed</source>
              </item>
            </channel></rss>
        """.trimIndent()
        val parsedRss = rss.parseFeedXml(rssXml, 5, validator)
        assertEquals(1, parsedRss.size)
        assertEquals("Tech Feed", parsedRss.first().siteName)
        assertTrue(parsedRss.first().snippet.contains("Compose developers"))

        val atomXml = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>Kotlin Release Notes</title>
                <link href="$article2" />
                <summary>Stability updates and performance fixes.</summary>
                <published>2026-09-20T10:00:00Z</published>
              </entry>
            </feed>
        """.trimIndent()
        val parsedAtom = rss.parseFeedXml(atomXml, 5, validator)
        assertEquals(1, parsedAtom.size)
        assertEquals("2026-09-20T10:00:00Z", parsedAtom.first().publishedDate)
    }

    @Test
    fun wikipediaProvider_parsesArabicJsonSearchResults() = runTest {
        val validator = RedirectValidator(hostPolicy = loopbackTestPolicy, allowHttpScheme = true)
        val fetcher = PageFetcher(redirectValidator = validator, respectRobotsTxt = false)
        val base = server.url("").toString().trimEnd('/')
        val wiki = WikipediaProvider(fetcher, baseUrlOverride = base)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """
                    {
                      "query": {
                        "search": [
                          {
                            "title": "أندرويد",
                            "snippet": "<span>نظام تشغيل</span> للهواتف الذكية",
                            "timestamp": "2026-08-15T12:00:00Z"
                          }
                        ]
                      }
                    }
                    """.trimIndent()
                )
        )
        val res = wiki.search("أندرويد", isArabic = true, maxResults = 3)
        assertTrue(res.isSuccess)
        assertEquals("أندرويد", res.results.first().title)
        assertEquals("2026-08-15", res.results.first().publishedDate)
        assertTrue(res.results.first().snippet.contains("نظام تشغيل"))
    }

    @Test
    fun searchCoordinator_fallsBackOnFailureAndDeduplicatesUrls() = runTest {
        val failingPrimary = object : SearchProvider {
            override val name = "Primary"
            override suspend fun search(query: String, isArabic: Boolean, maxResults: Int, languageCode: String) =
                ProviderSearchOutcome(name, emptyList(), error = "HTTP 429", blocked = true)
        }
        val secondary = object : SearchProvider {
            override val name = "Secondary"
            override suspend fun search(query: String, isArabic: Boolean, maxResults: Int, languageCode: String) =
                ProviderSearchOutcome(
                    name,
                    listOf(
                        SearchResult("A", "https://example.com/a?utm_source=x", "Snippet A", "example.com", name),
                        SearchResult("A dup", "https://www.example.com/a/", "Duplicate", "example.com", name),
                        SearchResult("B", "https://other.org/b", "Snippet B", "other.org", name)
                    )
                )
        }

        val coordinator = SearchCoordinator(listOf(failingPrimary, secondary), useConfiguredProxy = false)
        val resp = coordinator.search("android updates", isArabic = false, maxResults = 5)
        assertEquals(2, resp.results.size)
        assertEquals(listOf("Secondary"), resp.providersUsed)
        assertEquals(1, resp.failures.size)
        assertEquals(
            "https://example.com/a?page=2",
            SearchCoordinator.normalizeUrlKey("https://www.example.com/a?utm_source=x&page=2&fbclid=abc#top")
        )
    }

    @Test
    fun queryPlanner_ranker_and_researchAgent_executeFullWorkflowAndCompareSources() = kotlinx.coroutines.runBlocking {
        val planQuick = QueryPlanner.plan("latest Android developments", ResearchDepth.QUICK, currentYear = 2026)
        assertEquals(1, planQuick.queries.size)
        assertTrue(planQuick.timeSensitive)

        val planDeep = QueryPlanner.plan("latest Android developments", ResearchDepth.DEEP, currentYear = 2026)
        assertTrue(planDeep.queries.size in 2..3)

        val url1 = server.url("/src1").toString()
        val url2 = server.url("/src2").toString()
        server.enqueue(
            MockResponse().setResponseCode(200).setHeader("Content-Type", "text/html").setBody(
                """
                <html><head><meta property="article:published_time" content="2026-10-01" /></head>
                <body><article><h1>Android News</h1><p>Market share reached 72% globally according to a recent survey.</p></article></body></html>
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setHeader("Content-Type", "text/html").setBody(
                """
                <html><head><meta property="article:published_time" content="2022-04-01" /></head>
                <body><article><h1>Older Report</h1><p>Earlier estimate reported 68% share in older markets.</p></article></body></html>
                """.trimIndent()
            )
        )

        val fakeProvider = object : SearchProvider {
            override val name = "FakeSearch"
            override suspend fun search(query: String, isArabic: Boolean, maxResults: Int, languageCode: String) =
                ProviderSearchOutcome(
                    name,
                    listOf(
                        SearchResult("Android News", url1, "72% share in 2026", "one.example", name, "2026-10-01"),
                        SearchResult("Older Report", url2, "68% share in 2022", "two.example", name, "2022-04-01")
                    )
                )
        }

        val validator = RedirectValidator(hostPolicy = loopbackTestPolicy, allowHttpScheme = true)
        val fetcher = PageFetcher(redirectValidator = validator, respectRobotsTxt = false)
        val coordinator = SearchCoordinator(listOf(fakeProvider), useConfiguredProxy = false)
        val agent = ResearchAgent(coordinator, fetcher)
        val stages = java.util.Collections.synchronizedList(mutableListOf<String>())

        val result = agent.research("latest Android market share", ResearchDepth.QUICK) {
            stages.add(it.stage.name)
        }
        assertTrue(result.hasSufficientEvidence)
        assertEquals(2, result.sources.size)
        assertTrue(result.comparisonNotes.any { it.kind == ComparisonNoteKind.OUTDATED_SOURCE })
        assertTrue(result.comparisonNotes.any { it.kind == ComparisonNoteKind.CONFLICTING_FIGURES })
        assertTrue(stages.contains("SEARCHING"))
        assertTrue(stages.contains("COMPARING"))

        // BrowserTool exposes all 5 expected tool declarations and executes structured JSON calls
        val tool = BrowserTool(coordinator, fetcher, agent)
        assertEquals(
            setOf("web_search", "open_url", "read_page", "research_topic", "get_page_metadata"),
            tool.declaredToolNames
        )
        val searchJson = JSONObject(tool.execute("web_search", JSONObject().put("query", "Android").put("max_results", 2)))
        assertEquals(2, searchJson.getJSONArray("results").length())
        assertTrue(tool.recordedSources.isNotEmpty())

        // Insufficient evidence case returns clear flag
        val emptyCoord = SearchCoordinator(emptyList(), useConfiguredProxy = false)
        val emptyResult = ResearchAgent(emptyCoord, fetcher).research("nonexistent topic", ResearchDepth.QUICK)
        assertFalse(emptyResult.hasSufficientEvidence)
        assertTrue(EvidenceCollector.compareSources(emptyList(), false).first().kind == ComparisonNoteKind.LIMITED_EVIDENCE)
        assertEquals(2, SourceRanker.rankAndSelect("Android", listOf(
            SearchResult("A", "https://developer.android.com/a", "Android docs", "developer.android.com", "x"),
            SearchResult("B", "https://pinterest.com/b", "Pin", "pinterest.com", "x")
        ), 2).size)
    }

    @Test
    fun searchLanguage_and_multilingualBrowserTool_passLanguageThrough() = runTest {
        assertEquals("fr", SearchLanguage.normalizeCode("fr-FR", "hello"))
        assertEquals("es", SearchLanguage.normalizeCode("ES_MX", "hello"))
        assertEquals("ar", SearchLanguage.detectScriptLanguage("آخر أخبار مارفل"))
        assertEquals("ja", SearchLanguage.detectScriptLanguage("マーベル最新情報"))
        assertEquals("ko", SearchLanguage.detectScriptLanguage("마블 최신 소식"))
        assertEquals("zh", SearchLanguage.detectScriptLanguage("漫威最新消息"))
        assertEquals("ru", SearchLanguage.detectScriptLanguage("последние новости"))
        assertEquals("en", SearchLanguage.detectScriptLanguage("latest MCU update"))
        assertEquals("fr-fr", SearchLanguage.duckDuckGoRegion("fr"))
        assertEquals("wt-wt", SearchLanguage.duckDuckGoRegion("sv"))
        assertEquals(Triple("ja", "JP", "JP:ja"), SearchLanguage.googleNewsLocale("ja"))

        var capturedLanguage: String? = null
        val capturingProvider = object : SearchProvider {
            override val name = "Capture"
            override suspend fun search(query: String, isArabic: Boolean, maxResults: Int, languageCode: String): ProviderSearchOutcome {
                capturedLanguage = languageCode
                return ProviderSearchOutcome(
                    name,
                    listOf(SearchResult("Actualités MCU", "https://example.fr/mcu", "Dernières nouvelles.", "example.fr", name))
                )
            }
        }
        val validator = RedirectValidator(hostPolicy = loopbackTestPolicy, allowHttpScheme = true)
        val fetcher = PageFetcher(redirectValidator = validator, respectRobotsTxt = false)
        val coordinator = SearchCoordinator(listOf(capturingProvider), useConfiguredProxy = false)
        val tool = BrowserTool(coordinator, fetcher, ResearchAgent(coordinator, fetcher))

        // Explicit language argument is forwarded
        val frJson = JSONObject(
            tool.execute(
                "web_search",
                JSONObject().put("query", "dernières nouvelles MCU").put("language", "fr-FR").put("max_results", 3)
            )
        )
        assertEquals("fr", capturedLanguage)
        assertEquals(1, frJson.getJSONArray("results").length())

        // Script detection fallback works when language argument is omitted
        tool.execute("web_search", JSONObject().put("query", "マーベル最新情報"))
        assertEquals("ja", capturedLanguage)
    }

    @Test
    fun searchCoordinator_fansOutToAllProvidersInParallel_interleavesDomains_andIsolatesTimeouts() = runTest {
        val providerA = object : SearchProvider {
            override val name = "ProviderA"
            override suspend fun search(query: String, isArabic: Boolean, maxResults: Int, languageCode: String) =
                ProviderSearchOutcome(
                    name,
                    listOf(
                        SearchResult("A1", "https://alpha.com/1", "Alpha 1", "alpha.com", name),
                        SearchResult("A2", "https://alpha.com/2", "Alpha 2", "alpha.com", name),
                        SearchResult("A3", "https://alpha.com/3", "Alpha 3", "alpha.com", name),
                        SearchResult("A4", "https://alpha.com/4", "Alpha 4", "alpha.com", name)
                    )
                )
        }
        val providerB = object : SearchProvider {
            override val name = "ProviderB"
            override suspend fun search(query: String, isArabic: Boolean, maxResults: Int, languageCode: String) =
                ProviderSearchOutcome(
                    name,
                    listOf(
                        SearchResult("B1", "https://beta.org/1", "Beta 1", "beta.org", name),
                        SearchResult("B2", "https://gamma.net/2", "Gamma 2", "gamma.net", name),
                        // Duplicate of A1 (different tracking params) should be deduplicated
                        SearchResult("A1 dup", "https://www.alpha.com/1?utm_source=bing", "Dup", "alpha.com", name)
                    )
                )
        }
        val slowProvider = object : SearchProvider {
            override val name = "SlowSite"
            override suspend fun search(query: String, isArabic: Boolean, maxResults: Int, languageCode: String): ProviderSearchOutcome {
                kotlinx.coroutines.delay(5_000L)
                return ProviderSearchOutcome(name, listOf(SearchResult("Late", "https://late.io/x", "Late", "late.io", name)))
            }
        }

        val coordinator = SearchCoordinator(
            providers = listOf(providerA, providerB, slowProvider),
            useConfiguredProxy = false,
            providerTimeoutMs = 150L,
            maxResultsPerDomain = 2
        )
        val resp = coordinator.search("multi site test", isArabic = false, maxResults = 4)

        // Must NOT stop after ProviderA alone even though ProviderA returned 4 results!
        assertEquals(4, resp.results.size)
        assertTrue(resp.providersUsed.contains("ProviderA"))
        assertTrue(resp.providersUsed.contains("ProviderB"))
        assertTrue(resp.sitesUsed.size >= 3)
        // Round-robin ordering puts ProviderA[0] then ProviderB[0]
        assertEquals("https://alpha.com/1", resp.results[0].url)
        assertEquals("https://beta.org/1", resp.results[1].url)
        // Timed-out slow provider is recorded cleanly without dropping fast results
        assertTrue(resp.failures.any { it.contains("SlowSite") && it.contains("timed out") })
    }

    @Test
    fun bingRssProvider_parsesResultsAndHandlesErrorsCleanly() = runTest {
        assertEquals("ar-XA", SearchLanguage.bingMarket("ar"))
        assertEquals("fr-FR", SearchLanguage.bingMarket("fr-FR"))
        assertEquals("en-US", SearchLanguage.bingMarket("xx"))

        val validator = RedirectValidator(hostPolicy = loopbackTestPolicy, allowHttpScheme = true)
        val fetcher = PageFetcher(redirectValidator = validator, respectRobotsTxt = false)
        val template = server.url("/search?q=%s&format=rss&setlang=%s&mkt=%s").toString()
        val bing = com.example.browser.search.BingRssProvider(fetcher, searchFeedTemplate = template)

        val itemUrl = server.url("/story-1").toString()
        server.enqueue(
            MockResponse().setResponseCode(200).setHeader("Content-Type", "application/rss+xml").setBody(
                """
                <rss version="2.0"><channel>
                  <item>
                    <title>World Tech Update</title>
                    <link>$itemUrl</link>
                    <description>Independent coverage from Bing RSS.</description>
                    <pubDate>Tue, 29 Dec 2026 10:00:00 GMT</pubDate>
                  </item>
                </channel></rss>
                """.trimIndent()
            )
        )
        val ok = bing.search("world tech", isArabic = false, maxResults = 5)
        assertTrue(ok.isSuccess)
        assertEquals("BingRSS", ok.providerName)
        assertEquals(1, ok.results.size)
        assertEquals("BingRSS", ok.results.first().providerName)
        assertEquals("World Tech Update", ok.results.first().title)

        server.enqueue(MockResponse().setResponseCode(503).setBody("Unavailable"))
        val err = bing.search("world tech", isArabic = false, maxResults = 5)
        assertFalse(err.isSuccess)
        assertTrue(err.results.isEmpty())
    }

    @Test
    fun wikipediaProvider_sendsCompliantWikimediaUserAgent() = runTest {
        val validator = RedirectValidator(hostPolicy = loopbackTestPolicy, allowHttpScheme = true)
        val fetcher = PageFetcher(redirectValidator = validator, respectRobotsTxt = false)
        val base = server.url("").toString().trimEnd('/')
        val wiki = WikipediaProvider(fetcher, baseUrlOverride = base)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"query":{"search":[{"title":"Avengers: Doomsday","snippet":"Upcoming film","timestamp":"2026-12-20T00:00:00Z"}]}}""")
        )
        val res = wiki.search("Avengers Doomsday", isArabic = false, maxResults = 3)
        assertTrue(res.isSuccess)
        val recorded = server.takeRequest()
        assertEquals(WikipediaProvider.WIKIMEDIA_USER_AGENT, recorded.getHeader("User-Agent"))
        assertFalse(recorded.getHeader("User-Agent").orEmpty().contains("Mozilla/5.0"))
    }

    @Test
    fun rssProvider_googleNewsEnrichesSourceAndSeparatesPublishers() = runTest {
        val validator = RedirectValidator(hostPolicy = loopbackTestPolicy, allowHttpScheme = true)
        val fetcher = PageFetcher(redirectValidator = validator, respectRobotsTxt = false)
        val rss = RssProvider(fetcher)

        val gnewsXml = """
            <rss version="2.0"><channel>
              <item>
                <title>Doomsday Script Update - Variety</title>
                <link>https://news.google.com/rss/articles/abc1</link>
                <description><![CDATA[<a href="https://news.google.com/rss/articles/abc1">Doomsday Script Update</a> Variety]]></description>
                <pubDate>Tue, 29 Dec 2026 10:00:00 GMT</pubDate>
                <source url="https://variety.com">Variety</source>
              </item>
              <item>
                <title>First Screenplay Details - The Hollywood Reporter</title>
                <link>https://news.google.com/rss/articles/abc2</link>
                <description></description>
                <pubDate>Tue, 29 Dec 2026 09:00:00 GMT</pubDate>
                <source url="https://www.hollywoodreporter.com">The Hollywood Reporter</source>
              </item>
              <item>
                <title>Box Office Reaction - Yahoo</title>
                <link>https://news.google.com/rss/articles/abc3</link>
                <description></description>
                <pubDate>Tue, 29 Dec 2026 08:00:00 GMT</pubDate>
                <source url="https://www.yahoo.com">Yahoo</source>
              </item>
            </channel></rss>
        """.trimIndent()
        val parsed = rss.parseFeedXml(gnewsXml, 5, validator)
        assertEquals(3, parsed.size)
        assertEquals("Doomsday Script Update", parsed[0].title)
        assertEquals("Variety", parsed[0].siteName)
        assertTrue(parsed[0].snippet.contains("Reported by Variety (variety.com)"))
        assertEquals("The Hollywood Reporter", parsed[1].siteName)

        // Ensure SearchCoordinator does NOT collapse all 3 Google News publishers into 2 news.google.com items
        val newsOnlyProvider = object : SearchProvider {
            override val name = "RSS"
            override suspend fun search(query: String, isArabic: Boolean, maxResults: Int, languageCode: String) =
                ProviderSearchOutcome(name, parsed)
        }
        val coordinator = SearchCoordinator(listOf(newsOnlyProvider), useConfiguredProxy = false, maxResultsPerDomain = 2)
        val resp = coordinator.search("Doomsday screenplay", isArabic = false, maxResults = 5)
        assertEquals(3, resp.results.size)
        assertEquals(3, resp.sitesUsed.size)
    }
}
